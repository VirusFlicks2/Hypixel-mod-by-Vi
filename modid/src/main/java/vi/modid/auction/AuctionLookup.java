package vi.modid.auction;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Asks sky.coflnet.com (SkyCofl, free, no key, 30 requests per 10 seconds) which auctions of one item are up now and what
 * it sold for in the last two days. Only the item's id and upgrades are sent, nothing about the player.
 * No Minecraft classes in here.
 */
public final class AuctionLookup {
    private static final String BASE = "https://sky.coflnet.com/api/";
    /** The site gives 10 listings a page, cheapest first. */
    private static final int PAGE = 10, MAX_PAGES = 3, ENOUGH = 3;

    public record Result(List<ListingAdvice.Listing> listings, double soldMedian, double soldCount) {}

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    /** values decides which listings count as "like yours", so it knows when it has seen enough of them. */
    public CompletableFuture<Result> find(AuctionItem mine, ListingAdvice.Values values) {
        Map<String, String> base = new LinkedHashMap<>();
        if (mine.tier() >= 0 && mine.tier() < 9) base.put("Rarity", AuctionItem.TIERS.get(mine.tier()));
        if (mine.petLevel() > 1 && base.containsKey("Rarity")) base.put("PetLevel", mine.petLevel() + "-200");
        // the site does the coarse sorting out; every listing is still checked here
        Map<String, String> narrow = new LinkedHashMap<>(base);
        long stars = mine.upgrades().getOrDefault("stars", 0L);
        if (stars > 0) narrow.put("Stars", stars + "-20");
        String best = null;
        double bestValue = 0;
        for (var e : mine.enchants().entrySet()) {
            double v = values.enchant(e.getKey(), e.getValue());
            if (v < 0) v = 1; // no price known: worth asking for when nothing else is
            if (v > bestValue) { best = e.getKey(); bestValue = v; }
        }
        if (best != null) narrow.put(best.equals("looting") ? "looting_new" : best, mine.enchants().get(best) + "-20");
        for (String k : mine.upgrades().keySet()) {
            if (k.startsWith("item:PET_SKIN_")) narrow.put("PetSkin", "Any");
            else if (k.endsWith("_SCROLL") && !k.contains("POWER")) narrow.put("AbilityScroll", "Any");
        }

        CompletableFuture<double[]> sold = sold(mine.tag(), base).exceptionally(t -> new double[2]);
        CompletableFuture<List<JsonObject>> up = pages(mine, values, narrow, 0, new ArrayList<>());
        if (!narrow.equals(base)) up = up.exceptionally(t -> List.of()) // a filter the site doesn't know is an error there
                .thenCompose(l -> like(mine, values, l) > 0 ? CompletableFuture.completedFuture(l)
                        : page(mine.tag(), base, 0).thenApply(more -> { List<JsonObject> all = new ArrayList<>(l); all.addAll(more); return all; }));
        return up.thenCombine(sold, (l, s) -> new Result(listings(l), s[0], s[1]));
    }

    private CompletableFuture<List<JsonObject>> pages(AuctionItem mine, ListingAdvice.Values values, Map<String, String> filter, int page, List<JsonObject> so) {
        return page(mine.tag(), filter, page).thenCompose(l -> {
            so.addAll(l);
            if (l.size() < PAGE || page + 1 >= MAX_PAGES || like(mine, values, so) >= ENOUGH) return CompletableFuture.completedFuture(so);
            return pages(mine, values, filter, page + 1, so);
        });
    }

    private static int like(AuctionItem mine, ListingAdvice.Values values, List<JsonObject> l) {
        return ListingAdvice.of(mine, listings(l), ListingAdvice.Sales.NONE, values, "").alike().size();
    }

    private CompletableFuture<List<JsonObject>> page(String tag, Map<String, String> filter, int page) {
        return get("auctions/tag/" + enc(tag) + "/active/bin" + query(filter, page)).thenApply(e -> {
            List<JsonObject> out = new ArrayList<>();
            for (JsonElement x : e.getAsJsonArray()) out.add(x.getAsJsonObject());
            return out;
        });
    }

    private CompletableFuture<double[]> sold(String tag, Map<String, String> filter) {
        return get("item/price/" + enc(tag) + query(filter, 0)).thenApply(e -> {
            JsonObject o = e.getAsJsonObject();
            return new double[]{num(o, "median"), num(o, "volume")};
        });
    }

    static List<ListingAdvice.Listing> listings(List<JsonObject> raw) {
        List<ListingAdvice.Listing> out = new ArrayList<>();
        for (JsonObject o : ListingAdvice.unique(raw, x -> AuctionItem.text(x, "uuid"))) {
            AuctionItem i = AuctionItem.fromListing(o);
            out.add(new ListingAdvice.Listing(i, num(o, "startingBid") / i.count(), AuctionItem.text(o, "auctioneerId").replace("-", "")));
        }
        return out;
    }

    private CompletableFuture<JsonElement> get(String path) {
        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + path)).timeout(Duration.ofSeconds(15))
                .header("User-Agent", "ModByVi (Minecraft mod)").header("Accept", "application/json").GET().build();
        return http.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
            if (r.statusCode() != 200) throw new CompletionException(new java.io.IOException("HTTP " + r.statusCode() + " for " + path));
            return JsonParser.parseString(r.body());
        });
    }

    private static String query(Map<String, String> filter, int page) {
        StringBuilder b = new StringBuilder();
        for (var e : filter.entrySet()) b.append(b.isEmpty() ? '?' : '&').append(enc(e.getKey())).append('=').append(enc(e.getValue()));
        if (page > 0) b.append(b.isEmpty() ? '?' : '&').append("page=").append(page);
        return b.toString();
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static double num(JsonObject o, String key) {
        try { return Double.parseDouble(AuctionItem.text(o, key)); } catch (NumberFormatException e) { return 0; }
    }
}

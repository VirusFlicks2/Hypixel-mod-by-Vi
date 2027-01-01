package vi.modid.stonks;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.function.Consumer;

/** Asks Hypixel's public election page (no key needed) if the mayor or minister has the Stock Exchange perk. */
public final class StonksPerk {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    private static final URI URL = URI.create("https://api.hypixel.net/v2/resources/skyblock/election");
    private static final String PERK = "Stock Exchange";
    private static final long INTERVAL_MS = 20 * 60_000L, RETRY_MS = 60_000L;

    private static HttpClient http;
    private static volatile boolean inFlight;
    private static volatile long next;

    private StonksPerk() {}

    /** Looks it up at most every 20 minutes, off the game thread. The answer comes on a network thread. */
    public static void tick(long now, Consumer<Boolean> answer) {
        if (inFlight || now < next) return;
        inFlight = true;
        next = now + INTERVAL_MS;
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpRequest req = HttpRequest.newBuilder(URL).timeout(Duration.ofSeconds(20))
                .header("User-Agent", "Mozilla/5.0 (ModByVi; Minecraft)")
                .header("Accept", "application/json").GET().build();
        http.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
            if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode());
            answer.accept(active(r.body()));
        }).whenComplete((v, err) -> {
            if (err != null) {
                LOGGER.warn("Could not look up the SkyBlock mayor: {}", String.valueOf(err.getCause() == null ? err : err.getCause()));
                next = now + RETRY_MS;
            }
            inFlight = false;
        });
    }

    /** True if the mayor in office, or the minister, has the perk. Candidates in the running election don't count. */
    static boolean active(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (!root.has("mayor")) throw new IllegalStateException("no mayor in the answer");
        JsonObject mayor = root.getAsJsonObject("mayor");
        if (mayor.has("perks")) for (JsonElement p : mayor.getAsJsonArray("perks")) if (isPerk(p)) return true;
        return mayor.has("minister") && mayor.get("minister").isJsonObject() && isPerk(mayor.getAsJsonObject("minister").get("perk"));
    }

    private static boolean isPerk(JsonElement p) {
        return p != null && p.isJsonObject() && p.getAsJsonObject().has("name")
                && PERK.equals(p.getAsJsonObject().get("name").getAsString());
    }
}

package vi.modid.auction;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What decides the price of one item on the Auction House, read the same way from your own item and from a listing,
 * so the two can be compared. No Minecraft classes in here.
 *
 * @param tag      the item's id on the price site, e.g. HYPERION, PET_GRIFFIN
 * @param tier     0 = COMMON and up, -1 = not known
 * @param petLevel 0 when it isn't a pet
 * @param enchants enchant id -> level
 * @param upgrades things where more is better: stars, potato books, runes, gems, scrolls, skins (1 = has it)
 * @param identity things that make it another item altogether, like a cake's year: must be the same
 */
public record AuctionItem(String tag, int count, int tier, int petLevel, boolean candied,
                          Map<String, Integer> enchants, Map<String, Long> upgrades, Map<String, String> identity) {

    public static final List<String> TIERS = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC",
            "DIVINE", "SPECIAL", "VERY_SPECIAL", "ULTIMATE", "ADMIN");

    private static final Pattern PET_LEVEL = Pattern.compile("\\[Lvl (\\d{1,3})]");
    private static final Pattern GEM = Pattern.compile("[A-Z]+_\\d");
    private static final List<String> GEM_QUALITY = List.of("ROUGH", "FLAWED", "FINE", "FLAWLESS", "PERFECT");

    /** Numbers where a higher one is worth more. */
    private static final List<String> COUNTED = List.of("art_of_war_count", "wood_singularity_count", "farming_for_dummies_count",
            "jalapeno_count", "mana_disintegrator_count", "tuned_transmission", "polarvoid", "artOfPeaceApplied", "ethermerge",
            "divan_powder_coating", "rarity_upgrades", "item_tier", "winning_bid", "thunder_charge");
    /** Things put on an item, named by their own item id. */
    private static final List<String> APPLIED = List.of("skin", "dye_item", "heldItem", "power_ability_scroll", "talisman_enrichment",
            "drill_part_engine", "drill_part_fuel_tank", "drill_part_upgrade_module");
    private static final List<String> IDENTITY = List.of("new_years_cake", "party_hat_color", "party_hat_emoji", "party_hat_year",
            "is_shiny", "raffle_year", "captured_player", "cake_owner", "potion_level", "splash", "enhanced", "extended", "mob_id");

    /** The game and the price site name a few enchants differently. */
    private static String enchantId(String id) {
        String k = id.toLowerCase(Locale.ROOT);
        return switch (k) {
            case "looting_new" -> "looting";
            case "pyroclasm" -> "magmarizer";
            case "drain" -> "syphon";
            case "gravity" -> "dragon_hunter";
            case "prismatic" -> "pristine";
            case "ultimate_duplex", "duplex" -> "ultimate_reiterate";
            default -> k;
        };
    }

    /** flat: the item's hidden data as plain key -> text, nested parts lifted out (see ListingPriceClient.flatten). */
    public static AuctionItem of(String tag, String name, int count, int tier, Map<String, Integer> enchants, Map<String, String> flat) {
        Map<String, Long> up = new HashMap<>();
        Map<String, String> same = new HashMap<>();
        for (String k : COUNTED) put(up, k, number(flat.get(k)));
        put(up, "stars", Math.max(number(flat.get("upgrade_level")), number(flat.get("dungeon_item_level"))));
        put(up, "potato", Math.max(number(flat.get("hpc")), number(flat.get("hot_potato_count"))));
        if (number(flat.get("baseStatBoostPercentage")) >= 50) up.put("max_quality", 1L);
        if (flat.containsKey("stats_book")) up.put("stats_book", 1L);
        for (String k : APPLIED) {
            String id = flat.get(k);
            if (id == null || id.isBlank() || id.equals("null")) continue;
            id = id.toUpperCase(Locale.ROOT);
            if (k.equals("skin") && tag.startsWith("PET_") && !id.startsWith("PET_SKIN_")) id = "PET_SKIN_" + id;
            up.put("item:" + id, 1L);
        }
        String scrolls = flat.get("ability_scroll");
        if (scrolls != null) for (String s : scrolls.split("[ ,]+")) if (!s.isBlank()) up.put("item:" + s, 1L);
        for (var e : flat.entrySet()) {
            if (e.getKey().startsWith("RUNE_")) put(up, e.getKey(), number(e.getValue()));
            else if (GEM.matcher(e.getKey()).matches()) put(up, "gem:" + e.getKey(), GEM_QUALITY.indexOf(e.getValue()) + 1);
        }
        for (String k : IDENTITY) {
            String v = flat.get(k);
            if (v != null && !v.isBlank()) same.put(k, v.equalsIgnoreCase("true") ? "1" : v.equalsIgnoreCase("false") ? "0" : v);
        }
        Matcher m = PET_LEVEL.matcher(name);
        int level = tag.startsWith("PET_") && m.find() ? Integer.parseInt(m.group(1)) : 0;
        Map<String, Integer> named = new HashMap<>();
        enchants.forEach((k, v) -> named.merge(enchantId(k), v, Math::max));
        // the item's own id is no upgrade of it (a skin or drill part being sold by itself)
        up.remove("item:" + tag);
        return new AuctionItem(tag, Math.max(1, count), tier, level, level > 0 && number(flat.get("candyUsed")) > 0,
                Map.copyOf(named), Map.copyOf(up), Map.copyOf(same));
    }

    /** One auction as sky.coflnet.com returns it. */
    public static AuctionItem fromListing(JsonObject o) {
        Map<String, Integer> ench = new HashMap<>();
        if (o.get("enchantments") != null && o.get("enchantments").isJsonArray())
            for (JsonElement e : o.getAsJsonArray("enchantments")) {
                JsonObject x = e.getAsJsonObject();
                ench.put(text(x, "type"), (int) number(text(x, "level")));
            }
        Map<String, String> flat = new HashMap<>();
        if (o.get("flatNbt") != null && o.get("flatNbt").isJsonObject())
            for (var e : o.getAsJsonObject("flatNbt").entrySet())
                if (e.getValue().isJsonPrimitive()) flat.put(e.getKey(), e.getValue().getAsString());
        return of(text(o, "tag"), text(o, "itemName"), (int) number(text(o, "count")),
                TIERS.indexOf(text(o, "tier").toUpperCase(Locale.ROOT)), ench, flat);
    }

    public boolean isPet() { return petLevel > 0; }

    public boolean recombobulated() { return upgrades.getOrDefault("rarity_upgrades", 0L) > 0; }

    static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? "" : e.getAsString();
    }

    private static void put(Map<String, Long> m, String key, long n) { if (n > 0) m.put(key, n); }

    static long number(String s) {
        if (s == null || s.isBlank()) return 0;
        if (s.equalsIgnoreCase("true")) return 1;
        try { return (long) Double.parseDouble(s.trim()); } catch (NumberFormatException e) { return 0; }
    }
}

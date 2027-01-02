package vi.modid.items;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * How good an enchantment's level is, looked up by the name written on the item.
 * Data: SkyHanni-REPO (MIT, see assets/modbyvi/data/ENCHANTS_SKYHANNI_REPO_LICENSE.txt).
 */
public final class EnchantLevels {
    public enum Tier { MAX, HIGH, NORMAL, LOW, ULTIMATE }

    private record Levels(int good, int max, boolean ultimate) {}

    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    private static final String RESOURCE = "/assets/modbyvi/data/enchant_levels.json";
    private static Map<String, Levels> table;

    private EnchantLevels() {}

    /** The tier of e.g. ("Sharpness", 7), or null if the enchantment isn't known. */
    public static Tier tier(String name, int level) {
        Levels l = table().get(name.toLowerCase(Locale.ROOT));
        if (l == null) return null;
        if (l.ultimate) return Tier.ULTIMATE;
        if (level >= l.max) return Tier.MAX;
        if (level > l.good) return Tier.HIGH;
        return level == l.good ? Tier.NORMAL : Tier.LOW;
    }

    /** "VII" or "7" -> 7; 0 if it is neither. */
    public static int level(String s) {
        int total = 0, last = 0;
        for (int i = s.length() - 1; i >= 0; i--) {
            int v = switch (s.charAt(i)) { case 'I' -> 1; case 'V' -> 5; case 'X' -> 10; default -> 0; };
            if (v == 0) {
                try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; }
            }
            total += v < last ? -v : v;
            last = Math.max(last, v);
        }
        return total;
    }

    private static synchronized Map<String, Levels> table() {
        if (table != null) return table;
        Map<String, Levels> m = new HashMap<>();
        try (InputStream in = EnchantLevels.class.getResourceAsStream(RESOURCE)) {
            if (in == null) throw new IllegalStateException("missing " + RESOURCE);
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String group : new String[]{"normal", "stacking", "ultimate"}) {
                for (var e : o.getAsJsonObject(group).entrySet()) {
                    JsonArray a = e.getValue().getAsJsonArray();
                    m.put(e.getKey().toLowerCase(Locale.ROOT),
                            new Levels(a.get(0).getAsInt(), a.get(1).getAsInt(), group.equals("ultimate")));
                }
            }
        } catch (Exception ex) {
            LOGGER.warn("Could not load enchant levels", ex);
        }
        table = m;
        return m;
    }
}

/*
 * Wording, positions and numbers from IQ Addons (github.com/pehenrii/IQ), features/kuudra, Apache License 2.0.
 * Changed for Mod by Vi: rewritten without Minecraft types; nothing is sent to party chat.
 */
package vi.modid.kuudra;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The build, stun and boss parts of a run: reads texts and numbers and keeps the timers. Plain Java. */
final class FightLogic {
    static final long FRESH_MS = 10_000;
    private static final String FRESH_LINE = "Your Fresh Tools Perk bonus doubles your building speed for the next 10 seconds!";
    private static final Pattern PARTY_FRESH = Pattern.compile("^Party > (?:\\[[^]]+] ?)?(\\w{1,16})(?: \\S)?: (?:\\[IQ] )?FRESH\\b.*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern PILE = Pattern.compile("PROGRESS:\\s*(\\d{1,3})%");
    private static final Pattern WHOLE = Pattern.compile("Building Progress:?\\s*(\\d{1,3})%");
    private static final Pattern SIDEBAR = Pattern.compile("Protect Elle \\((\\d{1,3})%\\)");
    private static final Pattern HELPING = Pattern.compile("\\((\\d+) Players? Helping\\)");

    // ---- build ----

    private final Map<String, Long> fresh = new LinkedHashMap<>();

    /** The name of the player this line says is fresh, "" for you, null for any other line. */
    static String freshIn(String line) {
        if (line.equals(FRESH_LINE)) return "";
        Matcher m = PARTY_FRESH.matcher(line);
        return m.matches() ? m.group(1) : null;
    }

    void fresh(String name, long now) { fresh.put(name, now + FRESH_MS); }

    /** Who is fresh, with the time left. */
    Map<String, Long> fresh(long now) {
        fresh.values().removeIf(until -> until <= now);
        Map<String, Long> out = new LinkedHashMap<>();
        fresh.forEach((name, until) -> out.put(name, until - now));
        return out;
    }

    /** One pile's progress from the text over it, -1 if it is another text. */
    static int pile(String name) {
        if (name.contains("PROGRESS: COMPLETE")) return 100;
        return number(PILE, name);
    }

    /** The whole Ballista's progress, from Elle's text or the sidebar, -1 if it is another text. */
    static int whole(String text) {
        int n = number(WHOLE, text);
        return n >= 0 ? n : number(SIDEBAR, text);
    }

    static int helping(String text) { return number(HELPING, text); }

    private static int number(Pattern p, String text) {
        Matcher m = p.matcher(text);
        return m.find() ? Math.min(100, Integer.parseInt(m.group(1))) : -1;
    }

    static int pileColor(int percent) {
        return percent <= 20 ? 0xFFA80000 : percent <= 40 ? 0xFFFF0000 : percent <= 60 ? 0xFFFF8700
                : percent <= 80 ? 0xFF2E8200 : 0xFF7DDA58;
    }

    // ---- eaten ----

    private boolean loaded;
    private long eatenAt = -1; // server tick

    /** You bought the cannonball, or the ride is over. */
    void cannonball(boolean on) {
        loaded = on;
        eatenAt = -1;
    }

    /** A title while you wait in the cannon. */
    void countdown(String title, long tick) {
        if (!loaded) return;
        switch (title.trim()) {
            case "3" -> eatenAt = tick + 95;
            case "2" -> eatenAt = tick + 75;
            case "1" -> eatenAt = tick + 55;
            default -> {}
        }
    }

    /** The screen goes dark just before Kuudra eats you, which is the most exact sign. */
    void blinded(long tick) { if (loaded) eatenAt = tick + 9; }

    /** Ticks until you are eaten, -1 if not known. */
    long untilEaten(long tick) {
        if (eatenAt < 0) return -1;
        if (tick - eatenAt > 20) cannonball(false);
        return eatenAt < 0 ? -1 : Math.max(0, eatenAt - tick);
    }

    // ---- boss ----

    /** Kuudra's own numbers: a full bar is 100,000. Its last phase starts under 25,000 and stands for 240M. */
    private static final double FULL = 100_000, LAST = 25_000, LAST_FULL = 24_000, REAL_PER_POINT = 10_000, REND_PER_POINT = 9_600;
    private static final double REND_MIN = 1_666;
    private static final long SETTLE_MS = 1_200;
    private double lastHealth = -1;

    enum Side {
        RIGHT, FRONT, LEFT, BACK;

        static Side at(double x, double z) {
            return x < -128 ? RIGHT : z > -84 ? FRONT : x > -72 ? LEFT : z < -132 ? BACK : null;
        }
    }

    static String health(double raw, boolean boss) {
        return boss ? String.format(Locale.ROOT, "%.1fM", Math.max(0, raw) * REAL_PER_POINT / 1e6)
                : String.format(Locale.ROOT, "%,.0f", Math.max(0, raw));
    }

    /** 0 to 1: of the last phase in the boss fight, else of the part above it. */
    static double left(double raw, boolean boss) {
        double f = boss ? raw / LAST_FULL : (raw - LAST) / (FULL - LAST);
        return Math.max(0, Math.min(1, f));
    }

    /** Kuudra's health every tick of the boss fight. Returns the damage of a Rend pull, 0 if there was none. */
    double rend(double raw, long bossMs) {
        if (raw > LAST) return 0;
        double drop = lastHealth < 0 ? 0 : lastHealth - raw;
        lastHealth = raw;
        return bossMs >= SETTLE_MS && drop > REND_MIN ? drop * REND_PER_POINT : 0;
    }

    /** The coloured floor under you before a tentacle hits. 0 nothing, 1 it has started, 2 jump now. */
    static int danger(String block) {
        return switch (block) {
            case "green_terracotta", "lime_terracotta" -> 1;
            case "yellow_terracotta", "orange_terracotta", "red_terracotta" -> 2;
            default -> 0;
        };
    }

    void reset() {
        fresh.clear();
        cannonball(false);
        lastHealth = -1;
    }
}

package vi.modid.farming;

import vi.modid.misc.BuffTimers;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Garden's composter: what is in it, and when it runs dry. One compost takes 4,000 organic matter, 2,000 fuel and 10
 * minutes, less with upgrades. It keeps going while you are away, so the end time stays right until someone fills it.
 * No game classes, so it can be checked on its own.
 */
public final class Composter {
    private static final Pattern LINE = Pattern.compile("^\\s*(Organic Matter|Fuel|Time Left|Stored Compost): (.+?)\\s*$");
    private static final Pattern NUMBER = Pattern.compile("^([\\d,.]+)([kKmM]?).*$");
    private static final Pattern UPGRADE = Pattern.compile("^(Composter Speed|Multi Drop|Fuel Cap|Organic Matter Cap|Cost Reduction)(?: ([IVXL]+|\\d+))?$");
    private static final Pattern TIER = Pattern.compile("^Current Tier: (\\d+)/\\d+.*$");
    private static final Pattern BOUGHT = Pattern.compile("^\\s*COMPOSTER UPGRADED (.+?) (\\d+)\\s*➜\\s*(\\d+)\\s*$");
    private static final int UPGRADES = 5;

    /** Saved per profile. */
    public static final class Saved {
        public double matter = -1, fuel = -1, stored = -1;
        /** When the compost being made is done, 0 while the composter stands still. */
        public long nextAt;
        /** When it runs out of something, 0 if not known. */
        public long emptyAt;
        /** True once the alert for this fill was shown. */
        public boolean warnedSoon, warnedEmpty;
        public Map<String, Integer> upgrades = new HashMap<>();
    }

    public enum Alert { NONE, SOON, EMPTY }

    private final Saved s;

    public Composter(Saved saved) { this.s = saved; }

    public Saved data() { return s; }
    public boolean seen() { return s.matter >= 0 && s.fuel >= 0; }
    /** The end can only be worked out with the upgrade levels, which are in the Composter Upgrades menu. */
    public boolean knowsUpgrades() { return s.upgrades.size() == UPGRADES; }

    private int level(String upgrade) { return s.upgrades.getOrDefault(upgrade, 0); }
    private double cost() { return 1 - 0.01 * level("Cost Reduction"); }
    public double matterEach() { return 4_000 * cost(); }
    public double fuelEach() { return 2_000 * cost(); }
    public long msEach() { return Math.round(600_000 / (1 + 0.2 * level("Composter Speed"))); }
    public long matterCap() { return 40_000 + 30_000L * level("Organic Matter Cap"); }
    public long fuelCap() { return 100_000 + 30_000L * level("Fuel Cap"); }

    /** How many more it can start with what is in it. */
    public int more() { return seen() ? (int) Math.floor(Math.min(s.matter / matterEach(), s.fuel / fuelEach())) : 0; }
    /** True if fuel is what runs out first. */
    public boolean fuelFirst() { return s.fuel / fuelEach() < s.matter / matterEach(); }
    /** About how much compost comes out until it is empty, counting Multi Drop. */
    public long output() { return Math.round((more() + (s.nextAt > 0 ? 1 : 0)) * (1 + 0.03 * level("Multi Drop"))); }

    /** The lines of the tab list's Composter widget. False if it isn't there. */
    public boolean tab(List<String> lines, long now) {
        double matter = -1, fuel = -1, stored = -1;
        long left = 0;
        for (String l : lines) {
            Matcher m = LINE.matcher(l);
            if (!m.matches()) continue;
            switch (m.group(1)) {
                case "Organic Matter" -> matter = number(m.group(2));
                case "Fuel" -> fuel = number(m.group(2));
                case "Stored Compost" -> stored = number(m.group(2));
                default -> {
                    BuffTimers.Time t = BuffTimers.time(m.group(2)); // "INACTIVE" has no time in it
                    left = t == null ? 0 : t.ms();
                }
            }
        }
        if (matter < 0 || fuel < 0) return false;
        s.matter = matter;
        s.fuel = fuel;
        s.stored = stored;
        // it counts in whole seconds: keep our own end while it fits, so the time doesn't jump around
        long next = left == 0 ? 0 : now + left;
        s.nextAt = next > 0 && Math.abs(next - s.nextAt) < 2_500 ? s.nextAt : next;
        work(now);
        return true;
    }

    private void work(long now) {
        if (!knowsUpgrades()) { s.emptyAt = 0; return; }
        if (s.nextAt == 0) { // standing still
            if (more() > 0) s.emptyAt = 0; // about to start, or switched off: nothing to say
            else if (s.emptyAt == 0 || s.emptyAt > now) s.emptyAt = now;
            return;
        }
        s.emptyAt = s.nextAt + more() * msEach();
    }

    /** One item of the Composter Upgrades menu. True if its level is new. */
    public boolean menuItem(String name, List<String> lore) {
        Matcher m = UPGRADE.matcher(name.trim());
        if (!m.matches()) return false;
        int level = m.group(2) == null ? 0 : m.group(2).matches("\\d+") ? Integer.parseInt(m.group(2)) : roman(m.group(2));
        for (String l : lore) {
            Matcher t = TIER.matcher(l.trim());
            if (t.matches()) level = Integer.parseInt(t.group(1));
        }
        Integer old = s.upgrades.put(m.group(1), level);
        return old == null || old != level;
    }

    /** "COMPOSTER UPGRADED Multi Drop 13➜14". True if it was one. */
    public boolean chat(String line) {
        Matcher m = BOUGHT.matcher(line);
        if (!m.matches() || !UPGRADE.matcher(m.group(1)).matches()) return false;
        if (!s.upgrades.isEmpty()) s.upgrades.put(m.group(1), Integer.parseInt(m.group(3)));
        return true;
    }

    /** The alert that is due, once for each time it is filled. */
    public Alert due(long now, long lead) {
        if (s.emptyAt == 0) return Alert.NONE;
        long left = s.emptyAt - now;
        if (left > lead + 60_000) s.warnedSoon = false;
        if (left > 60_000) s.warnedEmpty = false;
        if (left <= 0) {
            if (s.warnedEmpty) return Alert.NONE;
            s.warnedEmpty = s.warnedSoon = true;
            return Alert.EMPTY;
        }
        if (left > lead || s.warnedSoon) return Alert.NONE;
        s.warnedSoon = true;
        return Alert.SOON;
    }

    static double number(String text) {
        Matcher m = NUMBER.matcher(text.trim());
        if (!m.matches()) return -1;
        try {
            double n = Double.parseDouble(m.group(1).replace(",", ""));
            return switch (m.group(2).toLowerCase(Locale.ROOT)) { case "k" -> n * 1e3; case "m" -> n * 1e6; default -> n; };
        } catch (NumberFormatException e) { return -1; }
    }

    private static int roman(String r) {
        int sum = 0, last = 0;
        for (int i = r.length() - 1; i >= 0; i--) {
            int v = switch (r.charAt(i)) { case 'I' -> 1; case 'V' -> 5; case 'X' -> 10; default -> 50; };
            sum += v < last ? -v : v;
            last = Math.max(last, v);
        }
        return sum;
    }
}

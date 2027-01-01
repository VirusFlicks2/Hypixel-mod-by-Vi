package vi.modid.farming;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How many of each crop you have harvested in the Garden, and how fast. The Crop Milestones menu gives the exact number,
 * the crop counter on your tool adds to it while you farm, and the tab list ("Carrot 45: 33.3%") puts it right when it
 * has drifted. No game classes, so it can be checked on its own.
 */
public final class CropMilestones {
    private static final Pattern TAB = Pattern.compile("^\\s*([A-Za-z ]+?) (\\d+): (?:([\\d.]+)%|MAX)\\s*$");
    private static final Pattern HARVEST = Pattern.compile("^Harvest (.+?) on .*");
    private static final Pattern TOTAL = Pattern.compile("^Total: ([\\d,]+).*");
    private static final Pattern LEVEL_UP = Pattern.compile("^\\s*GARDEN MILESTONE (.+?) (\\d+)\\s*➜\\s*(\\d+)\\s*$");
    /** Seconds the tab list has to disagree before it is believed: it runs a little behind. */
    private static final int DISAGREE = 10;
    private static final long RATE_WINDOW = 60_000, PAUSE = 6_000;
    /** More than this from one counter step is another tool or a reset, not one harvest. */
    private static final long MAX_STEP = 1_000_000;

    /** Saved per profile. */
    public static final class Saved {
        public Map<Crop, Long> crops = new EnumMap<>(Crop.class);
        /** Crops whose number is only worked out from the tab list. */
        public Map<Crop, Boolean> rough = new EnumMap<>(Crop.class);
        public Crop last;
    }

    private record Gain(long at, long amount) {}

    private final Saved saved;
    private final Map<Crop, Integer> disagree = new EnumMap<>(Crop.class);
    private final Map<String, Long> counters = new HashMap<>();
    private final Deque<Gain> gains = new ArrayDeque<>();
    private Crop rateOf;

    public CropMilestones(Saved saved) { this.saved = saved; }

    /** The number of this crop, or -1 if it is not known yet. */
    public long count(Crop c) { return saved.crops.getOrDefault(c, -1L); }
    public boolean rough(Crop c) { return saved.rough.containsKey(c); }
    public Crop last() { return saved.last; }

    private void set(Crop c, long n, boolean rough) {
        saved.crops.put(c, n);
        if (rough) saved.rough.put(c, true); else saved.rough.remove(c);
        disagree.remove(c);
    }

    /** One item of the Crop Milestones menu. True if it held a crop's total. */
    public boolean menuItem(List<String> lore) {
        Crop crop = null;
        for (String l : lore) {
            Matcher h = HARVEST.matcher(l.trim());
            if (h.matches()) crop = Crop.byName(h.group(1));
            Matcher t = TOTAL.matcher(l.trim());
            if (crop != null && t.matches()) {
                set(crop, Long.parseLong(t.group(1).replace(",", "")), false);
                return true;
            }
        }
        return false;
    }

    /** One line of the tab list's Crop Milestones widget. Call once a second. */
    public void tabLine(String line) {
        Matcher m = TAB.matcher(line);
        if (!m.matches()) return;
        Crop c = Crop.byName(m.group(1));
        if (c == null) return;
        int tier = Integer.parseInt(m.group(2));
        long have = count(c), low = c.total(tier);
        long shown, slack;
        if (m.group(3) == null) { // MAX: all it says is that you have at least this many
            if (have >= low) { disagree.remove(c); return; }
            shown = low;
            slack = 0;
        } else {
            double percent = Double.parseDouble(m.group(3));
            shown = low + Math.round(c.toNext(tier) * percent / 100);
            slack = Math.max(3_000, c.toNext(tier) / 100);
        }
        if (have < 0) { set(c, shown, true); return; }
        if (Math.abs(have - shown) <= slack) { disagree.remove(c); return; }
        if (disagree.merge(c, 1, Integer::sum) >= DISAGREE) set(c, shown, true);
    }

    /** "GARDEN MILESTONE Carrot 45➜46". True if it was one. */
    public boolean chat(String line) {
        Matcher m = LEVEL_UP.matcher(line);
        if (!m.matches()) return false;
        Crop c = Crop.byName(m.group(1));
        if (c == null) return false;
        int tier = Integer.parseInt(m.group(3));
        if (c.tier(Math.max(0, count(c))) != tier) set(c, c.total(tier), true);
        return true;
    }

    /**
     * The crop counter on the tool in your hand. crop is what you broke just now, or null while not farming.
     * Returns a milestone past the last one Hypixel has if this step reached it, else 0.
     */
    public int counter(String tool, long value, Crop crop, long now) {
        Long before = counters.put(tool, value);
        if (before == null || crop == null) return 0;
        long gain = value - before;
        if (gain <= 0 || gain > MAX_STEP) return 0;
        saved.last = crop;
        if (rateOf != crop || !gains.isEmpty() && now - gains.getLast().at() > PAUSE) gains.clear();
        rateOf = crop;
        gains.addLast(new Gain(now, gain));
        while (now - gains.getFirst().at() > RATE_WINDOW) gains.removeFirst();
        long have = count(crop);
        if (have < 0) return 0;
        saved.crops.put(crop, have + gain);
        int tier = crop.tier(have + gain);
        return tier > Crop.MAX_TIER && tier > crop.tier(have) ? tier : 0;
    }

    /** A tool you put away may be used on another server meanwhile, so its counter starts fresh. */
    public void forgetTools() { counters.clear(); }

    /** True while you are harvesting. */
    public boolean farming(long now) { return !gains.isEmpty() && now - gains.getLast().at() <= PAUSE; }

    /** Crops a second over the last minute, 0 until there is enough to go by. */
    public double perSecond(Crop c, long now) {
        if (c != rateOf || !farming(now) || gains.size() < 3) return 0;
        long span = gains.getLast().at() - gains.getFirst().at();
        if (span < 5_000) return 0;
        long sum = -gains.getFirst().amount(); // it was harvested before the span began
        for (Gain g : gains) sum += g.amount();
        return sum * 1000.0 / span;
    }
}

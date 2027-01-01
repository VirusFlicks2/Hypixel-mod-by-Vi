package vi.modid.farming;

import vi.modid.diana.SkyBlockTime;
import vi.modid.misc.BuffTimers;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Jacob's Farming Contests: when they are, which crops, and how yours is going. One starts every third SkyBlock day, so
 * every hour at a quarter past, and lasts 20 minutes. The crops come from the tab list (the next contest) and from the
 * Calendar menu (the whole year). No game classes, so it can be checked on its own.
 */
public final class JacobContests {
    public static final long LENGTH = SkyBlockTime.DAY_MS, EVERY = 3 * SkyBlockTime.DAY_MS;
    private static final long FIRST = SkyBlockTime.EPOCH_MS + SkyBlockTime.DAY_MS;
    /** The mark in front of the crop that Anita's accessories boost. The others have a circle. */
    private static final String BOOSTED = "\uE051";
    private static final Pattern CROP = Pattern.compile("^\\s*([○" + BOOSTED + "☘]) ?(.+)$");
    private static final Pattern TOP = Pattern.compile("(?i)Top ([\\d.]+)%");
    private static final Pattern STARTS = Pattern.compile("(?i)Starts In:?\\s*(.+)");
    private static final Pattern LEFT = Pattern.compile("(?i)Contest:\\s*(.+?) left");
    private static final Pattern MONTH = Pattern.compile("^((?:Early |Late )?(?:Spring|Summer|Autumn|Winter)), Year (\\d+)$");
    private static final Pattern DAY = Pattern.compile("^Day (\\d+)$");
    private static final Pattern COLLECTED = Pattern.compile("(?i)^Collected:? ([\\d,]+)$");
    private static final Pattern MEDAL = Pattern.compile("^(BRONZE|SILVER|GOLD|PLATINUM|DIAMOND)(?: \\(Top [\\d.]+%\\))?[^\\d]*([\\d,]+)$");
    private static final Pattern PLACED = Pattern.compile("^\\[NPC] Jacob: You placed in the (\\w+) bracket in the (.+?) Contest!$");
    private static final Pattern RESULT = Pattern.compile("^\\[NPC] Jacob: You collected ([\\d,]+) items!.*$");
    private static final Pattern BEST = Pattern.compile("^\\[NPC] Jacob: Your previous Personal Best was ([\\d,]+)\\.?$");
    private static final List<String> MONTHS = List.of("Early Spring", "Spring", "Late Spring", "Early Summer", "Summer", "Late Summer",
            "Early Autumn", "Autumn", "Late Autumn", "Early Winter", "Winter", "Late Winter");
    private static final long PACE_WINDOW = 120_000, PACE_MIN = 15_000;

    /** The crops of one contest. boosted is one of them, or null. */
    public static final class Crops {
        public List<Crop> crops = new ArrayList<>();
        public Crop boosted;
    }

    /** Saved per profile. */
    public static final class Results {
        public Map<Crop, Long> best = new EnumMap<>(Crop.class);
    }

    private record Sample(long at, long amount) {}

    /** When each known contest starts, and its crops. The same for everyone. */
    private final TreeMap<Long, Crops> known;
    private final Results results;

    // the contest you are in
    private long running;           // its start, 0 = none
    private Crop mine;
    private long collected = -1;
    private String medal = "", top = "";
    private final Deque<Sample> pace = new ArrayDeque<>();
    private Crop judged;            // the crop Jacob is giving results for

    public JacobContests(TreeMap<Long, Crops> known, Results results) { this.known = known; this.results = results; }

    /** When the contest that is on started, or 0. */
    public static long current(long now) {
        long start = FIRST + Math.floorDiv(now - FIRST, EVERY) * EVERY;
        return now < start + LENGTH ? start : 0;
    }

    /** When the next contest starts. Never one that is already on. */
    public static long next(long now) { return FIRST + (Math.floorDiv(now - FIRST, EVERY) + 1) * EVERY; }

    /** The crops of the contest starting then, or null if they are not known. */
    public Crops crops(long start) { return known.get(start); }

    // ------------------------------------------------------------------ schedule

    /** The tab list's Jacob's Contest widget, header first. True if it told us crops we did not have. */
    public boolean tab(String header, List<String> lines, long now) {
        List<String> all = new ArrayList<>(lines);
        all.add(0, header);
        long start = 0;
        Crops c = new Crops();
        String standing = "";
        for (String line : all) {
            Matcher s = STARTS.matcher(line), l = LEFT.matcher(line), crop = CROP.matcher(line);
            if (s.find()) {
                BuffTimers.Time t = BuffTimers.time(s.group(1));
                // the tab list can lag over a start, so take the contest its own timer points at
                if (t != null) start = nearest(now + t.ms());
            } else if (l.find()) start = current(now);
            else if (crop.matches()) {
                Crop which = Crop.at(crop.group(2));
                if (which == null || c.crops.contains(which)) continue;
                c.crops.add(which);
                if (crop.group(1).equals(BOOSTED)) c.boosted = which;
                Matcher p = TOP.matcher(crop.group(2));
                if (p.find()) standing = "Top " + p.group(1) + "%";
            }
        }
        if (start != 0 && start == running) top = standing;
        if (start == 0 || c.crops.size() != 3) return false;
        return learn(start, c);
    }

    private static long nearest(long at) {
        long before = next(at) - EVERY;
        return at - before < EVERY / 2 ? before : before + EVERY;
    }

    private boolean learn(long start, Crops c) {
        Crops old = known.get(start);
        if (old != null && old.crops.equals(c.crops) && old.boosted == c.boosted) return false;
        known.put(start, c);
        return true;
    }

    /** The first real moment of the month a Calendar page shows ("Early Spring, Year 522"), or -1 for another menu. */
    public static long calendarMonth(String title) {
        Matcher m = MONTH.matcher(title.trim());
        if (!m.matches()) return -1;
        return SkyBlockTime.EPOCH_MS + (Long.parseLong(m.group(2)) - 1) * SkyBlockTime.YEAR_MS
                + MONTHS.indexOf(m.group(1)) * SkyBlockTime.MONTH_MS;
    }

    /** One day on a Calendar page. True if it told us crops we did not have. */
    public boolean calendarDay(long month, String name, List<String> lore) {
        Matcher d = DAY.matcher(name.trim());
        if (!d.matches()) return false;
        long start = month + (Long.parseLong(d.group(1)) - 1) * SkyBlockTime.DAY_MS;
        if (Math.floorMod(start - FIRST, EVERY) != 0) return false;
        Crops c = new Crops();
        boolean contest = false;
        for (String l : lore) {
            if (l.contains("Jacob's Farming Contest")) { contest = true; continue; }
            Matcher m = CROP.matcher(l);
            if (!contest || !m.matches()) continue;
            Crop which = Crop.at(m.group(2));
            if (which == null || c.crops.contains(which)) continue;
            c.crops.add(which);
            if (m.group(1).equals(BOOSTED)) c.boosted = which;
        }
        return c.crops.size() == 3 && learn(start, c);
    }

    /** Contests that are over are of no use. */
    public void forgetOld(long now) { known.headMap(now - LENGTH).clear(); }

    // ------------------------------------------------------------------ the one you are in

    /** The sidebar, once a second. */
    public void sidebar(List<String> lines, long now) {
        long on = current(now);
        if (on != running) {
            running = on;
            mine = null;
            collected = -1;
            medal = top = "";
            pace.clear();
        }
        if (on == 0) return;
        int head = -1;
        for (int i = 0; i < lines.size(); i++) if (lines.get(i).trim().equals("Jacob's Contest")) head = i;
        if (head < 0) return;
        for (int i = head + 1; i < lines.size() && i <= head + 4; i++) {
            String l = lines.get(i).trim();
            Crop c = Crop.at(l.replaceFirst("^[^A-Za-z]+", ""));
            Matcher n = COLLECTED.matcher(l), m = MEDAL.matcher(l);
            if (n.matches()) collected(n.group(1), now);
            else if (m.matches()) {
                medal = m.group(1);
                collected(m.group(2), now);
            } else if (c != null && c != mine) {
                mine = c;
                judged = c;
                collected = -1;
                medal = "";
                pace.clear();
            }
        }
    }

    private void collected(String number, long now) {
        long n = Long.parseLong(number.replace(",", ""));
        if (n == collected) return;
        if (n < collected) pace.clear();
        collected = n;
        pace.addLast(new Sample(now, n));
        while (now - pace.getFirst().at() > PACE_WINDOW) pace.removeFirst();
    }

    /** The crop you are collecting in the contest that is on, or null. */
    public Crop mine() { return mine; }
    /** How many so far, -1 if the sidebar has not said. */
    public long collected() { return collected; }
    /** "SILVER", or "" while you have none. */
    public String medal() { return medal; }
    /** "Top 4.2%", or "". */
    public String top() { return top; }

    /** What you would end on if you keep going like the last two minutes, or -1. Stops counting on while you stand still. */
    public long atThisPace(long now) {
        if (running == 0 || pace.size() < 2) return -1;
        Sample first = pace.getFirst();
        long span = Math.max(now, pace.getLast().at()) - first.at();
        if (span < PACE_MIN) return -1;
        long left = Math.max(0, running + LENGTH - now);
        return collected + Math.round((collected - first.amount()) * (double) left / span);
    }

    // ------------------------------------------------------------------ results

    /** Jacob's results in chat. True if your best changed. */
    public boolean chat(String line) {
        Matcher p = PLACED.matcher(line), r = RESULT.matcher(line), b = BEST.matcher(line);
        if (p.matches()) {
            judged = Crop.byName(p.group(2));
            return false;
        }
        String number = r.matches() ? r.group(1) : b.matches() ? b.group(1) : null;
        if (number == null || judged == null) return false;
        long n = Long.parseLong(number.replace(",", ""));
        if (n <= best(judged)) return false;
        results.best.put(judged, n);
        return true;
    }

    /** The most you have collected in one contest, 0 if none has been seen. */
    public long best(Crop c) { return results.best.getOrDefault(c, 0L); }

    public static String medalName(String medal) {
        return medal.isEmpty() ? "" : medal.charAt(0) + medal.substring(1).toLowerCase(Locale.ROOT);
    }
}

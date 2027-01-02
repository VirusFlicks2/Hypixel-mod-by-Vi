package vi.modid.dungeons;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out the quickest order for the secrets still left in a room, from any spot in it. The route's own numbers are
 * only used as hints: "t3" is a block to teleport onto, t3 to t4 is a jump its maker could do, and "s2 unlock" has to
 * come before s2. Everything else is measured: how far it is, and whether one spot can be seen from another.
 * Times are estimates, since nothing here knows where the floor is. Plain Java, no Minecraft classes, so it can be
 * tested on its own.
 */
public final class SecretRoute {
    /** You count as being at a stop this close to it. */
    static final double AT_SPOT = 1.7, CLICK_REACH = 4.5;
    /** Above this many secrets the order is the nearest one each time, not the best of every order. */
    private static final int MAX_EXACT = 14;
    /** Seconds another first secret, or another first stop, must save before the route switches to it. */
    private static final double KEEP_SECRET = 0.8, KEEP_STOP = 0.4;
    private static final double FAR = 1e6;

    private static final Pattern SPOT = Pattern.compile("^(?:t\\s?(\\d+)|(\\d+)\\s?t)\\b");
    private static final Pattern SECRET = Pattern.compile("\\b(?:s\\s?(\\d+)|(\\d+)\\s?s)\\b");

    /** Where to go: the stops up to and including the next secret, then every secret left in order. */
    public record Plan(List<Integer> stops, List<Integer> secrets, double seconds) {}

    private final List<OdinWaypoint> nodes = new ArrayList<>();
    /** How many of the nodes, from the front, are teleport spots. The others are secrets. */
    private final int spots;
    private final int[] number;
    /** For each secret, the secrets that are locked until it is taken, as bits. */
    private final long[] opens;

    public SecretRoute(List<OdinWaypoint> room) {
        for (OdinWaypoint w : room) if (!w.secret() && number(SPOT, w) >= 0) nodes.add(w);
        spots = nodes.size();
        for (OdinWaypoint w : room) if (w.secret() && nodes.size() - spots < 62) nodes.add(w);
        number = new int[nodes.size()];
        for (int i = 0; i < number.length; i++) number[i] = number(i < spots ? SPOT : SECRET, nodes.get(i));
        opens = new long[nodes.size() - spots];
        for (int i = 0; i < opens.length; i++) {
            if (!unlocks(i)) continue;
            Matcher m = SECRET.matcher(title(nodes.get(spots + i)));
            while (m.find()) {
                int n = Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2));
                for (int j = 0; j < opens.length; j++) if (number[spots + j] == n && !unlocks(j)) opens[i] |= 1L << j;
            }
        }
    }

    private static String title(OdinWaypoint w) { return w.title() == null ? "" : w.title().toLowerCase(Locale.ROOT); }

    private static int number(Pattern p, OdinWaypoint w) {
        Matcher m = p.matcher(title(w));
        return m.find() ? Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2)) : -1;
    }

    private boolean unlocks(int secret) { return title(nodes.get(spots + secret)).contains("unlock"); }

    public int size() { return nodes.size(); }
    public OdinWaypoint node(int i) { return nodes.get(i); }
    public boolean isSpot(int i) { return i < spots; }

    /**
     * The best way through the secrets left, or null if there are none.
     *
     * @param me    your feet {x, y, z}
     * @param at    where you end up at each node {x, y, z}: on top of a spot's block, at a secret
     * @param iSee  whether you can see each node from where you are
     * @param sees  whether each node can be seen from each other node
     * @param taken whether each node is a secret that is gone
     * @param warp  how far your Etherwarp reaches in blocks, 0 if you have none
     * @param last  the plan shown until now, or null. It is kept unless another one is clearly quicker.
     */
    public Plan plan(double[] me, double[][] at, boolean[] iSee, boolean[][] sees, boolean[] taken, double warp, Plan last) {
        int n = nodes.size();
        List<Integer> left = new ArrayList<>();
        long there = 0;
        for (int s = spots; s < n; s++) if (!taken[s]) there |= 1L << (s - spots);
        for (int s = spots; s < n; s++) {
            long o = opens[s - spots];
            // a lever is no use once everything behind it is taken
            if (!taken[s] && (o == 0 || (o & there) != 0)) left.add(s);
        }
        if (left.isEmpty()) return null;

        // quickest way between nodes, passing only through teleport spots
        double[][] t = new double[n][n];
        int[][] via = new int[n][n];
        for (int i = 0; i < n; i++) {
            Arrays.fill(via[i], -1);
            for (int j = 0; j < n; j++) t[i][j] = i == j ? 0 : step(at[i], at[j], sees[i][j], follows(i, j), isSpot(j), warp);
        }
        for (int k = 0; k < spots; k++) for (int i = 0; i < n; i++) for (int j = 0; j < n; j++)
            if (t[i][k] + t[k][j] < t[i][j] - 1e-9) { t[i][j] = t[i][k] + t[k][j]; via[i][j] = k; }

        // from you to each node: which spot to go to first (the node itself if straight there)
        int keep = last == null || last.stops().isEmpty() ? -1 : last.stops().get(0);
        double[] first = new double[n];
        int here = -1; // the spot you stand on: the maker's jump from it is open to you too
        for (int i = 0; i < spots; i++) if (dist(me, at[i]) < AT_SPOT) here = i;
        for (int i = 0; i < n; i++)
            first[i] = step(me, at[i], iSee[i], here >= 0 && follows(here, i), isSpot(i), warp) - (i == keep ? KEEP_STOP : 0);
        double[] from = new double[n];
        int[] start = new int[n];
        for (int j = 0; j < n; j++) {
            from[j] = first[j];
            start[j] = j;
            for (int k = 0; k < spots; k++) if (first[k] + t[k][j] < from[j] - 1e-9) { from[j] = first[k] + t[k][j]; start[j] = k; }
        }

        int keepSecret = last == null || last.secrets().isEmpty() ? -1 : last.secrets().get(0);
        for (int s : left) if (s == keepSecret) from[s] -= KEEP_SECRET;
        List<Integer> order = left.size() <= MAX_EXACT ? exact(left, from, t) : nearest(left, from, t);

        int goal = order.get(0);
        List<Integer> stops = new ArrayList<>();
        stops.add(start[goal]);
        if (start[goal] != goal) { between(start[goal], goal, via, stops); stops.add(goal); }
        // if you already stand on one of the stops, go on from there
        for (int i = stops.size() - 2; i >= 0; i--) if (dist(me, at[stops.get(i)]) < AT_SPOT) { stops.subList(0, i + 1).clear(); break; }
        double sum = from[goal] + (goal == keepSecret ? KEEP_SECRET : 0);
        for (int i = 1; i < order.size(); i++) sum += t[order.get(i - 1)][order.get(i)];
        return new Plan(List.copyOf(stops), order, sum);
    }

    private static void between(int a, int b, int[][] via, List<Integer> out) {
        int k = via[a][b];
        if (k < 0) return;
        between(a, k, via, out);
        out.add(k);
        between(k, b, via, out);
    }

    /** True if the route's maker teleports from the first spot straight to the second. */
    private boolean follows(int a, int b) { return isSpot(a) && isSpot(b) && number[b] == number[a] + 1; }

    /** Estimated seconds from one place to another without stopping in between. */
    private static double step(double[] a, double[] b, boolean seen, boolean known, boolean spot, double warp) {
        double flat = Math.hypot(a[0] - b[0], a[2] - b[2]), up = b[1] - a[1], d = dist(a, b);
        if (d < AT_SPOT || !spot && seen && d < CLICK_REACH) return 0.2;
        // the sword that Etherwarps also has Instant Transmission (12 blocks a click), so open ground goes faster with it
        boolean sword = warp > 0;
        double walk = 0.3 + flat * (sword ? 0.07 : 0.12) + (up > 0 ? up * (sword ? 0.2 : 0.35) : -up * 0.04);
        // out of sight means a wall or a floor in between, so a detour
        if (!seen) walk = walk * 1.8 + 1.5;
        if (d > warp) return walk;
        // next to a secret you still have to find a block to land on
        if (seen) return Math.min(walk, spot ? 0.7 : 1.3);
        // the maker's own jump: probably something to break in the way first
        return known ? Math.min(walk, 1.4) : walk;
    }

    private static double dist(double[] a, double[] b) {
        double x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
        return Math.sqrt(x * x + y * y + z * z);
    }

    /** Secrets that must be taken before this one, as bits of their place in the list. */
    private int before(int secret, List<Integer> left) {
        int bits = 0;
        for (int i = 0; i < left.size(); i++) if ((opens[left.get(i) - spots] >> (secret - spots) & 1) != 0) bits |= 1 << i;
        return bits;
    }

    /** Tries every order, by working out the quickest way to finish from each set of taken secrets. */
    private List<Integer> exact(List<Integer> left, double[] from, double[][] t) {
        int m = left.size(), full = (1 << m) - 1;
        int[] before = new int[m];
        for (int i = 0; i < m; i++) before[i] = before(left.get(i), left);
        double[][] best = new double[full + 1][m]; // seconds still to go with this set taken, standing at the last one
        int[][] next = new int[full + 1][m];
        for (int set = full - 1; set > 0; set--) for (int at = 0; at < m; at++) {
            if ((set >> at & 1) == 0) continue;
            double b = FAR;
            for (int j = 0; j < m; j++) {
                if ((set >> j & 1) != 0 || (before[j] & ~set) != 0) continue;
                double c = t[left.get(at)][left.get(j)] + best[set | 1 << j][j];
                if (c < b) { b = c; next[set][at] = j; }
            }
            best[set][at] = b;
        }
        int at = 0;
        double b = Double.MAX_VALUE;
        for (int j = 0; j < m; j++) if (before[j] == 0 && from[left.get(j)] + best[1 << j][j] < b) { b = from[left.get(j)] + best[1 << j][j]; at = j; }
        List<Integer> out = new ArrayList<>();
        for (int set = 1 << at; ; set |= 1 << at) {
            out.add(left.get(at));
            if (set == full) return out;
            at = next[set][at];
        }
    }

    private List<Integer> nearest(List<Integer> left, double[] from, double[][] t) {
        List<Integer> rest = new ArrayList<>(left), out = new ArrayList<>();
        while (!rest.isEmpty()) {
            int best = -1;
            double b = Double.MAX_VALUE;
            for (int s : rest) {
                boolean locked = false;
                for (int o : rest) if ((opens[o - spots] >> (s - spots) & 1) != 0) locked = true;
                double c = out.isEmpty() ? from[s] : t[out.get(out.size() - 1)][s];
                if (!locked && c < b) { b = c; best = s; }
            }
            rest.remove((Integer) best);
            out.add(best);
        }
        return out;
    }
}

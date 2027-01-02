package vi.modid.dungeons;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Finds a way on foot from where you stand to the next stop of a route, going around walls instead of through them. The
 * way ends at the stop, or earlier at a place the stop can be Etherwarped to from. Blocks the route says to break can be
 * walked through, at a price, and are reported. It is done in small pieces, so the game doesn't stutter.
 * Plain Java, no Minecraft classes, so it can be tested on its own.
 */
public final class RoutePath {
    public enum Cell { FREE, SOLID, BREAK, CLIMB, AVOID }

    public record Pos(int x, int y, int z) {}

    public interface World {
        Cell at(int x, int y, int z);
        /** The blocks to break to see the stop with your feet at this place: empty if it is in view, null if it can't be seen. */
        List<Pos> look(double x, double y, double z);
    }

    /** points: where your feet go. breaks: blocks to break on the way. arrives: false if it only gets you closer. */
    public record Way(List<Pos> points, Set<Pos> breaks, boolean arrives) {}

    private static final int MAX_PLACES = 9000, MAX_DROP = 30;
    private static final double WALK = 0.07, DIAGONAL = 0.099, BREAK = 0.8, NEAR = 1.7, REACH = 4.3;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private record Open(Pos pos, double cost) {}

    private final World world;
    private final double[] stop;
    private final boolean spot;
    private final double warp;
    private final PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Double.compare(a.cost, b.cost));
    private final Map<Pos, Double> cost = new HashMap<>();
    private final Map<Pos, Pos> before = new HashMap<>();
    private final Set<Pos> done = new HashSet<>();
    private Pos best, closest;
    private double bestCost = Double.MAX_VALUE, closestDist = Double.MAX_VALUE;
    private List<Pos> bestLook = List.of();
    private Way way;

    /**
     * @param feet where your feet are
     * @param stop where to go: on top of a teleport spot's block, or the middle of a secret's
     * @param spot true for a teleport spot, false for a secret
     * @param warp how far you can Etherwarp, 0 if you can't
     */
    public RoutePath(World world, Pos feet, double[] stop, boolean spot, double warp) {
        this.world = world;
        this.stop = stop;
        this.spot = spot;
        this.warp = warp;
        Pos p = feet;
        for (int i = 0; i < MAX_DROP && !stands(p); i++) p = new Pos(p.x, p.y - 1, p.z);
        if (!stands(p)) p = feet;
        cost.put(p, 0.0);
        open.add(new Open(p, 0));
    }

    /** Looks at up to this many more places. Returns the way once it is known, null while still searching. */
    public Way search(int places) {
        while (way == null && places-- > 0) {
            Open o = open.poll();
            if (o == null || done.size() >= MAX_PLACES || o.cost >= bestCost) { finish(); break; }
            if (!done.add(o.pos)) { places++; continue; }
            arrive(o.pos, o.cost);
            spread(o.pos, o.cost);
        }
        return way;
    }

    /** Is the stop reached, or can it be warped to, from here? */
    private void arrive(Pos p, double c) {
        double d = Math.sqrt(sq(p.x + 0.5 - stop[0]) + sq(p.y - stop[1]) + sq(p.z + 0.5 - stop[2]));
        if (d < closestDist) { closestDist = d; closest = p; }
        if (spot && d < NEAR) { better(p, c, List.of()); return; }
        boolean close = !spot && d < REACH;
        // looking is slow, so far away only every other place is tried
        if (!close && (d > warp || (p.x & 1) != 0 || (p.z & 1) != 0) && before.containsKey(p)) return;
        if (!close && d > warp) return;
        double extra = close ? 0 : spot ? 0.7 : 1.3;
        if (c + extra >= bestCost) return;
        List<Pos> look = world.look(p.x + 0.5, p.y, p.z + 0.5);
        if (look != null) better(p, c + extra + look.size() * BREAK, look);
    }

    private void better(Pos p, double c, List<Pos> look) {
        if (c >= bestCost) return;
        bestCost = c;
        best = p;
        bestLook = look;
    }

    private void spread(Pos p, double c) {
        for (int i = 0; i < SIDES.length; i++) {
            int dx = SIDES[i][0], dz = SIDES[i][1];
            Pos q = new Pos(p.x + dx, p.y, p.z + dz);
            double through = body(q);
            if (i >= 4) { // no cutting corners
                if (through == 0 && body(new Pos(p.x + dx, p.y, p.z)) == 0 && body(new Pos(p.x, p.y, p.z + dz)) == 0) fall(p, q, c + DIAGONAL);
                continue;
            }
            if (through >= 0) fall(p, q, c + WALK + through);
            // one block up
            Pos up = new Pos(q.x, p.y + 1, q.z);
            double over = body(up);
            if (floor(q) && over >= 0 && free(new Pos(p.x, p.y + 2, p.z))) go(p, up, c + 0.2 + over);
            // over a gap
            if (through == 0 && !floor(below(q))) for (int n = 2; n <= 4; n++) {
                Pos land = new Pos(p.x + dx * n, p.y, p.z + dz * n);
                if (body(land) != 0 || !free(new Pos(land.x, land.y + 2, land.z))) break;
                if (stands(land)) { go(p, land, c + 0.3 + n * WALK); break; }
            }
        }
        if (world.at(p.x, p.y, p.z) == Cell.CLIMB && free(new Pos(p.x, p.y + 2, p.z))) go(p, new Pos(p.x, p.y + 1, p.z), c + 0.3);
        Pos down = below(p);
        Cell under = world.at(down.x, down.y, down.z);
        if (under == Cell.BREAK) fall(p, down, c + BREAK);
        else if (under == Cell.CLIMB) go(p, down, c + 0.2);
    }

    /** Goes to a place, and down from there if there is no floor. */
    private void fall(Pos from, Pos to, double c) {
        for (int i = 0; i <= MAX_DROP; i++) {
            if (stands(to)) { go(from, to, c + i * 0.03); return; }
            to = below(to);
            if (!free(to)) return;
        }
    }

    private void go(Pos from, Pos to, double c) {
        if (done.contains(to) || cost.getOrDefault(to, Double.MAX_VALUE) <= c) return;
        cost.put(to, c);
        before.put(to, from);
        open.add(new Open(to, c));
    }

    private static Pos below(Pos p) { return new Pos(p.x, p.y - 1, p.z); }

    private boolean free(Pos p) { Cell c = world.at(p.x, p.y, p.z); return c == Cell.FREE || c == Cell.CLIMB; }

    private boolean floor(Pos p) { Cell c = world.at(p.x, p.y, p.z); return c == Cell.SOLID || c == Cell.BREAK; }

    private boolean stands(Pos p) { return world.at(p.x, p.y, p.z) == Cell.CLIMB || floor(below(p)); }

    /** What it costs to stand here: 0 if there is room, more if blocks must be broken, -1 if it can't be done. */
    private double body(Pos p) {
        double c = 0;
        for (int i = 0; i < 2; i++) {
            Cell k = world.at(p.x, p.y + i, p.z);
            if (k == Cell.SOLID || k == Cell.AVOID) return -1;
            if (k == Cell.BREAK) c += BREAK;
        }
        return c;
    }

    private void finish() {
        Pos end = best != null ? best : closest;
        List<Pos> points = new ArrayList<>();
        for (Pos p = end; p != null; p = before.get(p)) points.add(p);
        Collections.reverse(points);
        Set<Pos> breaks = new LinkedHashSet<>();
        for (int i = 0; i < points.size(); i++) {
            Pos p = points.get(i);
            // also what you fall through on the way down
            int top = i == 0 ? p.y : Math.max(p.y, points.get(i - 1).y);
            for (int y = top + 1; y >= p.y; y--) if (world.at(p.x, y, p.z) == Cell.BREAK) breaks.add(new Pos(p.x, y, p.z));
        }
        breaks.addAll(best != null ? bestLook : List.of());
        way = new Way(List.copyOf(points), breaks, best != null);
    }

    private static double sq(double d) { return d * d; }

    /** A line through these points with its corners rounded off: {x, y, z} each. */
    public static List<double[]> curve(List<double[]> points) {
        List<double[]> line = points;
        for (int round = 0; round < 2; round++) {
            if (line.size() < 3) return line;
            List<double[]> next = new ArrayList<>();
            next.add(line.get(0));
            for (int i = 0; i + 1 < line.size(); i++) {
                next.add(mix(line.get(i), line.get(i + 1), 0.25));
                next.add(mix(line.get(i), line.get(i + 1), 0.75));
            }
            next.add(line.get(line.size() - 1));
            line = next;
        }
        return line;
    }

    private static double[] mix(double[] a, double[] b, double t) {
        return new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }
}

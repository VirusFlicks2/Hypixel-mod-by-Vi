package vi.modid.dungeons.puzzles;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Remembers which Teleport Maze pads you have used and guesses the next one. Each teleport turns you towards the pad
 * that leads to the chest, so the guess is the pad in your room that lies that way. Plain Java, in world blocks.
 */
public final class Maze {
    private static final int ROOM = 4;
    private static final double ON_PAD = 1.6, REACH = 40, MARGIN = 0.75;

    private final List<int[]> pads; // {x, z} of each pad's block
    private final int end, start;
    private final Set<Integer> used = new LinkedHashSet<>();
    private Set<Integer> maybe = Set.of();
    private int next = -1;

    /** pads: four for each small room, room by room, then the one at the chest, then the one at the way in. */
    public Maze(List<int[]> pads) {
        this.pads = pads;
        end = pads.size() - 2;
        start = pads.size() - 1;
    }

    /** Numbers of the used pads. */
    public Set<Integer> used() { return used; }

    /** The pad to take next, or -1 when there is nothing to go on. */
    public int next() { return next; }

    /** The one pad that every look so far went over, or -1 while there are more. That is the one to the chest. */
    public int found() { return maybe.size() == 1 ? maybe.iterator().next() : -1; }

    /**
     * The server moved you from one place to another and now you look this way. True if it was from one pad to another.
     * Only for real teleports: two pads can be 2 blocks apart, with a wall between them.
     */
    public boolean moved(double fromX, double fromZ, double x, double z, float yaw) {
        int left = near(fromX, fromZ), here = near(x, z);
        if (left < 0 || here < 0 || left / ROOM == here / ROOM && here < end) return false; // not pad to pad: a pad never leads to its own room
        used.add(left);
        used.add(here);
        guess(here, x, z, yaw);
        return true;
    }

    private void guess(int here, double x, double z, float yaw) {
        next = -1;
        if (here == end) { maybe = Set.of(); return; }
        if (here == start) { maybe = without(maybe); return; } // back at the way in, this look says nothing
        Set<Integer> seen = new LinkedHashSet<>();
        for (int i = 0; i < end; i++) if (!used.contains(i) && inLook(pads.get(i), x, z, yaw)) seen.add(i);
        Set<Integer> both = without(maybe);
        both.retainAll(seen);
        maybe = !both.isEmpty() ? both : !seen.isEmpty() ? seen : without(maybe);

        double best = Double.MAX_VALUE;
        for (int i = here / ROOM * ROOM, last = i + ROOM; i < last; i++) {
            if (used.contains(i)) continue;
            double off = offLook(pads.get(i), x, z, yaw) - (maybe.contains(i) ? 1000 : 0);
            if (off < best) { best = off; next = i; }
        }
    }

    private Set<Integer> without(Set<Integer> s) {
        Set<Integer> out = new LinkedHashSet<>(s);
        out.removeAll(used);
        return out;
    }

    private int near(double x, double z) {
        int best = -1;
        double d = ON_PAD;
        for (int i = 0; i < pads.size(); i++) {
            double to = Math.hypot(pads.get(i)[0] + 0.5 - x, pads.get(i)[1] + 0.5 - z);
            if (to < d) { d = to; best = i; }
        }
        return best;
    }

    /** True if looking this way from here goes over the pad, or close past it. */
    private static boolean inLook(int[] pad, double x, double z, float yaw) {
        double near = 0, far = REACH;
        double[][] axes = {{x, -Math.sin(Math.toRadians(yaw)), pad[0]}, {z, Math.cos(Math.toRadians(yaw)), pad[1]}};
        for (double[] a : axes) {
            double lo = a[2] - MARGIN, hi = a[2] + 1 + MARGIN;
            if (Math.abs(a[1]) < 1e-9) { if (a[0] < lo || a[0] > hi) return false; continue; }
            double t1 = (lo - a[0]) / a[1], t2 = (hi - a[0]) / a[1];
            near = Math.max(near, Math.min(t1, t2));
            far = Math.min(far, Math.max(t1, t2));
        }
        return near <= far;
    }

    /** Degrees between where you look and the pad. */
    private static double offLook(int[] pad, double x, double z, float yaw) {
        double to = Math.toDegrees(Math.atan2(x - pad[0] - 0.5, pad[1] + 0.5 - z));
        double d = Math.floorMod(Math.round((to - yaw) * 100), 36000L) / 100.0;
        return Math.min(d, 360 - d);
    }
}

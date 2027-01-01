package vi.modid.dungeons.puzzles;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Remembers which Teleport Maze pads you have used: the one you stepped on and the one you came out on. Plain Java. */
public final class Maze {
    private static final double ON_PAD = 1.6, JUMP = 4;

    private final List<int[]> pads; // {x, z} of each pad's block in the world
    private final Set<Integer> used = new LinkedHashSet<>();

    public Maze(List<int[]> pads) { this.pads = pads; }

    /** Numbers of the used pads. */
    public Set<Integer> used() { return used; }

    /** Where you were a moment ago and where you are now. A jump from one pad to another is a teleport. True if it was one. */
    public boolean moved(double fromX, double fromZ, double x, double z) {
        if (Math.hypot(x - fromX, z - fromZ) < JUMP) return false;
        int left = near(fromX, fromZ), here = near(x, z);
        if (left < 0 || here < 0) return false; // some other teleport, such as a pearl or a leap
        used.add(left);
        used.add(here);
        return true;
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
}

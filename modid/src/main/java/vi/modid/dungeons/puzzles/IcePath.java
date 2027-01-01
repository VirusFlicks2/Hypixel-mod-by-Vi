package vi.modid.dungeons.puzzles;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Fewest hits to bring the Ice Path silverfish to the gate. Each hit slides it straight on until something stops it. Plain Java. */
public final class IcePath {
    private IcePath() {}

    public static final int SIZE = 17;
    /** The gate is the middle three squares of the last row (z 16). */
    private static final int GATE_FROM = 7, GATE_TO = 9;

    public static boolean atGate(int x, int z) { return z == SIZE - 1 && x >= GATE_FROM && x <= GATE_TO; }

    /** blocked[x][z]. Returns the {x, z} squares it stops on, the start first. Empty if there is no way or it is already there. */
    public static List<int[]> solve(boolean[][] blocked, int startX, int startZ) {
        int[] from = new int[SIZE * SIZE];
        java.util.Arrays.fill(from, -1);
        int start = startX * SIZE + startZ;
        from[start] = start;
        ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            int at = queue.poll();
            if (atGate(at / SIZE, at % SIZE)) {
                List<int[]> path = new ArrayList<>();
                for (int p = at; p != start; p = from[p]) path.add(new int[]{p / SIZE, p % SIZE});
                if (path.isEmpty()) return path;
                path.add(new int[]{startX, startZ});
                Collections.reverse(path);
                return path;
            }
            for (int[] d : new int[][]{{0, 1}, {1, 0}, {-1, 0}, {0, -1}}) {
                int x = at / SIZE, z = at % SIZE;
                while (free(blocked, x + d[0], z + d[1])) { x += d[0]; z += d[1]; }
                int to = x * SIZE + z;
                if (from[to] < 0) { from[to] = at; queue.add(to); }
            }
        }
        return List.of();
    }

    private static boolean free(boolean[][] blocked, int x, int z) {
        return x >= 0 && z >= 0 && x < SIZE && z < SIZE && !blocked[x][z];
    }
}

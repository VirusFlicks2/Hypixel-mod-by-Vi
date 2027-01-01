package vi.modid.dungeons.puzzles;

import java.util.ArrayList;
import java.util.List;

/** Finds a walk over every free square of one Ice Fill floor, in the middle of the near side, out in the middle of the far side. Plain Java. */
public final class IceFill {
    private IceFill() {}

    /** More steps than any real floor needs, so a floor that can't be solved never freezes the game. */
    private static final int MAX_TRIES = 400_000;
    private static final int[][] DIRS = {{0, 1}, {1, 0}, {-1, 0}, {0, -1}};

    /** blocked[x][z], z going away from the entrance. Returns {x, z} squares in walking order, empty if there is no way. */
    public static List<int[]> solve(boolean[][] blocked) {
        int n = blocked.length, mid = n / 2, free = 0;
        for (boolean[] row : blocked) for (boolean b : row) if (!b) free++;
        List<int[]> path = new ArrayList<>();
        if (blocked[mid][0] || blocked[mid][n - 1]) return path;
        boolean[][] used = new boolean[n][];
        for (int x = 0; x < n; x++) used[x] = blocked[x].clone();
        used[mid][0] = true;
        path.add(new int[]{mid, 0});
        int[] tries = {MAX_TRIES};
        return walk(used, path, free - 1, 0, tries) ? path : new ArrayList<>();
    }

    private static boolean walk(boolean[][] used, List<int[]> path, int left, int lastDir, int[] tries) {
        int n = used.length, x = path.getLast()[0], z = path.getLast()[1];
        if (left == 0) return x == n / 2 && z == n - 1;
        if (x == n / 2 && z == n - 1 || --tries[0] < 0 || !reachable(used, x, z, left)) return false;
        for (int k = 0; k < 4; k++) {
            int d = (lastDir + k) % 4; // straight on first, for fewer turns
            int nx = x + DIRS[d][0], nz = z + DIRS[d][1];
            if (nx < 0 || nz < 0 || nx >= n || nz >= n || used[nx][nz]) continue;
            used[nx][nz] = true;
            path.add(new int[]{nx, nz});
            if (walk(used, path, left - 1, d, tries)) return true;
            path.removeLast();
            used[nx][nz] = false;
        }
        return false;
    }

    /** False as soon as some free square is cut off. */
    private static boolean reachable(boolean[][] used, int x, int z, int left) {
        int n = used.length, count = 0, top = 0;
        boolean[] seen = new boolean[n * n];
        int[] stack = new int[n * n + 1];
        stack[top++] = x * n + z;
        seen[x * n + z] = true;
        while (top > 0) {
            int at = stack[--top];
            for (int[] d : DIRS) {
                int nx = at / n + d[0], nz = at % n + d[1];
                if (nx < 0 || nz < 0 || nx >= n || nz >= n || used[nx][nz] || seen[nx * n + nz]) continue;
                seen[nx * n + nz] = true;
                stack[top++] = nx * n + nz;
                count++;
            }
        }
        return count == left;
    }
}

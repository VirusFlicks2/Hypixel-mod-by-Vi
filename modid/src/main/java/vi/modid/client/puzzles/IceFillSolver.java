package vi.modid.client.puzzles;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import vi.modid.dungeons.puzzles.IceFill;
import vi.modid.render.WorldRender;

import java.util.ArrayList;
import java.util.List;

/** Ice Fill: a line over every square of each floor, in walking order. The part you have walked goes away. */
final class IceFillSolver extends PuzzleSolver {
    /** y you walk at, first z and size of the three floors. The middle of each is at x 15. */
    private static final int[][] FLOORS = {{70, 7, 3}, {71, 12, 5}, {72, 19, 7}};
    private static final int MID_X = 15;

    private record Step(int x, int y, int z, Block ice) {}

    private final List<List<Step>> paths = new ArrayList<>(List.of(List.of(), List.of(), List.of()));
    private final boolean[] tried = new boolean[3];

    @Override void tick(Minecraft mc, PuzzleRoom room) {
        for (int i = 0; i < FLOORS.length; i++) {
            if (tried[i]) continue;
            paths.set(i, solve(room, i));
            if (tried[i]) return; // one floor a tick
        }
    }

    private List<Step> solve(PuzzleRoom room, int floor) {
        int y = FLOORS[floor][0], z0 = FLOORS[floor][1], n = FLOORS[floor][2], x0 = MID_X - n / 2;
        boolean[][] blocked = new boolean[n][n];
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) {
            if (!room.loaded(x0 + x, z0 + z) || room.block(x0 + x, y - 1, z0 + z).isAir()) return List.of(); // not there yet
            blocked[x][z] = !room.block(x0 + x, y, z0 + z).isAir();
        }
        tried[floor] = true;
        List<Step> out = new ArrayList<>();
        for (int[] s : IceFill.solve(blocked)) {
            int x = x0 + s[0], z = z0 + s[1];
            out.add(new Step(x, y, z, room.block(x, y - 1, z).getBlock()));
        }
        log("floor " + (floor + 1) + ": " + (out.isEmpty() ? "no way found" : out.size() + " steps"));
        return out;
    }

    @Override void draw(WorldRender.Frame f, PuzzleRoom room, float width) {
        for (List<Step> path : paths) {
            int from = 0; // the last square walked: its ice has turned into another block
            for (int i = 0; i < path.size(); i++) {
                Step s = path.get(i);
                if (room.block(s.x, s.y - 1, s.z).getBlock() != s.ice) from = i;
            }
            List<Vec3> line = new ArrayList<>();
            for (int i = from; i < path.size(); i++) line.add(room.middle(path.get(i).x, path.get(i).y + 0.1, path.get(i).z));
            if (line.size() < 2) continue;
            f.line(line, YELLOW, width);
            f.line(line.get(0), line.get(1), GREEN, width * 1.5f);
        }
    }

    @Override void reset() {
        for (int i = 0; i < tried.length; i++) { tried[i] = false; paths.set(i, List.of()); }
    }
}

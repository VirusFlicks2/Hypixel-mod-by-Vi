package vi.modid.client.puzzles;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import vi.modid.core.Setting;
import vi.modid.dungeons.puzzles.Maze;
import vi.modid.render.WorldRender;

import java.util.ArrayList;
import java.util.List;

/**
 * Teleport Maze: pads you have used turn red, and a line goes to the best guess for the next one. The guess is yellow,
 * and green once it is the only pad left that can lead to the chest.
 */
final class MazeSolver extends PuzzleSolver {
    private static final int Y = 69;
    private static final double FEET = 1.3;
    /** The lowest corner pad of each of the seven small rooms. The other three are 6 blocks on. */
    private static final int[][] ROOMS = {{4, 6}, {4, 14}, {4, 22}, {12, 22}, {20, 22}, {20, 14}, {20, 6}};
    private static final int[][] PADS = pads();

    private final Setting.Bool line;
    private Maze maze;
    private double lastX, lastZ;

    MazeSolver(Setting.Bool line) { this.line = line; }

    /** Room by room, then the one at the chest and the one at the way in. */
    private static int[][] pads() {
        List<int[]> out = new ArrayList<>();
        for (int[] r : ROOMS) for (int x = 0; x <= 6; x += 6) for (int z = 0; z <= 6; z += 6) out.add(new int[]{r[0] + x, r[1] + z});
        out.add(new int[]{15, 14});
        out.add(new int[]{15, 12});
        return out.toArray(new int[0][]);
    }

    @Override void tick(Minecraft mc, PuzzleRoom room) {
        if (maze == null) {
            List<int[]> world = new ArrayList<>();
            for (int[] p : PADS) world.add(new int[]{room.placement().worldX(p[0], p[1]), room.placement().worldZ(p[0], p[1])});
            maze = new Maze(world);
        }
        lastX = mc.player.getX();
        lastZ = mc.player.getZ();
    }

    /** Right as the server moves you, so the way you look is still the one it gave you. */
    @Override void teleported(Minecraft mc, PuzzleRoom room) {
        if (maze == null) return;
        double x = mc.player.getX(), z = mc.player.getZ();
        float yaw = mc.player.getYRot();
        if (maze.moved(lastX, lastZ, x, z, yaw))
            log("used pads " + maze.used() + ", looking " + yaw + ", next " + maze.next() + ", found " + maze.found());
        lastX = x;
        lastZ = z;
    }

    @Override void draw(WorldRender.Frame f, PuzzleRoom room, float width) {
        if (maze == null) return;
        for (int i : maze.used()) PuzzleRoom.mark(f, pad(room, i), RED, width);
        if (!line.get()) return;
        int next = maze.next(), found = maze.found();
        if (found >= 0) PuzzleRoom.mark(f, pad(room, found), GREEN, width);
        if (next < 0) return;
        int color = next == found ? GREEN : YELLOW;
        if (next != found) PuzzleRoom.mark(f, pad(room, next), YELLOW, width);
        f.line(f.cameraPos().add(0, -FEET, 0), room.middle(PADS[next][0], Y + 1, PADS[next][1]), color, width);
    }

    private static AABB pad(PuzzleRoom room, int i) {
        BlockPos p = room.at(PADS[i][0], Y, PADS[i][1]);
        return new AABB(p).setMaxY(Y + 0.85).inflate(0.01);
    }

    @Override void reset() { maze = null; }
}

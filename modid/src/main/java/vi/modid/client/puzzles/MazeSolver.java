package vi.modid.client.puzzles;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import vi.modid.dungeons.puzzles.Maze;
import vi.modid.render.WorldRender;

import java.util.ArrayList;
import java.util.List;

/** Teleport Maze: pads you have used turn red, so you don't take them twice. It doesn't look for the right one. */
final class MazeSolver extends PuzzleSolver {
    private static final int Y = 69;
    private static final int[][] PADS = pads();

    private Maze maze;
    private double lastX, lastZ;

    /** Four in each of the seven small rooms, the one at the chest and the one at the way in. */
    private static int[][] pads() {
        List<int[]> out = new ArrayList<>();
        for (int x : new int[]{4, 10, 20, 26}) for (int z : new int[]{6, 12, 14, 20, 22, 28}) out.add(new int[]{x, z});
        for (int x : new int[]{12, 18}) for (int z : new int[]{22, 28}) out.add(new int[]{x, z});
        out.add(new int[]{15, 14});
        out.add(new int[]{15, 12});
        return out.toArray(new int[0][]);
    }

    @Override void tick(Minecraft mc, PuzzleRoom room) {
        double x = mc.player.getX(), z = mc.player.getZ();
        if (maze == null) {
            List<int[]> world = new ArrayList<>();
            for (int[] p : PADS) world.add(new int[]{room.placement().worldX(p[0], p[1]), room.placement().worldZ(p[0], p[1])});
            maze = new Maze(world);
        } else if (maze.moved(lastX, lastZ, x, z)) log("used pads " + maze.used());
        lastX = x;
        lastZ = z;
    }

    @Override void draw(WorldRender.Frame f, PuzzleRoom room, float width) {
        if (maze == null) return;
        for (int i : maze.used()) {
            BlockPos p = room.at(PADS[i][0], Y, PADS[i][1]);
            PuzzleRoom.mark(f, new AABB(p).setMaxY(Y + 0.85).inflate(0.01), RED, width);
        }
    }

    @Override void reset() { maze = null; }
}

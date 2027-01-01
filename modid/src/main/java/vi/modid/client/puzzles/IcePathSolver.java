package vi.modid.client.puzzles;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.phys.Vec3;
import vi.modid.dungeons.puzzles.IcePath;
import vi.modid.render.WorldRender;

import java.util.ArrayList;
import java.util.List;

/**
 * Ice Path: the line is the way the silverfish has to slide, the green part is your next hit. Worked out again whenever it stops.
 * Where the ice lies was looked up in Skyblocker; none of its code is used.
 */
final class IcePathSolver extends PuzzleSolver {
    private static final int FROM_X = 7, FROM_Z = 8, Y = 67, STILL_TICKS = 4;

    private List<Vec3> path = List.of();
    private BlockPos last;
    private int still;

    @Override void tick(Minecraft mc, PuzzleRoom room) {
        List<Silverfish> fish = room.level().getEntitiesOfClass(Silverfish.class, room.bounds());
        if (fish.isEmpty()) { path = List.of(); last = null; return; }
        BlockPos at = fish.getFirst().blockPosition();
        if (!at.equals(last)) { last = at; still = 0; return; } // still sliding
        if (++still < STILL_TICKS || still % 10 != STILL_TICKS) return;
        int fx = room.roomX(at) - FROM_X, fz = room.roomZ(at) - FROM_Z;
        if (fx < 0 || fz < 0 || fx >= IcePath.SIZE || fz >= IcePath.SIZE) { path = List.of(); log("silverfish is off the ice at " + fx + "," + fz); return; }
        boolean[][] blocked = new boolean[IcePath.SIZE][IcePath.SIZE];
        for (int x = 0; x < IcePath.SIZE; x++) for (int z = 0; z < IcePath.SIZE; z++)
            blocked[x][z] = !room.block(FROM_X + x, Y, FROM_Z + z).isAir();
        List<int[]> stops = IcePath.solve(blocked, fx, fz);
        List<Vec3> now = new ArrayList<>();
        for (int[] s : stops) now.add(room.middle(FROM_X + s[0], Y + 0.3, FROM_Z + s[1]));
        path = now;
        log("silverfish at " + fx + "," + fz + ", " + Math.max(0, stops.size() - 1) + " hits to the gate");
    }

    @Override void draw(WorldRender.Frame f, PuzzleRoom room, float width) {
        if (path.size() < 2) return;
        f.line(path.subList(1, path.size()), YELLOW, width);
        f.line(path.get(0), path.get(1), GREEN, width * 1.5f);
        PuzzleRoom.mark(f, BlockPos.containing(path.get(1)), GREEN, width);
    }

    @Override void reset() { path = List.of(); last = null; still = 0; }
}

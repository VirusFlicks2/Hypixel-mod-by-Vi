package vi.modid.client.puzzles;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import vi.modid.render.WorldRender;

import java.util.ArrayList;
import java.util.List;

/** Creeper Beams: the two lanterns to shoot one after the other share a colour and a line. Done pairs go dark and lose theirs. */
final class BeamsSolver extends PuzzleSolver {
    private static final int[] COLORS = {0xFFFF5555, 0xFF55FF55, 0xFFFF55FF, 0xFF00AAAA, 0xFFFFFF55, 0xFFFFAA00, 0xFFFFFFFF,
            0xFFAA00AA, 0xFF5555FF, 0xFF55FFFF, 0xFF00AA00};

    private record Pair(BlockPos a, BlockPos b, int color) {}

    private final int[][] known = PuzzleData.load("creeper-beams-solutions.json", int[][].class, new int[0][]);
    private List<Pair> lit = List.of();

    @Override void tick(Minecraft mc, PuzzleRoom room) {
        List<Pair> now = new ArrayList<>();
        for (int i = 0; i < known.length; i++) {
            int[] p = known[i];
            BlockPos a = room.at(p[0], p[1], p[2]), b = room.at(p[3], p[4], p[5]);
            if (room.level().getBlockState(a).is(Blocks.SEA_LANTERN) && room.level().getBlockState(b).is(Blocks.SEA_LANTERN))
                now.add(new Pair(a, b, COLORS[i % COLORS.length]));
        }
        lit = now;
        log(now.size() + " pairs still lit");
    }

    @Override void draw(WorldRender.Frame f, PuzzleRoom room, float width) {
        for (Pair p : lit) {
            PuzzleRoom.mark(f, p.a, p.color, width);
            PuzzleRoom.mark(f, p.b, p.color, width);
            f.line(Vec3.atCenterOf(p.a), Vec3.atCenterOf(p.b), p.color, width);
        }
    }

    @Override void reset() { lit = List.of(); }
}

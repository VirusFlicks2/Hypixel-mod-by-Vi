package vi.modid.client.puzzles;

import com.google.gson.reflect.TypeToken;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import vi.modid.dungeons.puzzles.WaterPlan;
import vi.modid.dungeons.puzzles.WaterPlan.Lever;
import vi.modid.dungeons.puzzles.WaterPlan.Pull;
import vi.modid.render.WorldRender;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Water Board: says at each lever when to pull it, counting from the moment the water is let in. Pulls are seen on the
 * levers themselves, so a teammate's count too. The pulls for every board and every three closed doors come from Odin.
 */
final class WaterSolver extends PuzzleSolver {
    private static final int DOORS = 5, DOOR_X = 15, DOOR_Y = 56, FIRST_DOOR_Z = 19;
    /** A lever that goes back this fast (in ticks) wasn't pulled: the server undid it. */
    private static final int UNDONE = 5;
    private static final int LEVERS = Lever.values().length;

    private final Map<String, Map<String, Map<String, Map<String, List<Double>>>>> solutions = PuzzleData.load("water-solutions.json",
            new TypeToken<Map<String, Map<String, Map<String, Map<String, List<Double>>>>>>() {}.getType(), Map.of());

    private WaterPlan plan;
    private final int[] pulled = new int[LEVERS];
    private final Boolean[] on = new Boolean[LEVERS];
    private final long[] flippedAt = new long[LEVERS];
    private long waterAt = -1;

    @Override void tick(Minecraft mc, PuzzleRoom room) {
        if (plan == null) { read(room); return; }
        long now = ServerTicks.now();
        for (Lever l : Lever.values()) {
            int i = l.ordinal();
            BlockState s = room.block(l.x, l.y, l.z);
            if (!(s.getBlock() instanceof LeverBlock)) continue;
            boolean is = s.getValue(LeverBlock.POWERED);
            if (on[i] != null && on[i] != is) {
                if (pulled[i] > 0 && now - flippedAt[i] < UNDONE) pulled[i]--; else pulled[i]++;
                flippedAt[i] = now;
                if (l == Lever.WATER) waterAt = pulled[i] == 0 ? -1 : waterAt < 0 ? now : waterAt;
                log(l + " pulled " + pulled[i] + " at " + (waterAt < 0 ? "before the water" : (now - waterAt) / 20.0 + "s"));
            }
            on[i] = is;
        }
    }

    /** Works out which board this is from the top of the wall, and which three doors are closed. */
    private void read(PuzzleRoom room) {
        StringBuilder closed = new StringBuilder();
        for (int i = 0; i < DOORS; i++) if (!room.block(DOOR_X, DOOR_Y, FIRST_DOOR_Z - i).isAir()) closed.append(i);
        int board = board(room);
        if (closed.length() != 3 || board < 0) { log("board " + board + ", closed doors '" + closed + "': can't tell yet, or already started"); return; }
        var times = solutions.getOrDefault("false", Map.of()).getOrDefault(String.valueOf(board), Map.of()).get(closed.toString());
        log("board " + board + ", closed doors " + closed + " -> " + times);
        if (times != null) plan = new WaterPlan(times);
    }

    private static int board(PuzzleRoom room) {
        Block right = room.block(14, 78, 27).getBlock();
        if (room.block(14, 77, 27).is(Blocks.TERRACOTTA)) return 0;
        if (room.block(16, 78, 27).is(Blocks.EMERALD_BLOCK)) return 1;
        return right == Blocks.DIAMOND_BLOCK ? 2 : right == Blocks.QUARTZ_BLOCK ? 3 : -1;
    }

    @Override void draw(WorldRender.Frame f, PuzzleRoom room, float width) {
        if (plan == null) return;
        List<Pull> left = plan.left(pulled);
        int[] lines = new int[LEVERS];
        for (int i = 0; i < left.size(); i++) {
            Pull p = left.get(i);
            Lever l = p.lever();
            double wait = waterAt < 0 ? p.seconds() : p.seconds() - (ServerTicks.now() - waterAt) / 20.0;
            boolean next = i == 0, now = next && wait <= 0;
            if (next) PuzzleRoom.mark(f, room.at(l.x, l.y, l.z), now ? GREEN : YELLOW, width);
            Vec3 at = room.middle(l.x, l.y + 1.1, l.z);
            at = at.add(0, 0.27 * PuzzleRoom.textScale(f, at) * ++lines[l.ordinal()], 0);
            PuzzleRoom.text(f, now ? "PULL NOW" : wait <= 0 ? "then this" : String.format(Locale.ROOT, "%.1fs", wait), at, now ? GREEN : next ? YELLOW : WHITE);
        }
    }

    @Override void reset() {
        plan = null;
        waterAt = -1;
        Arrays.fill(pulled, 0);
        Arrays.fill(on, null);
        Arrays.fill(flippedAt, 0);
    }
}

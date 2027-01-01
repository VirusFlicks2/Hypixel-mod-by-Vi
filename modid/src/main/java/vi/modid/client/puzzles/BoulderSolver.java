package vi.modid.client.puzzles;

import com.google.gson.reflect.TypeToken;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import vi.modid.render.WorldRender;

import java.util.List;
import java.util.Map;

/** Boulder: numbers the buttons to press. The eight ways the boxes can lie, and what to press for each, come from Odin. */
final class BoulderSolver extends PuzzleSolver {
    private static final int BUTTON_Y = 65;

    private final Map<String, int[][]> known = PuzzleData.load("boulder-solutions.json", new TypeToken<Map<String, int[][]>>() {}.getType(), Map.of());
    private int[][] steps;  // {x, z} of the box the button is on, {x, z} of the button
    private boolean[] done;

    @Override void tick(Minecraft mc, PuzzleRoom room) {
        if (steps != null || !room.loaded(0, 0) || !room.loaded(30, 0) || !room.loaded(0, 30) || !room.loaded(30, 30)) return;
        StringBuilder boxes = new StringBuilder();
        for (int z = 24; z >= 9; z -= 3) for (int x = 24; x >= 6; x -= 3) boxes.append(room.block(x, 66, z).isAir() ? '0' : '1');
        steps = known.get(boxes.toString());
        log(boxes + (steps == null ? " is not a layout I know, or a box was already moved" : " has " + steps.length + " steps"));
        if (steps != null) done = new boolean[steps.length];
    }

    @Override void clicked(PuzzleRoom room, BlockPos pos) {
        if (steps == null) return;
        for (int i = 0; i < steps.length; i++) {
            int[] s = steps[i];
            if (pos.equals(room.at(s[2], BUTTON_Y, s[3])) || pos.equals(room.at(s[0], BUTTON_Y, s[1]))) { done[i] = true; log("step " + (i + 1) + " done"); }
        }
    }

    @Override void draw(WorldRender.Frame f, PuzzleRoom room, float width) {
        if (steps == null) return;
        boolean first = true;
        for (int i = 0; i < steps.length; i++) {
            if (done[i]) continue;
            int color = first ? GREEN : WHITE;
            BlockPos p = room.at(steps[i][2], BUTTON_Y, steps[i][3]);
            if (first) PuzzleRoom.mark(f, p, color, width); else f.blockBox(p.getX(), p.getY(), p.getZ(), color, Math.max(1, width / 2));
            PuzzleRoom.text(f, String.valueOf(i + 1), Vec3.atCenterOf(p).add(0, 0.9, 0), color);
            first = false;
        }
    }

    @Override void reset() { steps = null; }
}

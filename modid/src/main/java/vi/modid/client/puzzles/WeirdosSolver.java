package vi.modid.client.puzzles;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ArmorStand;
import vi.modid.dungeons.puzzles.Weirdos;
import vi.modid.render.WorldRender;
import vi.modid.skyblock.Text;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Three Weirdos: the chest with the reward turns green, the ones ruled out turn red. */
final class WeirdosSolver extends PuzzleSolver {
    private static final Pattern SAYS = Pattern.compile("^\\[NPC] ([^:]+): (.+)$");
    /** The three chests. Each NPC stands one block beside theirs. */
    private static final int[][] CHESTS = {{18, 24}, {16, 25}, {14, 24}};
    private static final int Y = 69;

    private final Map<Integer, Boolean> known = new HashMap<>(); // chest number -> has the reward

    @Override void chat(Minecraft mc, PuzzleRoom room, String line) {
        Matcher m = SAYS.matcher(line);
        if (!m.matches()) return;
        Boolean right = Weirdos.verdict(m.group(2));
        int chest = chestOf(room, m.group(1).trim());
        log(m.group(1) + " (chest " + chest + ") says '" + m.group(2) + "' -> " + right);
        if (right == null || chest < 0) return;
        known.put(chest, right);
        if (right) for (int i = 0; i < CHESTS.length; i++) known.put(i, i == chest);
        else if (known.size() == 2 && !known.containsValue(true))
            for (int i = 0; i < CHESTS.length; i++) known.putIfAbsent(i, true); // the only one left
    }

    private static int chestOf(PuzzleRoom room, String npc) {
        for (ArmorStand s : room.level().getEntitiesOfClass(ArmorStand.class, room.bounds())) {
            if (!Text.strip(s.getName().getString()).equals(npc)) continue;
            BlockPos p = s.blockPosition();
            for (int i = 0; i < CHESTS.length; i++)
                if (Math.abs(room.roomX(p) + 1 - CHESTS[i][0]) + Math.abs(room.roomZ(p) - CHESTS[i][1]) == 0) return i;
        }
        return -1;
    }

    @Override void draw(WorldRender.Frame f, PuzzleRoom room, float width) {
        known.forEach((i, right) -> PuzzleRoom.mark(f, room.at(CHESTS[i][0], Y, CHESTS[i][1]), right ? GREEN : RED, width));
    }

    @Override void reset() { known.clear(); }
}

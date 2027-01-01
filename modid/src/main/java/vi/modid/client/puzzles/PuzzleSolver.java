package vi.modid.client.puzzles;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import vi.modid.client.SkyHubClient;
import vi.modid.dungeons.DungeonRun;
import vi.modid.render.WorldRender;

/** One puzzle's solver. Only called while you are in its room. It reads blocks, entities and chat, and draws. */
abstract class PuzzleSolver {
    static final int GREEN = 0xFF55FF55, YELLOW = 0xFFFFFF55, ORANGE = 0xFFFFAA00, RED = 0xFFFF5555, WHITE = 0xFFFFFFFF;

    private String lastLog = "";

    /** Every tick. */
    void tick(Minecraft mc, PuzzleRoom room) {}

    /** A chat line without colours. */
    void chat(Minecraft mc, PuzzleRoom room, String line) {}

    /** The server just moved you. */
    void teleported(Minecraft mc, PuzzleRoom room) {}

    /** You right-clicked a block. */
    void clicked(PuzzleRoom room, BlockPos pos) {}

    /** frame hides everything behind blocks. */
    abstract void draw(WorldRender.Frame frame, PuzzleRoom room, float width);

    /** Forget everything: new dungeon, or the player asked. */
    abstract void reset();

    final void log(String s) {
        if (!DungeonRun.debug() || s.equals(lastLog)) return;
        lastLog = s;
        SkyHubClient.LOGGER.info("[dungeon] puzzle {}: {}", getClass().getSimpleName(), s);
    }
}

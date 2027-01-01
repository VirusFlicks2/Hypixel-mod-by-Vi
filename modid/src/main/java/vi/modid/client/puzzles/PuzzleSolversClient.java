package vi.modid.client.puzzles;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import vi.modid.client.SkyHubClient;
import vi.modid.core.Setting;
import vi.modid.dungeons.DungeonRooms;
import vi.modid.dungeons.PuzzleSolversFeature;
import vi.modid.render.WorldRender;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.Text;

import java.util.HashMap;
import java.util.Map;

/** Runs the solver of the puzzle room you are in. Only looks and draws; it never clicks, shoots or moves. */
public final class PuzzleSolversClient {
    private PuzzleSolversClient() {}

    private record Entry(Setting.Bool on, PuzzleSolver solver) {}

    /** By room name, as in rooms.json. */
    private static final Map<String, Entry> SOLVERS = new HashMap<>();
    private static PuzzleSolversFeature feature;
    private static Object lastLevel;

    public static void register(PuzzleSolversFeature f) {
        feature = f;
        SOLVERS.put("Three Weirdos", new Entry(f.weirdos, new WeirdosSolver()));
        SOLVERS.put("Tic Tac Toe", new Entry(f.ticTacToe, new TicTacToeSolver()));
        SOLVERS.put("Creeper Beams", new Entry(f.beams, new BeamsSolver()));
        SOLVERS.put("Water Board", new Entry(f.water, new WaterSolver()));
        Entry blaze = new Entry(f.blaze, new BlazeSolver());
        SOLVERS.put("Higher Blaze", blaze);
        SOLVERS.put("Lower Blaze", blaze);
        SOLVERS.put("Boulder", new Entry(f.boulder, new BoulderSolver()));
        SOLVERS.put("Ice Path", new Entry(f.icePath, new IcePathSolver()));
        SOLVERS.put("Ice Fill", new Entry(f.iceFill, new IceFillSolver()));
        SOLVERS.put("Teleport Maze", new Entry(f.maze, new MazeSolver(f.mazeLine)));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            ServerTicks.clientTick();
            if (mc.level != lastLevel) { lastLevel = mc.level; reset(); }
            if (f.isEnabled()) tick(mc, DungeonRooms.current());
        });
        WorldRender.register(frame -> { if (f.isEnabled()) draw(frame.occluded(), DungeonRooms.current()); });
        ChatFeed.register((message, overlay) -> {
            if (!overlay && f.isEnabled()) chat(Text.strip(message.getString()), DungeonRooms.current());
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() && f.isEnabled()) clicked(hit.getBlockPos(), DungeonRooms.current());
            return InteractionResult.PASS;
        });
    }

    public static void reset() { SOLVERS.values().forEach(e -> e.solver.reset()); }

    public static void tick(Minecraft mc, DungeonRooms.Current where) {
        PuzzleSolver s = solver(where);
        if (s == null || mc.player == null) return;
        try { s.tick(mc, room(where)); }
        catch (RuntimeException e) { SkyHubClient.LOGGER.warn("[dungeon] puzzle {} failed", where.name(), e); s.reset(); }
    }

    public static void chat(String line, DungeonRooms.Current where) {
        PuzzleSolver s = solver(where);
        if (s != null) s.chat(Minecraft.getInstance(), room(where), line);
    }

    public static void clicked(BlockPos pos, DungeonRooms.Current where) {
        PuzzleSolver s = solver(where);
        if (s != null) s.clicked(room(where), pos);
    }

    /** From TeleportMixin. */
    public static void teleported() {
        if (feature != null && feature.isEnabled()) teleported(DungeonRooms.current());
    }

    public static void teleported(DungeonRooms.Current where) {
        PuzzleSolver s = solver(where);
        Minecraft mc = Minecraft.getInstance();
        if (s != null && mc.player != null) s.teleported(mc, room(where));
    }

    public static void draw(WorldRender.Frame frame, DungeonRooms.Current where) {
        PuzzleSolver s = solver(where);
        if (s != null) s.draw(frame, room(where), feature.width.get().floatValue());
    }

    private static PuzzleSolver solver(DungeonRooms.Current where) {
        Entry e = where == null || Minecraft.getInstance().level == null ? null : SOLVERS.get(where.name());
        return e == null || !e.on.get() ? null : e.solver;
    }

    private static PuzzleRoom room(DungeonRooms.Current where) {
        return new PuzzleRoom(where.name(), where.placement(), Minecraft.getInstance().level);
    }
}

package vi.modid.test;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import vi.modid.core.Features;
import vi.modid.dungeons.*;
import java.util.*;
public class MazeShot implements FabricClientGameTest {
    static volatile DungeonRooms.Current where;
    TestSingleplayerContext w; RoomShape.Placement p = RoomShape.at(RoomShape.Turn.EAST, 2, 2);
    void cmd(String s) { w.getServer().runCommand(s); }
    String at(int x, double y, int z) { return (p.worldX(x, z) + 0.5) + " " + y + " " + (p.worldZ(x, z) + 0.5); }
    void fill(int x, int y, int z, int x2, int y2, int z2, String b) { cmd("fill " + p.worldX(x, z) + " " + y + " " + p.worldZ(x, z) + " " + p.worldX(x2, z2) + " " + y2 + " " + p.worldZ(x2, z2) + " " + b); }
    /** Like Hypixel: you land on a pad and are turned towards the one to the chest. */
    void land(int x, int z, int tx, int tz) {
        double dx = p.worldX(tx, tz) - p.worldX(x, z), dz = p.worldZ(tx, tz) - p.worldZ(x, z);
        cmd("tp @a " + at(x, 70.5, z) + " " + Math.toDegrees(Math.atan2(-dx, dz)) + " 20");
    }
    @Override public void runTest(ClientGameTestContext c) {
        try {
            var cur = DungeonRooms.class.getDeclaredField("current"); cur.setAccessible(true);
            ClientTickEvents.END_CLIENT_TICK.register(mc -> { try { if (where != null) cur.set(null, where); } catch (Exception e) { throw new RuntimeException(e); } });
        } catch (Exception e) { throw new RuntimeException(e); }
        try (var w = c.worldBuilder().create()) {
            this.w = w; c.runOnClient(mc -> { Features.DUNGEON_DEBUG.debug.set(true); Features.PUZZLE_SOLVERS.setEnabled(true); });
            cmd("gamerule send_command_feedback false"); cmd("time set noon"); cmd("gamemode spectator @a"); cmd("tp @a " + at(15, 90, 15)); c.waitTicks(60);
            fill(2, 68, 4, 28, 68, 30, "stone_bricks");
            for (int[] r : new int[][]{{4, 6}, {4, 14}, {4, 22}, {12, 22}, {20, 22}, {20, 14}, {20, 6}}) for (int x = 0; x <= 6; x += 6) for (int z = 0; z <= 6; z += 6) fill(r[0] + x, 69, r[1] + z, r[0] + x, 69, r[1] + z, "end_portal_frame");
            fill(15, 69, 12, 15, 69, 12, "end_portal_frame"); fill(15, 69, 14, 15, 69, 14, "end_portal_frame");
            where = new DungeonRooms.Current("Teleport Maze", p); cmd("tp @a " + at(15, 70, 12)); c.waitTicks(20);
            land(4, 6, 26, 20); c.waitTicks(20); c.takeScreenshot("puzzle-maze-first");
            cmd("tp @a " + at(10, 70, 12)); c.waitTicks(10); land(12, 22, 26, 20); c.waitTicks(20); c.takeScreenshot("puzzle-maze-second");
            cmd("tp @a " + at(18, 70, 22)); c.waitTicks(10); land(20, 14, 26, 20); c.waitTicks(20); c.takeScreenshot("puzzle-maze-found");
            where = null;
        }
    }
}

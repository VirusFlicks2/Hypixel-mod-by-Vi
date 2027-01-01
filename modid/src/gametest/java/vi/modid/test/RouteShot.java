package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import vi.modid.core.*;
import vi.modid.dungeons.*;
import java.nio.file.*;
public class RouteShot implements FabricClientGameTest {
    static void check(boolean b, String m) { System.out.println("ODINCHECK " + (b ? "ok " : "FAIL ") + m); }
    static long secrets(DungeonWaypointsFeature f) { return f.in("Altar").stream().filter(OdinWaypoint::secret).count(); }
    @Override public void runTest(ClientGameTestContext c) {
        c.runOnClient(mc -> {
            var f = Features.DUNGEON_WAYPOINTS; Path p = FabricLoader.getInstance().getConfigDir().resolve("skyhub_dungeon_waypoints.json");
            int n = f.in("Altar").size();
            check(!Files.exists(p) && n > 0 && secrets(f) > 0, "built in, Altar " + n + " secrets " + secrets(f));
            check(f.settings().get(1).id().equals("use_built_in"), "button second");
            mc.keyboardHandler.setClipboard("{\"Altar\":[{\"x\":1,\"y\":2,\"z\":3,\"color\":\"#11223344\"}]}"); f.importFromClipboard();
            check(f.in("Altar").size() == 1 && f.in("Atlas").isEmpty() && Files.exists(p), "own import replaces it");
            check(new DungeonWaypointsFeature().in("Altar").size() == 1, "own import after a restart");
            ((Setting.Action) f.settings().get(1)).run();
            check(f.in("Altar").size() == n && !Files.exists(p) && Files.exists(p.resolveSibling("skyhub_dungeon_waypoints.previous.json")), "back to built in");
            check(new DungeonWaypointsFeature().in("Altar").size() == n, "built in after a restart");
        });
    }
}

package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import vi.modid.alerts.Alerts;
import vi.modid.client.UbikCubeClient;
import vi.modid.core.Features;
import vi.modid.skyblock.SkyBlockLocation;
import java.util.*;
public class LobbyShot implements FabricClientGameTest {
    static final List<String> bad = new ArrayList<>();
    static void check(String what, boolean ok) { System.out.println("LOBBYCHECK " + (ok ? "ok " : "FAILED ") + what); if (!ok) bad.add(what); }
    static boolean showing() {
        try { var m = Alerts.class.getDeclaredMethod("showing"); m.setAccessible(true); return (boolean) m.invoke(null); } catch (Exception e) { throw new RuntimeException(e); }
    }
    static long ubik(String field, Long set) {
        try { var f = UbikCubeClient.class.getDeclaredField(field); f.setAccessible(true); if (set != null) f.set(null, set); return f.getLong(null); } catch (Exception e) { throw new RuntimeException(e); }
    }
    @Override public void runTest(ClientGameTestContext c) {
        try (var w = c.worldBuilder().create()) {
            var s = w.getServer();
            // the dev shortcut aside, a world without a sidebar is not SkyBlock: same as limbo
            s.runCommand("scoreboard objectives add sb dummy \"HYPIXEL\"");
            s.runCommand("scoreboard players set Rank sb 1");
            s.runCommand("scoreboard objectives setdisplay sidebar sb");
            c.waitTicks(20);
            c.runOnClient(mc -> { Features.UBIK_CUBE.setEnabled(true); ubik("remindedAt", 0L); ubik("readyAt", System.currentTimeMillis() - 1000);
                Alerts.show("Lobby alert", -1, true); check("alert in the lobby is dropped", !showing()); });
            c.waitTicks(60);
            c.runOnClient(mc -> { check("cube reminder waits in the lobby", ubik("remindedAt", null) == 0);
                Alerts.preview("Test alert!", -1, true); check("Try An Alert works in the lobby", showing()); });
            c.waitTicks(5); c.takeScreenshot("lobby-c-preview"); c.waitTicks(80);
            s.runCommand("scoreboard objectives modify sb displayname \"SKYBLOCK\"");
            c.waitTicks(20);
            c.runOnClient(mc -> { check("on SkyBlock", SkyBlockLocation.onSkyBlock()); check("not told while loading", ubik("remindedAt", null) == 0 && !SkyBlockLocation.loadedIn()); });
            c.waitTicks(80);
            c.runOnClient(mc -> { check("told once loaded in", ubik("remindedAt", null) != 0); check("dropped alert does not come back", !showing());
                Alerts.show("SkyBlock alert", -1, true); check("alert on SkyBlock shows", showing()); });
            c.waitTicks(5); c.takeScreenshot("lobby-d-told");
            s.runCommand("scoreboard objectives modify sb displayname \"HYPIXEL\"");
            c.waitTicks(10);
            c.runOnClient(mc -> { check("alert ends when you go to the lobby", !showing()); check("not loaded in there", !SkyBlockLocation.loadedIn()); });
            if (!bad.isEmpty()) throw new AssertionError(bad.toString());
        }
    }
}

package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import vi.modid.alerts.Alerts;
import vi.modid.core.Features;
import vi.modid.hud.*;
import java.util.*;
public class LobbyShot implements FabricClientGameTest {
    static final List<String> bad = new ArrayList<>();
    static boolean shows(String name) {
        try {
            var m = HudManager.class.getDeclaredMethod("showsHere", HudWidget.class); m.setAccessible(true);
            for (HudWidget w : HudManager.widgets()) if (w.name.equals(name)) return (boolean) m.invoke(null, w);
        } catch (Exception e) { throw new RuntimeException(e); }
        throw new RuntimeException("no panel " + name);
    }
    static void told(Boolean sb) {
        try { var m = Class.forName("vi.modid.lodestone.HypixelLocation").getDeclaredMethod("setMap", String.class, Boolean.class); m.setAccessible(true); m.invoke(null, "x", sb); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static void expect(ClientGameTestContext c, String what, boolean panels) {
        c.runOnClient(mc -> {
            for (String n : List.of("Mining Profit", "Diana Stats", "Ubik's Cube Timer", "On-Screen Alerts")) {
                boolean want = panels || n.equals("On-Screen Alerts"), ok = shows(n) == want;
                System.out.println("LOBBYCHECK " + (ok ? "ok " : "FAILED ") + what + ": " + n + (want ? " shows" : " hidden"));
                if (!ok) bad.add(what + " " + n);
            }
        });
    }
    @Override public void runTest(ClientGameTestContext c) {
        try (var w = c.worldBuilder().create()) {
            var s = w.getServer();
            s.runCommand("scoreboard objectives add sb dummy \"HYPIXEL\"");
            s.runCommand("scoreboard players set Rank sb 1");
            c.runOnClient(mc -> { mc.options.guiScale().set(2); Features.MINING_PROFIT.setEnabled(true); Features.DIANA.setEnabled(true); Features.UBIK_CUBE.setEnabled(true); });
            s.runCommand("scoreboard objectives setdisplay sidebar sb");
            s.runCommand("scoreboard objectives modify sb displayname \"SKYBLOCK CO-OP\"");
            c.waitTicks(20); expect(c, "skyblock title", true); c.takeScreenshot("lobby-a-skyblock");
            s.runCommand("scoreboard objectives setdisplay sidebar");
            c.waitTicks(20); expect(c, "just after a warp, nothing known", true);
            c.waitTicks(160); expect(c, "nothing known for long (limbo)", false);
            s.runCommand("scoreboard objectives setdisplay sidebar sb");
            c.waitTicks(20); expect(c, "back on skyblock", true);
            s.runCommand("scoreboard objectives modify sb displayname \"HYPIXEL\"");
            c.waitTicks(10); expect(c, "lobby title", false);
            c.runOnClient(mc -> Alerts.show("An alert", 0xFFFF5555, false));
            c.waitTicks(5); c.takeScreenshot("lobby-b-lobby");
            c.runOnClient(mc -> told(true)); c.waitTicks(5); expect(c, "Hypixel says SkyBlock", true);
            s.runCommand("scoreboard objectives setdisplay sidebar");
            c.runOnClient(mc -> told(false)); c.waitTicks(5); expect(c, "Hypixel says other game", false);
            if (!bad.isEmpty()) throw new AssertionError(bad.toString());
        }
    }
}

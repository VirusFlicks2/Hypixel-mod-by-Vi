package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import vi.modid.client.*;
import vi.modid.core.Features;
import vi.modid.dungeons.*;
import java.util.*;
public class DoorShot implements FabricClientGameTest {
    ClientGameTestContext c; TestSingleplayerContext w; StringBuilder bad = new StringBuilder();
    void cmd(String s) { w.getServer().runCommand(s); }
    void chat(String s) { cmd("tellraw @a {text:\"" + s + "\"}"); c.waitTicks(4); }
    void ck(boolean ok, String s) { System.out.println("DOORCHECK " + (ok ? "ok " : "FAIL ") + s); if (!ok) bad.append("\n").append(s); }
    Object get(String f) { return c.computeOnClient(mc -> { try { var x = DoorHighlightClient.class.getDeclaredField(f); x.setAccessible(true); return x.get(null); } catch (Exception e) { throw new RuntimeException(e); } }); }
    int doors() { c.waitTicks(8); return ((List<?>) get("doors")).size(); }
    String keys() { var k = (DoorKeys) get("keys"); return k.wither() + " " + k.blood(); }
    @Override public void runTest(ClientGameTestContext c) {
        this.c = c;
        try (var w = c.worldBuilder().create()) {
            this.w = w;
            // cells (2,2) centre -121 and (3,2) centre -89: door between at x -105, z -121; cell (2,3): door at x -121, z -105
            for (String s : new String[]{"time set noon", "gamerule spawn_mobs false", "gamemode creative @a", "tp @a -116.5 70 -116.5 -45 4"}) cmd(s);
            c.waitTicks(40);
            for (String s : new String[]{"fill -136 68 -136 -74 68 -74 polished_andesite", "fill -136 69 -136 -74 80 -74 air",
                    "fill -106 69 -136 -104 76 -74 stone_bricks", "fill -136 69 -106 -74 76 -104 stone_bricks",
                    "fill -106 69 -122 -104 72 -120 coal_block", "fill -122 69 -106 -120 72 -104 red_terracotta"}) cmd(s);
            c.waitTicks(20);
            c.runOnClient(mc -> {
                mc.getWindow().setWindowed(1280, 720);
                Features.DOOR_HIGHLIGHT.setEnabled(true); Features.MOD_SETTINGS.testMode.set(true);
                try { var x = Class.forName("vi.modid.lodestone.HypixelLocation").getDeclaredField("currentMap"); x.setAccessible(true); x.set(null, "Dungeon"); } catch (Exception e) { throw new RuntimeException(e); }
                DungeonRun.floor = "F5";
            });
            c.waitTicks(10); c.runOnClient(mc -> { mc.options.guiScale().set(2); mc.resizeGui(); });
            chat("[NPC] Mort: Here, I found this map when I first entered the dungeon.");
            ck(doors() == 2, "two doors: " + get("doors"));
            cmd("tp @a -126 70 -126 -45 4"); c.waitTicks(20); c.takeScreenshot("shot-1-locked");
            chat("[MVP+] Somebody has obtained Wither Key!"); chat("A Wither Key was picked up!");
            ck(keys().equals("1 false"), "one key: " + keys()); c.takeScreenshot("shot-2-wither-key");
            cmd("fill -112 69 -124 -112 73 -118 glass"); cmd("fill -114 69 -126 -114 72 -120 stone"); c.waitTicks(10); c.takeScreenshot("shot-3-half-behind-wall");
            cmd("fill -114 69 -126 -112 73 -118 air");
            chat("Somebody opened a WITHER door!"); cmd("fill -106 69 -122 -104 72 -120 air");
            ck(doors() == 1 && keys().equals("0 false"), "wither door gone: " + get("doors") + keys());
            chat("A Blood Key was picked up!"); ck(keys().equals("0 true"), "blood key"); c.takeScreenshot("shot-4-blood-key");
            chat("The BLOOD DOOR has been opened!"); ck(doors() == 0, "blood door gone"); c.takeScreenshot("shot-5-open");
            if (!bad.isEmpty()) throw new AssertionError(bad);
        }
    }
}

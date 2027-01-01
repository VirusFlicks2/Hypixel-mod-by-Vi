package vi.modid.test;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import vi.modid.client.*;
import vi.modid.core.Features;
import vi.modid.dungeons.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public class BloodShot implements FabricClientGameTest {
    ClientGameTestContext c; TestSingleplayerContext w; StringBuilder bad = new StringBuilder();
    void cmd(String s) { w.getServer().runCommand(s); }
    void chat(String s) { cmd("tellraw @a {text:\"" + s + "\"}"); c.waitTicks(4); }
    void ck(boolean ok, String s) { System.out.println("BLOODCHECK " + (ok ? "ok " : "FAIL ") + s); if (!ok) bad.append("\n").append(s); }
    static Object get(Class<?> k, String f) { try { var x = k.getDeclaredField(f); x.setAccessible(true); return x.get(null); } catch (Exception e) { throw new RuntimeException(e); } }
    static String head(String skin) {
        String v = Base64.getEncoder().encodeToString(("{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + skin + "\"}}}").getBytes(StandardCharsets.UTF_8));
        return "equipment:{head:{id:\"minecraft:player_head\",count:1,components:{\"minecraft:profile\":{properties:[{name:\"textures\",value:\"" + v + "\"}]}}}}";
    }
    static String skin(String f) { return ((Set<?>) get(BloodLogic.class, f)).iterator().next().toString(); }
    /** Flies heads the way the Watcher throws them and checks where and when they are said to land. */
    void fly(String tag, double[][] dirs, double dist, int ticks, String shot) {
        for (int i = 0; i < dirs.length; i++) cmd(String.format(Locale.ROOT, "summon armor_stand 0.5 74 0.5 {NoGravity:1b,Invisible:1b,Tags:[%s%d],%s}", tag, i, head(i == 2 ? "abc123" : skin("MOB_SKINS"))));
        c.waitTicks(10);
        for (int t = 1; t <= ticks; t++) {
            for (int i = 0; i < dirs.length; i++) { double k = dist * t / ticks; cmd(String.format(Locale.ROOT, "tp @e[tag=%s%d] %.4f %.4f %.4f", tag, i, 0.5 + dirs[i][0] * k, 74 + dirs[i][1] * k, 0.5 + dirs[i][2] * k)); }
            c.waitTicks(1);
            if (t == ticks / 2) c.takeScreenshot(shot);
        }
        c.waitTicks(3);
        var hs = c.computeOnClient(mc -> { var out = new ArrayList<double[]>(); long now = vi.modid.client.puzzles.ServerTicks.now();
            for (var h : ((Map<?, BloodLogic.Head>) get(BloodCampClient.class, "heads")).values()) if (h.flying()) { var e = h.end(); out.add(new double[]{e[0], e[1], e[2], h.left(now)}); } return out; });
        for (double[] d : dirs) {
            double[] want = {0.5 + d[0] * dist, 74 + d[1] * dist, 0.5 + d[2] * dist}; boolean hit = false;
            for (double[] h : hs) if (Math.abs(h[0] - want[0]) < .2 && Math.abs(h[1] - want[1]) < .2 && Math.abs(h[2] - want[2]) < .2 && Math.abs(h[3]) < 10) { hit = true; System.out.println("BLOODCHECK landed, left " + h[3]); }
            ck(hit, tag + " lands at " + Arrays.toString(want));
        }
        ck(hs.size() == dirs.length, tag + " heads " + hs.size());
        cmd("kill @e[type=armor_stand]"); c.waitTicks(15);
    }
    @Override public void runTest(ClientGameTestContext c) {
        this.c = c;
        try (var w = c.worldBuilder().create()) {
            this.w = w;
            for (String s : new String[]{"time set noon", "gamerule spawn_mobs false", "gamemode creative @a", "fill -20 69 -20 20 69 20 polished_andesite", "fill -20 70 20 20 82 20 red_terracotta", "tp @a 0.5 70 -13 0 -12"}) cmd(s);
            c.waitTicks(40);
            c.runOnClient(mc -> {
                mc.getWindow().setWindowed(1280, 720);
                Features.BLOOD_CAMP.setEnabled(true); Features.LIVID_FINDER.setEnabled(true); Features.MOD_SETTINGS.testMode.set(true);
                try { var x = Class.forName("vi.modid.lodestone.HypixelLocation").getDeclaredField("currentMap"); x.setAccessible(true); x.set(null, "Dungeon"); } catch (Exception e) { throw new RuntimeException(e); }
                DungeonRun.floor = "F5";
            });
            c.waitTicks(10); c.runOnClient(mc -> { mc.options.guiScale().set(2); mc.resizeGui(); });
            // ---- blood room
            cmd("summon zombie 0.5 74 0.5 {NoAI:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,PersistenceRequired:1b,Tags:[watcher],Rotation:[180f,0f]," + head(skin("WATCHER_SKINS")) + "}");
            cmd("summon armor_stand 9.5 70 0.5 {Tags:[far]," + head("somebody") + "}");
            chat("[NPC] Mort: Here, I found this map when I first entered the dungeon.");
            chat("[BOSS] The Watcher: Oh.. hello?");
            c.waitTicks(20);
            double[][] d1 = {{0.8, 0, 0.6}, {-0.8, 0, 0.6}, {0, 0.28, 0.96}};
            fly("a", d1, 16.1, 78, "shot-1-first-heads");
            ck(c.computeOnClient(mc -> get(BloodCampClient.class, "watcher") != null), "watcher found");
            ck(!(boolean) c.computeOnClient(mc -> (Boolean) get(BloodCampClient.class, "alerted")), "no alert yet");
            chat("[BOSS] The Watcher: Let's see how you can handle this.");
            fly("b", new double[][]{{0.8, 0, 0.6}, {-0.6, 0, 0.8}}, 11.9, 38, "shot-2-later-heads");
            int n = 0; while (n++ < 400 && !(boolean) c.computeOnClient(mc -> (Boolean) get(BloodCampClient.class, "alerted"))) c.waitTicks(1);
            System.out.println("BLOODCHECK alert after " + n + " more ticks"); ck(n < 400, "alert came");
            c.waitTicks(3); c.takeScreenshot("shot-3-watcher-moves");
            chat("[BOSS] The Watcher: You have proven yourself. You may pass."); cmd("kill @e[tag=watcher]"); cmd("kill @e[type=armor_stand]");
            // ---- Livid
            cmd("fill 0 108 40 10 110 46 red_wool"); cmd("fill -20 70 20 20 82 20 air"); cmd("fill -20 69 20 30 69 60 polished_andesite"); cmd("tp @a 5.5 70 24 0 2"); c.waitTicks(40);
            String[] names = {"Vendetta", "Crossed", "Arcade", "Smile", "Doctor", "Purple", "Scream", "Frog", "Hockey"};
            c.runOnClient(mc -> { for (int i = 0; i < 9; i++) { var p = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), names[i] + " Livid")); p.setId(90000 + i); p.snapTo(-2.5 + i * 2, 70, 34 + i % 2 * 2, 180, 0); mc.level.addEntity(p); } });
            chat("[BOSS] Livid: Welcome, you've arrived right on time. I am Livid, the Master of Shadows.");
            c.waitTicks(20);
            ck(c.computeOnClient(mc -> get(LividFinderClient.class, "real") == null), "red ceiling is not trusted yet");
            c.takeScreenshot("shot-4-livid-start");
            cmd("effect give @a blindness 2 0 true"); c.waitTicks(20); cmd("fill 0 108 40 10 110 46 lime_wool"); c.waitTicks(10);
            ck("Smile Livid".equals(c.computeOnClient(mc -> ((net.minecraft.world.entity.player.Player) get(LividFinderClient.class, "real")).getName().getString())), "Smile is real");
            c.takeScreenshot("shot-5-blinded"); c.waitTicks(40); c.takeScreenshot("shot-6-livid-found");
            cmd("fill 2 70 30 5 74 30 stone"); c.waitTicks(10); c.takeScreenshot("shot-7-behind-wall");
            cmd("fill 2 70 30 5 74 30 air"); cmd("fill 0 108 40 10 110 46 blue_wool"); c.waitTicks(20); c.takeScreenshot("shot-8-changed");
            ck("Scream Livid".equals(c.computeOnClient(mc -> ((net.minecraft.world.entity.player.Player) get(LividFinderClient.class, "real")).getName().getString())), "follows the wool");
            if (!bad.isEmpty()) throw new AssertionError(bad);
        }
    }
}

package vi.modid.test;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import vi.modid.client.StarredMobsClient;
import vi.modid.core.Features;
import vi.modid.dungeons.*;
import java.util.*;
public class StarShot implements FabricClientGameTest {
    static String tag(String n, double x, double y, double z) {
        return "summon armor_stand " + x + " " + y + " " + z + " {Invisible:1b,Marker:1b,NoGravity:1b,CustomNameVisible:1b,CustomName:\"" + n + "\"}";
    }
    static void check(boolean ok, String what) { System.out.println("STARCHECK " + (ok ? "ok " : "FAILED ") + what); if (!ok) bad.add(what); }
    static final List<String> bad = new ArrayList<>();
    /** The mob standing at this x, z. */
    static Entity at(Minecraft mc, double x, double z) {
        for (Entity e : mc.level.entitiesForRendering())
            if (e instanceof LivingEntity && !(e instanceof ArmorStand) && e != mc.player && Math.hypot(e.getX() - x, e.getZ() - z) < 0.3) return e;
        return null;
    }
    static Integer glow(Minecraft mc, double x, double z) { Entity e = at(mc, x, z); if (e == null) { bad.add("no mob at " + x + " " + z); return -1; } return StarredMobsClient.glowColour(e); }
    @Override public void runTest(ClientGameTestContext c) {
        try (var w = c.worldBuilder().create()) {
            List<String> cmds = new ArrayList<>(List.of("time set midnight", "gamerule spawn_mobs false", "gamemode creative @a", "kill @e[type=!player]",
                "fill -12 -61 -3 12 -61 16 polished_andesite", "fill -12 -60 14 12 -54 14 stone_bricks", "fill -12 -60 -3 -12 -54 14 stone_bricks", "fill 12 -60 -3 12 -54 14 stone_bricks",
                "fill 5 -60 8 7 -57 8 mossy_stone_bricks", "setblock -11 -60 13 glowstone", "setblock 11 -60 13 glowstone", "setblock -11 -60 3 glowstone", "setblock 11 -60 3 glowstone",
                "tp @a 0.5 -60 0.5 0 5"));
            String m = "{NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f]%s}";
            String[][] mobs = {
                {"zombie", "-4.5", "7.5", "", "✯ Zombie Soldier 1.2M❤"}, {"skeleton", "-2.5", "9.5", "", "Skeleton Grunt 310k❤"},
                {"enderman", "-7.5", "10.5", "", "✯ Fels 2.1M❤"}, {"skeleton", "3.5", "7.5", "", "✯ Skeleton Master 1.5M❤"},
                {"zombie", "6.5", "10.5", "", "✯ Hidden Behind Wall 1M❤"}, {"zombie", "9.5", "9.5", ",active_effects:[{id:invisibility,duration:99999,show_particles:0b}]", "✯ Invisible 1M❤"},
                {"zombie", "-6.5", "6.5", "", "✯ Crypt Dreadlord 1M❤"}, {"zombie", "-7.5", "6.5", "", "Zombie Grunt 1M❤"}};
            for (String[] q : mobs) {
                cmds.add("summon " + q[0] + " " + q[1] + " -60 " + q[2] + " " + String.format(m, q[3]));
                cmds.add(tag(q[4], Double.parseDouble(q[1]), q[0].equals("enderman") ? -56.9 : -57.9, Double.parseDouble(q[2])));
            }
            for (String s : cmds) w.getServer().runCommand(s);
            c.waitTicks(60);
            c.runOnClient(mc -> {
                mc.options.guiScale().set(2); mc.gui.hud.getChat().clearMessages(true);
                DungeonRun.setDebug(true);
                try { var x = Class.forName("vi.modid.lodestone.HypixelLocation").getDeclaredField("currentMap"); x.setAccessible(true); x.set(null, "Dungeon"); } catch (Exception e) { throw new RuntimeException(e); }
                UUID v2 = new UUID(0x0000000000002000L | 77, 0x8000000000000001L);
                var boss = new RemotePlayer(mc.level, new GameProfile(v2, "Lost Adventurer"));
                boss.setId(900001); boss.snapTo(0.5, -60, 9.5, 180, 0); boss.setYHeadRot(180); mc.level.addEntity(boss);
                var mate = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "Teammate"));
                mate.setId(900002); mate.snapTo(1.9, -60, 11.5, 180, 0); mate.setYHeadRot(180); mc.level.addEntity(mate);
                Features.STARRED_MOBS.setEnabled(false);
            });
            c.waitTicks(15); c.takeScreenshot("star-a-off");
            c.runOnClient(mc -> { check(glow(mc, -4.5, 7.5) == null, "off means no glow"); Features.STARRED_MOBS.setEnabled(true); });
            c.waitTicks(15); c.takeScreenshot("star-b-on");
            c.runOnClient(mc -> {
                Integer y = 0xFFFF55;
                check(y.equals(glow(mc, -4.5, 7.5)), "starred zombie"); check(y.equals(glow(mc, -7.5, 10.5)), "starred enderman");
                check(y.equals(glow(mc, 3.5, 7.5)), "starred skeleton"); check(glow(mc, -2.5, 9.5) == null, "no star, no glow");
                check(glow(mc, 6.5, 10.5) == null, "behind a wall"); check(glow(mc, 9.5, 9.5) == null, "invisible");
                check(Integer.valueOf(0xFF55FF).equals(glow(mc, 0.5, 9.5)), "miniboss"); check(glow(mc, 1.9, 11.5) == null, "teammate");
                check(y.equals(glow(mc, -6.5, 6.5)) && glow(mc, -7.5, 6.5) == null, "side by side");
                check(mc.shouldEntityAppearGlowing(at(mc, -4.5, 7.5)) && at(mc, -4.5, 7.5).getTeamColor() == y, "mixins");
            });
            // the starred one dies, its tag stays: the mob beside it must not start to glow
            w.getServer().runCommand("tp @e[type=zombie,x=-6.5,y=-60,z=6.5,distance=..0.3] 0 -300 0");
            c.waitTicks(30);
            c.runOnClient(mc -> { check(at(mc, -6.5, 6.5) == null, "it is gone"); check(glow(mc, -7.5, 6.5) == null, "leftover tag");
                DungeonRun.bossEntry = 1; });
            c.waitTicks(5);
            c.runOnClient(mc -> { check(glow(mc, -4.5, 7.5) == null, "off in the boss room"); DungeonRun.bossEntry = 0; if (!bad.isEmpty()) throw new AssertionError(bad.toString()); });
        }
    }
}

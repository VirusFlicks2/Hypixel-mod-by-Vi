package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import vi.modid.core.*;
import vi.modid.dungeons.*;
import java.util.*;
public class OdinShot implements FabricClientGameTest {
    static Object get(Class<?> k, String f) { try { var x = k.getDeclaredField(f); x.setAccessible(true); return x.get(null); } catch (Exception e) { throw new RuntimeException(e); } }
    static void map(String m) { try { var x = vi.modid.lodestone.HypixelLocation.class.getDeclaredMethod("setMap", String.class, Boolean.class); x.setAccessible(true); x.invoke(null, m, true); } catch (Exception e) { throw new RuntimeException(e); } }
    static String wp(int x, int y, int z, String color, boolean fill, String box, String title) { return "{\"blockPos\":{\"x\":"+x+",\"y\":"+y+",\"z\":"+z+"},\"color\":\""+color+"\",\"filled\":"+fill+",\"depth\":false,\"aabb\":"+box+",\"title\":\""+title+"\"}"; }
    static String sec(int x, int y, int z, String title) { return wp(x, y, z, "#76FF55FF", false, FULL, title).replace("\"title\"", "\"type\":\"SECRET\",\"title\""); }
    static String left(String... all) { var r = DungeonRooms.current(); StringBuilder b = new StringBuilder(); for (var x : Features.DUNGEON_WAYPOINTS.in(r.name())) if (x.secret() && !vi.modid.client.SecretsTaken.taken(r.name(), x)) b.append(x.title()).append(','); return b.toString(); }
    static void is(String want, String m) { check(left().equals(want), m + " left=" + left()); }
    static void click(net.minecraft.client.Minecraft mc, int x, int y, int z) { var p = new net.minecraft.core.BlockPos(x, y, z); mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(p), net.minecraft.core.Direction.UP, p, false)); }
    static void bat(net.minecraft.client.Minecraft mc, double x, double y, double z, float vol) { mc.getConnection().handleSoundEvent(new net.minecraft.network.protocol.game.ClientboundSoundPacket(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(net.minecraft.sounds.SoundEvents.BAT_DEATH), net.minecraft.sounds.SoundSource.HOSTILE, x, y, z, vol, 1f, 0L)); }
    static void chat(String m) { try { var x = DungeonRun.class.getDeclaredMethod("chat", String.class); x.setAccessible(true); x.invoke(null, m); } catch (Exception e) { throw new RuntimeException(e); } }
    static final String FULL = "{\"minX\":0,\"minY\":0,\"minZ\":0,\"maxX\":1,\"maxY\":1,\"maxZ\":1}", THIN = "{\"minX\":0,\"minY\":0,\"minZ\":0.4,\"maxX\":1,\"maxY\":1,\"maxZ\":0.6}";
    static void check(boolean b, String m) { System.out.println("ODINCHECK " + (b ? "ok " : "FAIL ") + m + " " + DungeonRooms.current()); }
    @SuppressWarnings("unchecked") static void name(int cell, String name, String shape) {
        int core = ((int[]) get(DungeonRooms.class, "logged"))[cell];
        System.out.println("ODINCHECK core " + cell + " " + core);
        ((Map<Integer, DungeonRooms.Info>) get(DungeonRooms.class, "byCore")).put(core, new DungeonRooms.Info(name, shape, new int[]{core}));
    }
    static void say(String m) { System.out.println("ODINCHECK route " + m + " -> " + vi.modid.client.SecretRouteClient.describe() + " | " + vi.modid.client.SecretRouteClient.describeWay()); }
    static void map(net.minecraft.client.Minecraft mc, boolean white, boolean green) {
        var id = new net.minecraft.world.level.saveddata.maps.MapId(7);
        var d = net.minecraft.world.level.saveddata.maps.MapItemSavedData.createForClient((byte) 1, false, mc.level.dimension());
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) { d.colors[5 + x + (5 + y) * 128] = 30; d.colors[45 + x + (45 + y) * 128] = 63; }
        if (white || green) for (int y = 5; y < 11; y++) for (int x = 5; x < 11; x++) d.colors[45 + x + (45 + y) * 128] = (byte) (green ? 30 : 34);
        mc.level.overrideMapData(id, d);
        var st = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FILLED_MAP); st.set(net.minecraft.core.component.DataComponents.MAP_ID, id);
        mc.player.getInventory().setItem(8, st); DungeonRun.floor = "F7";
    }
    @Override public void runTest(ClientGameTestContext c) {
        try (var w = c.worldBuilder().create()) {
            var s = w.getServer();
            c.runOnClient(mc -> { mc.options.guiScale().set(2); mc.options.fov().set(90); });
            s.runCommand("gamemode creative @a"); s.runCommand("time set noon"); s.runCommand("tp @a -121 71 -115 180 15");
            c.waitTicks(60);
            s.runCommand("fill -137 69 -137 -106 69 -106 stone_bricks"); s.runCommand("fill -137 70 -137 -106 89 -106 air");
            s.runCommand("fill -137 70 -121 -106 75 -121 polished_andesite");
            s.runCommand("setblock -121 90 -121 stone"); s.runCommand("setblock -106 90 -136 blue_terracotta");
            s.runCommand("setblock -130 69 -118 gold_block"); s.runCommand("setblock -121 75 -121 gold_block"); s.runCommand("setblock -110 69 -130 gold_block");
            s.runCommand("setblock -112 70 -132 chest"); s.runCommand("setblock -126 70 -110 chest"); s.runCommand("setblock -115 70 -112 lever[face=floor]"); s.runCommand("setblock -130 70 -130 chest");
            s.runCommand("gamerule spawn_mobs false"); s.runCommand("gamemode survival @a"); s.runCommand("effect give @a resistance infinite 5 true");
            s.runCommand("tp @a -124 70 -112 160 5"); c.waitTicks(40);
            c.runOnClient(mc -> { Features.DUNGEON_DEBUG.debug.set(true); Features.DUNGEON_WAYPOINTS.setEnabled(true); Features.DUNGEON_WAYPOINTS.canWarp.set(false); map("Dungeon"); });
            c.waitTicks(15);
            c.runOnClient(mc -> { name(14, "Test One", "1x1");
                mc.keyboardHandler.setClipboard("{\"Test One\":[" + wp(15,75,15,"#F600FFFF",true,FULL,"t2") + "," + wp(15,70,24,"#FE3C3CFF",false,FULL,"") + "," + wp(15,71,24,"#FE3C3CFF",false,FULL,"") + ","
                  + sec(4,70,6,"s1") + "," + sec(6,70,24,"s3") + "," + sec(24,71,6,"s4 bat (hyp)") + "," + wp(26,71,9,"#F600FFFF",false,FULL,"t8 bat (hyp)") + "]}");
                mc.player.connection.sendCommand("vidwp import"); });
            c.waitTicks(60); c.runOnClient(mc -> say("walking, wall with 2 blocks to break")); c.takeScreenshot("odin-line1");
            s.runCommand("fill -130 70 -121 -130 71 -121 air"); c.waitTicks(40); c.runOnClient(mc -> say("broken (want break=0)")); c.takeScreenshot("odin-line2");
            s.runCommand("tp @a -124 70 -125 120 15"); c.waitTicks(40); c.runOnClient(mc -> say("other side")); c.takeScreenshot("odin-line3");
            s.runCommand("fill -134 70 -126 -120 74 -126 polished_andesite"); s.runCommand("tp @a -124 70 -124 90 15"); c.waitTicks(40); c.runOnClient(mc -> say("second wall, go round")); c.takeScreenshot("odin-line4");
            s.runCommand("summon bat -112 71 -110 {NoAI:1b,attributes:[{id:\"minecraft:max_health\",base:100}],Health:100f}"); s.runCommand("summon bat -131 71 -107 {NoAI:1b}");
            s.runCommand("tp @a -122 70 -118 -140 5"); c.waitTicks(30);
            c.runOnClient(mc -> { for (var e : mc.level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.ambient.Bat b) System.out.println("ODINCHECK route bat hp=" + b.getMaxHealth() + " glow=" + mc.shouldEntityAppearGlowing(b)); });
            c.takeScreenshot("odin-line7");
            c.runOnClient(mc -> bat(mc, -112, 71, -110, .1f)); s.runCommand("kill @e[type=bat]"); c.waitTicks(30); c.takeScreenshot("odin-line8");
            c.runOnClient(mc -> Features.DUNGEON_WAYPOINTS.canWarp.set(true)); s.runCommand("tp @a -124 70 -112 180 -20"); c.waitTicks(40); c.runOnClient(mc -> say("with Etherwarp, t2 in view"));  c.takeScreenshot("odin-line5");
            s.runCommand("fill -126 70 -114 -122 72 -114 glass"); s.runCommand("setblock -121 76 -121 glass"); s.runCommand("fill -128 73 -116 -114 78 -116 stone"); c.waitTicks(40); c.runOnClient(mc -> say("t2 hidden, go where it can be seen"));  c.takeScreenshot("odin-line6");
        }
    }
}

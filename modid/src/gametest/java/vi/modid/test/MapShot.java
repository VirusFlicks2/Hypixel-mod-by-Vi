package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import vi.modid.core.Features;
import vi.modid.client.DungeonMapClient;
import vi.modid.dungeons.*;
import vi.modid.hud.HudWidget;
import java.util.*;
public class MapShot implements FabricClientGameTest {
    static boolean on;
    static void set(String f, Object v) throws Exception { var x = DungeonMapClient.class.getDeclaredField(f); x.setAccessible(true); x.set(null, v); }
    static Object call(String m, Class<?>[] t, Object... a) { try { var x = DungeonMapClient.class.getDeclaredMethod(m, t); x.setAccessible(true); return x.invoke(null, a); } catch (Exception e) { throw new RuntimeException(e); } }
    static void box(byte[] b, int x, int y, int w, int h, int c) { for (int j = y; j < y + h; j++) for (int i = x; i < x + w; i++) b[i + j * 128] = (byte) c; }
    /** 6x6 F7 map, letters = room types, '.' = nothing yet. */
    static byte[] map() {
        String[] m = {"NNP.NB", "N.NNNN", "TNNFNU", "MNNN.N", "NNPNNN", ".NENU."};
        byte[] b = new byte[128 * 128];
        Map<Character, Integer> k = Map.of('N', 63, 'P', 66, 'B', 18, 'T', 62, 'F', 82, 'U', 85, 'M', 74, 'E', 30);
        for (int r = 0; r < 6; r++) for (int c = 0; c < 6; c++) {
            char ch = m[r].charAt(c); if (ch == '.') continue;
            int x = 5 + c * 20, y = 5 + r * 20; box(b, x, y, 16, 16, k.get(ch));
            if (c < 5 && m[r].charAt(c + 1) != '.') box(b, x + 16, y + 6, 4, 4, (c + r) % 4 == 0 ? 119 : 63);
            if (r < 5 && m[r + 1].charAt(c) != '.') box(b, x + 6, y + 16, 4, 4, (c + r) % 4 == 1 ? 119 : 63);
            if (ch != 'E' && ch != 'U' && (c * 5 + r * 3) % 4 == 0) box(b, x + 6, y + 6, 4, 4, r % 2 == 0 ? 34 : 30);
        }
        box(b, 45, 45, 36, 16, 63); // one 2x1 room
        return b;
    }
    static Object get(Class<?> k, String f) { try { var x = k.getDeclaredField(f); x.setAccessible(true); return x.get(null); } catch (Exception e) { throw new RuntimeException(e); } }
    /** Puts a real map with these player markers (in rooms) in the client's map storage. */
    static void markers(net.minecraft.client.Minecraft mc, double[][] at) {
        var id = new net.minecraft.world.level.saveddata.maps.MapId(99);
        var d = net.minecraft.world.level.saveddata.maps.MapItemSavedData.createForClient((byte) 0, false, mc.level.dimension());
        System.arraycopy(map(), 0, d.colors, 0, 128 * 128);
        var l = new ArrayList<net.minecraft.world.level.saveddata.maps.MapDecoration>();
        int r = 0; for (double[] a : at) l.add(new net.minecraft.world.level.saveddata.maps.MapDecoration(net.minecraft.world.level.saveddata.maps.MapDecorationTypes.PLAYER,
                (byte) Math.round((5 + a[0] * 20) * 2 - 128), (byte) Math.round((5 + a[1] * 20) * 2 - 128), (byte) (4 * (r++ % 4)), Optional.empty()));
        new net.minecraft.network.protocol.game.ClientboundMapItemDataPacket(id, (byte) 0, false, l, null).applyToMap(d);
        mc.level.overrideMapData(id, d);
    }
    @Override public void runTest(ClientGameTestContext c) {
        try (var w = c.worldBuilder().create()) {
            for (String s : new String[]{"time set noon", "gamerule spawn_mobs false", "gamemode creative @a", "tp @a -100 -60 -100 45 5", "item replace entity @a hotbar.8 with filled_map[map_id=99]"}) w.getServer().runCommand(s);
            c.waitTicks(80);
            double[][] a = {{3.1, 3.1, 0}, {0.4, 0.4, 0}, {5.4, 1.4, 0}, {2.4, 4.4, 0}, {4.4, 5.3, 0}}, b = {{3.1, 3.1}, {1.4, 0.5}, {5.3, 2.4}, {1.4, 4.4}, {4.4, 4.4}};
            c.runOnClient(mc -> {
                mc.options.guiScale().set(3);
                Features.DUNGEON_MAP.setEnabled(true); Features.DUNGEON_MAP.x.set(0.0); DungeonRun.setDebug(true);
                try {
                    var x = Class.forName("vi.modid.lodestone.HypixelLocation").getDeclaredField("currentMap"); x.setAccessible(true); x.set(null, "Dungeon");
                    var k = DungeonRun.Member.class.getDeclaredConstructor(String.class); k.setAccessible(true);
                    String[][] who = {{mc.player.getName().getString(), "Mage"}, {"Archie", "Archer"}, {"Bert", "Berserk"}, {"Hilda", "Healer"}, {"Tony", "Tank"}};
                    for (String[] q : who) { var m = k.newInstance(q[0]); m.cls = q[1]; DungeonRun.party.put(q[0], m); }
                } catch (Exception e) { throw new RuntimeException(e); }
                DungeonRun.floor = "F7"; markers(mc, a);
            });
            c.waitTicks(30); c.takeScreenshot("map-a-unnamed");
            c.runOnClient(mc -> {
                var p = (MapPeople) get(DungeonMapClient.class, "people"); var near = new HashMap<String, double[]>();
                String[] n = {mc.player.getName().getString(), "Archie", "Bert", "Hilda", "Tony"}; for (int i = 0; i < 5; i++) near.put(n[i], a[i]);
                p.update(List.of(a), near, List.of(n)); markers(mc, b);
            });
            c.waitTicks(30); c.takeScreenshot("map-b-moved");
            c.runOnClient(mc -> {
                var p = (MapPeople) get(DungeonMapClient.class, "people"); String[] n = {"Archie", "Bert", "Hilda", "Tony"};
                for (int i = 0; i < 4; i++) { var q = p.of(n[i]); System.out.println("MAPCHECK " + n[i] + " " + Arrays.toString(q));
                    if (q == null || Math.hypot(q[0] - b[i + 1][0], q[1] - b[i + 1][1]) > 0.05) throw new AssertionError(n[i]); }
                if (mc.level.players().size() != 1) throw new AssertionError("players");
            });
        }
    }
}

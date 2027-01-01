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
    @Override public void runTest(ClientGameTestContext c) {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("modbyvi-test", "map"), (g, d) -> {
            if (!on) return;
            var w = (HudWidget.Content) call("content", new Class<?>[]{boolean.class}, false);
            g.pose().pushMatrix(); g.pose().translate(20, 12); w.draw(g); g.pose().popMatrix();
        });
        try (var w = c.worldBuilder().create()) {
            for (String s : new String[]{"time set noon", "gamerule spawn_mobs false", "gamemode creative @a", "tp @a -100 -60 -100 0 5", "fill -115 -61 -99 -85 -61 -70 stone_bricks", "fill -115 -60 -85 -85 -45 -85 cobblestone"}) w.getServer().runCommand(s);
            c.waitTicks(80);
            c.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                Features.DUNGEON_MAP.setEnabled(true);
                try {
                    var lay = DungeonMapScanner.scan(map(), "F7");
                    String me = mc.player.getName().getString();
                    var cls = new HashMap<>(Map.of(me, "Mage", "Archie", "Archer", "Bert", "Berserk", "Hilda", "Healer", "Tony", "Tank"));
                    var party = new ArrayList<RoomSplitter.Player>(); cls.forEach((n, k) -> party.add(new RoomSplitter.Player(n, k, false, 3, 3)));
                    set("layout", lay); set("classOf", cls); set("owners", RoomSplitter.split(lay, party, false, new RoomSplitter.Memory(), Set.of()));
                } catch (Exception e) { throw new RuntimeException(e); }
                call("paint", new Class<?>[0]); on = true;
            });
            for (int v : new int[]{0, 80}) { c.runOnClient(mc -> Features.DUNGEON_MAP.background.set((double) v)); c.waitTicks(5); c.takeScreenshot("map-" + v); }
        }
    }
}

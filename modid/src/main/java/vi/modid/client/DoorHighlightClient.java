package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.AABB;
import vi.modid.dungeons.DoorHighlightFeature;
import vi.modid.dungeons.DoorKeys;
import vi.modid.dungeons.DungeonRooms;
import vi.modid.dungeons.DungeonRun;
import vi.modid.dungeons.RoomShape;
import vi.modid.render.WorldRender;

import java.util.ArrayList;
import java.util.List;

import static vi.modid.hud.Panel.*;

/**
 * Door Highlight. A door stands in the middle of the gap between two map cells, 3 blocks wide and deep and 4 high.
 * A locked Wither door is made of coal blocks, a locked Blood door of red terracotta; both blocks go when it opens.
 */
public final class DoorHighlightClient {
    private static final int CELLS = 6, FLOOR = 69, HEIGHT = 4;

    private record Door(boolean blood, AABB box) {}

    private static DoorHighlightFeature feature;
    private static Object lastLevel;
    private static int ticks;
    private static DoorKeys keys = new DoorKeys();
    private static List<Door> doors = List.of();
    private static String lastLog = "";

    private DoorHighlightClient() {}

    public static void register(DoorHighlightFeature f) {
        feature = f;
        // counted while the feature is off too, so turning it on mid-run shows the right colour
        DungeonRun.onChat(s -> {
            if (keys.chat(s, System.currentTimeMillis()) && DungeonRun.debug())
                SkyHubClient.LOGGER.info("[dungeon] door keys wither={} blood={} after '{}'", keys.wither(), keys.blood(), s);
        });
        ClientTickEvents.END_CLIENT_TICK.register(DoorHighlightClient::tick);
        WorldRender.register(frame -> draw(frame.occluded()));
    }

    private static void tick(Minecraft mc) {
        if (mc.level != lastLevel) { lastLevel = mc.level; keys = new DoorKeys(); doors = List.of(); lastLog = ""; }
        if (!feature.isEnabled() || mc.level == null || mc.player == null || !DungeonRun.inDungeon() || DungeonRun.bossEntry > 0) {
            doors = List.of();
            return;
        }
        if (++ticks % 5 != 0) return;
        List<Door> found = new ArrayList<>();
        for (int cx = 0; cx < CELLS; cx++)
            for (int cz = 0; cz < CELLS; cz++) {
                if (cx + 1 < CELLS && !DungeonRooms.sameRoom(cx, cz, cx + 1, cz)) look(mc, RoomShape.center(cx) + 16, RoomShape.center(cz), true, found);
                if (cz + 1 < CELLS && !DungeonRooms.sameRoom(cx, cz, cx, cz + 1)) look(mc, RoomShape.center(cx), RoomShape.center(cz) + 16, false, found);
            }
        doors = found;
        if (DungeonRun.debug()) {
            String s = found.toString();
            if (!s.equals(lastLog)) SkyHubClient.LOGGER.info("[dungeon] locked doors {}", s);
            lastLog = s;
        }
    }

    /** Adds the door around this block, if a locked one is there. Chunks that aren't loaded read as air. */
    private static void look(Minecraft mc, int x, int z, boolean alongX, List<Door> found) {
        String id = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(new BlockPos(x, FLOOR, z)).getBlock()).getPath();
        boolean blood = id.equals("red_terracotta");
        if (!blood && !id.equals("coal_block") || blood && DungeonRun.bloodOpen > 0) return;
        // a little in front of the blocks on the two sides you walk through, so it isn't drawn inside them
        found.add(new Door(blood, new AABB(x - 1, FLOOR, z - 1, x + 2, FLOOR + HEIGHT, z + 2).inflate(alongX ? 0.05 : 0, 0, alongX ? 0 : 0.05)));
    }

    private static void draw(WorldRender.Frame f) {
        if (!feature.isEnabled()) return;
        for (Door d : doors) {
            if (!(d.blood() ? feature.blood : feature.wither).get()) continue;
            int colour = (d.blood() ? keys.blood() : keys.wither() > 0) ? GREEN : RED;
            if (feature.fill.get()) f.filledBox(d.box(), colour & 0xFFFFFF | 0x50000000);
            f.box(d.box(), colour, feature.width.get().floatValue());
        }
    }
}

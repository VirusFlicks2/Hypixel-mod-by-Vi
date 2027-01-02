package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vi.modid.core.Features;
import vi.modid.dungeons.DungeonRooms;
import vi.modid.dungeons.DungeonRun;
import vi.modid.dungeons.OdinWaypoint;
import vi.modid.dungeons.SecretBatsFeature;
import vi.modid.render.WorldRender;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Finds the secret bats that glow and draws the beacons for {@link SecretBatsFeature}. */
public final class SecretBatsClient {
    private SecretBatsClient() {}

    private static final int COLOUR = 0xFF9933;
    /** A bat this close to its waypoint is a secret bat whatever its health; a bat that died this close was that one. */
    private static final double NEAR = 10;
    private static final int TALLEST = 16;
    private static final double RANGE = 64;

    private static SecretBatsFeature feature;
    private static Object lastLevel;
    private static Set<Integer> glowing = Set.of();
    private static final Set<Integer> logged = new HashSet<>();
    /** Bat spots that are empty now. Spots that are secrets are remembered by SecretsTaken too. */
    private static final Set<BlockPos> dead = new HashSet<>();
    private static List<BlockPos> spots = List.of();

    public static void register(SecretBatsFeature f) {
        feature = f;
        ClientTickEvents.END_CLIENT_TICK.register(SecretBatsClient::tick);
        WorldRender.register(frame -> draw(frame.occluded()));
    }

    /** Used by the glow mixins: the outline colour (RGB) of this entity, or null if it shouldn't glow. */
    public static Integer glowColour(Entity e) { return glowing.contains(e.getId()) ? COLOUR : null; }

    private static void tick(Minecraft mc) {
        if (mc.level != lastLevel) { lastLevel = mc.level; dead.clear(); logged.clear(); }
        if (!feature.isEnabled() || mc.level == null || mc.player == null || !DungeonRun.inDungeon() || DungeonRun.bossEntry > 0) {
            glowing = Set.of();
            spots = List.of();
            return;
        }
        List<BlockPos> now = new ArrayList<>();
        DungeonRooms.Current room = DungeonRooms.current();
        if (room != null) for (OdinWaypoint w : Features.DUNGEON_WAYPOINTS.in(room.name())) {
            if (!SecretBatsFeature.isBat(w) || SecretsTaken.taken(room.name(), w)) continue;
            BlockPos b = new BlockPos(room.placement().blockX(w), w.y(), room.placement().blockZ(w));
            if (!dead.contains(b)) now.add(b);
        }
        spots = now;
        Set<Integer> glow = new HashSet<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof Bat bat) || !bat.isAlive() || bat.distanceToSqr(mc.player) > RANGE * RANGE) continue;
            boolean secret = SecretBatsFeature.isSecretHealth(bat.getMaxHealth()) || nearest(bat.position()) != null;
            if (DungeonRun.debug() && logged.add(bat.getId()))
                SkyHubClient.LOGGER.info("[dungeon] bat health={} invisible={} nearSpot={} secret={}", bat.getMaxHealth(), bat.isInvisible(),
                        nearest(bat.position()) != null, secret);
            if (secret && feature.glow.get() && !bat.isInvisible() && StarredMobsClient.inView(mc, bat)) glow.add(bat.getId());
        }
        glowing = glow;
    }

    /** A secret bat died here. */
    static void died(Vec3 at) {
        BlockPos b = nearest(at);
        if (b == null) return;
        dead.add(b);
        spots = spots.stream().filter(s -> !s.equals(b)).toList();
    }

    private static BlockPos nearest(Vec3 at) {
        BlockPos best = null;
        double near = NEAR;
        for (BlockPos b : spots) {
            double d = Vec3.atCenterOf(b).distanceTo(at);
            if (d <= near) { near = d; best = b; }
        }
        return best;
    }

    private static void draw(WorldRender.Frame frame) {
        Minecraft mc = Minecraft.getInstance();
        if (spots.isEmpty() || !feature.beacon.get() || mc.level == null) return;
        for (BlockPos b : spots) {
            // up to the ceiling, so it is seen from across the room
            int top = 1;
            while (top < TALLEST && mc.level.getBlockState(b.above(top)).getCollisionShape(mc.level, b.above(top)).isEmpty()) top++;
            double x = b.getX() + 0.5, z = b.getZ() + 0.5;
            frame.filledBox(new AABB(x - 0.12, b.getY(), z - 0.12, x + 0.12, b.getY() + top, z + 0.12), 0xC0000000 | COLOUR);
            frame.filledBox(new AABB(x - 0.3, b.getY(), z - 0.3, x + 0.3, b.getY() + top, z + 0.3), 0x40000000 | COLOUR);
            Vec3 at = new Vec3(x, b.getY() + 1.6, z);
            Vec3 out = frame.cameraPos().subtract(at);
            // in front of the beam, which would cover it
            frame.label("Bat", at.add(out.normalize().scale(0.5)), (float) (1.5 * Math.max(1, out.length() / 14)), 0xFF000000 | COLOUR);
        }
    }
}

package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Blaze;
import vi.modid.misc.HideParticlesFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Knows where the blazes and the Blaze slayer boss are, for {@link HideParticlesFeature}. The boss splits into Quazii
 * and Typhoeus, which are no blazes, so those are found by their nametag.
 */
public final class BlazeParticlesClient {
    private static final double LOOK_RANGE = 48, NEAR = 10;
    private static final int LOOK_EVERY = 5, LOG_EVERY = 100;
    private static final String[] BOSSES = {"inferno demonlord", "quazii", "typhoeus"};

    private static HideParticlesFeature feature;
    private static final List<Entity> blazes = new ArrayList<>();
    /** Debug: every kind of particle the server sent near them, as {count, lowest, highest} above their feet. */
    private static final Map<String, double[]> sent = new TreeMap<>();
    private static int ticks;

    private BlazeParticlesClient() {}

    public static void register(HideParticlesFeature f) {
        feature = f;
        ClientTickEvents.END_CLIENT_TICK.register(BlazeParticlesClient::tick);
    }

    private static void tick(Minecraft mc) {
        ticks++;
        if (ticks % LOG_EVERY == 0 && !sent.isEmpty()) log();
        if (ticks % LOOK_EVERY != 0) return;
        blazes.clear();
        if (mc.player == null || mc.level == null || !feature.isEnabled()
                || !feature.blazes.get() && !feature.blazeDebug.get()) return;
        for (Entity e : mc.level.entitiesForRendering())
            if (e.distanceToSqr(mc.player) < LOOK_RANGE * LOOK_RANGE && (e instanceof Blaze || isBossTag(e))) blazes.add(e);
    }

    private static boolean isBossTag(Entity e) {
        if (e.getCustomName() == null) return false;
        String name = e.getCustomName().getString().toLowerCase(Locale.ROOT);
        for (String b : BOSSES) if (name.contains(b)) return true;
        return false;
    }

    /** True if this spot is close to a blaze or the Blaze slayer boss. */
    public static boolean near(double x, double y, double z) { return nearest(x, y, z) != null; }

    private static Entity nearest(double x, double y, double z) {
        Entity best = null;
        double bestD = NEAR * NEAR;
        for (Entity e : blazes) {
            double d = e.distanceToSqr(x, y, z);
            if (d < bestD && !e.isRemoved()) { bestD = d; best = e; }
        }
        return best;
    }

    /** Debug: remembers a particle the server sent, to find out what else fills the screen in that fight. */
    public static void count(ParticleType<?> type, double x, double y, double z) {
        Entity e = nearest(x, y, z);
        if (e == null) return;
        double up = y - e.getY();
        double[] s = sent.computeIfAbsent(String.valueOf(BuiltInRegistries.PARTICLE_TYPE.getKey(type)),
                k -> new double[]{0, up, up});
        s[0]++;
        s[1] = Math.min(s[1], up);
        s[2] = Math.max(s[2], up);
    }

    private static void log() {
        StringBuilder b = new StringBuilder();
        sent.forEach((type, s) -> b.append(String.format(Locale.ROOT, " %s x%d (height %.1f to %.1f)", type, (int) s[0], s[1], s[2])));
        SkyHubClient.LOGGER.info("[blaze particles] sent by the server in 5 seconds:{}", b);
        sent.clear();
    }
}

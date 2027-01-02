package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import vi.modid.dungeons.DungeonRun;
import vi.modid.dungeons.StarredMobsFeature;
import vi.modid.skyblock.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Works out once a tick which mobs glow for {@link StarredMobsFeature}; the two glow mixins only look them up.
 * The star is in a floating nametag (an armour stand) that Hypixel makes right after its mob, so the mob has the entity
 * id just before it. Invisible mobs (a Shadow Assassin before it attacks, sleeping Fels) are left alone.
 */
public final class StarredMobsClient {
    private static final double RANGE = 64;

    private static StarredMobsFeature feature;
    private static Object lastLevel;
    private static Map<Integer, Integer> glowing = Map.of(); // entity id -> RGB
    /** Nametag id -> mob id. Kept after the mob dies, so a leftover tag can't jump to a mob standing next to it. */
    private static final Map<Integer, Integer> bodies = new HashMap<>();
    private static final Set<String> logged = new HashSet<>();

    private StarredMobsClient() {}

    public static void register(StarredMobsFeature f) {
        feature = f;
        ClientTickEvents.END_CLIENT_TICK.register(StarredMobsClient::tick);
    }

    /** Used by the glow mixins: the outline colour (RGB) of this entity, or null if it shouldn't glow. */
    public static Integer glowColour(Entity e) { return glowing.isEmpty() ? null : glowing.get(e.getId()); }

    private static void tick(Minecraft mc) {
        if (mc.level != lastLevel) { lastLevel = mc.level; bodies.clear(); logged.clear(); }
        // the boss room has no rooms to clear
        if (!feature.isEnabled() || mc.level == null || mc.player == null || !DungeonRun.inDungeon()
                || DungeonRun.bossEntry > 0 || DungeonRun.end > 0) { glowing = Map.of(); return; }

        Map<Integer, Integer> glow = new HashMap<>();
        List<ArmorStand> tags = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e.distanceToSqr(mc.player) > RANGE * RANGE) continue;
            if (e instanceof ArmorStand stand) {
                if (stand.getCustomName() != null) tags.add(stand);
            } else if (feature.minibosses.get() && e instanceof Player p && isBody(p)
                    && StarredMobsFeature.isMiniboss(Text.strip(p.getName().getString()).trim()) && inView(mc, p))
                glow.put(p.getId(), StarredMobsFeature.rgb(feature.miniboss));
        }
        for (ArmorStand tag : tags) {
            String name = Text.strip(tag.getCustomName().getString());
            boolean star = StarredMobsFeature.isStarred(name), mini = StarredMobsFeature.namesMiniboss(name);
            if (!star && !mini) {
                if (DungeonRun.debug()) log(name, "no star", null);
                continue;
            }
            LivingEntity body = bodyOf(mc, tag, name, tags);
            if (DungeonRun.debug()) log(name, star ? "starred" : "miniboss", body);
            if (body == null || !isBody(body) || !inView(mc, body)) continue;
            if (mini && feature.minibosses.get()) glow.put(body.getId(), StarredMobsFeature.rgb(feature.miniboss));
            else if (star) glow.put(body.getId(), StarredMobsFeature.rgb(feature.starred));
        }
        glowing = glow;
    }

    private static LivingEntity bodyOf(Minecraft mc, ArmorStand tag, String name, List<ArmorStand> tags) {
        Integer known = bodies.get(tag.getId());
        if (known != null) return mc.level.getEntity(known) instanceof LivingEntity l ? l : null;
        // a Withermancer has two more entities between it and its nametag
        LivingEntity body = under(tag, mc.level.getEntity(tag.getId() - (name.contains("Withermancer") ? 3 : 1)));
        if (body == null) body = nearest(mc, tag, tags);
        if (body != null) bodies.put(tag.getId(), body.getId());
        return body;
    }

    /** The closest mob below a tag that doesn't have a nametag of its own. */
    private static LivingEntity nearest(Minecraft mc, ArmorStand tag, List<ArmorStand> tags) {
        Set<Integer> taken = new HashSet<>(bodies.values());
        for (ArmorStand t : tags) if (t != tag) taken.add(t.getId() - 1);
        LivingEntity best = null;
        for (Entity e : mc.level.entitiesForRendering()) {
            LivingEntity l = taken.contains(e.getId()) ? null : under(tag, e);
            if (l != null && isBody(l) && (best == null || side(tag, l) < side(tag, best))) best = l;
        }
        return best;
    }

    /** This entity as a mob, if it is one and stands right under the tag. */
    private static LivingEntity under(Entity tag, Entity e) {
        if (!(e instanceof LivingEntity l) || e instanceof ArmorStand || isRealPlayer(e)) return null;
        double dy = tag.getY() - e.getY();
        return side(tag, e) < 1.5 && dy > -1 && dy < 5 ? l : null;
    }

    private static double side(Entity a, Entity b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }

    private static boolean isBody(LivingEntity e) { return e.isAlive() && !e.isInvisible() && !isRealPlayer(e); }

    /** Real players have version 4 UUIDs, Hypixel's player-shaped mobs do not. */
    private static boolean isRealPlayer(Entity e) { return e instanceof Player p && p.getUUID().version() == 4; }

    /** True if its head, middle or feet can be seen. The vanilla outline would otherwise show through walls. */
    private static boolean inView(Minecraft mc, LivingEntity e) {
        Vec3 eye = mc.player.getEyePosition();
        for (double part : new double[]{0.9, 0.5, 0.1}) {
            Vec3 spot = e.position().add(0, e.getBbHeight() * part, 0);
            if (mc.level.clip(new ClipContext(eye, spot, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS)
                return true;
        }
        return false;
    }

    /** Each kind of nametag once per dungeon, without its health so the same mob isn't logged at every hit. */
    private static void log(String tag, String what, LivingEntity body) {
        String kind = tag.replaceAll("[\\d.,]+[kKmMbB]?", "#") + what + (body == null);
        if (logged.add(kind)) SkyHubClient.LOGGER.info("[dungeon] mob tag '{}' {} body={}", tag, what,
                body == null ? "none" : body.getType() + " invisible=" + body.isInvisible());
    }
}

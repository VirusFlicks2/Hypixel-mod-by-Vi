package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vi.modid.core.Features;
import vi.modid.render.WorldRender;
import vi.modid.slayer.SlayerHighlightFeature;
import vi.modid.slayer.SlayerSigns;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Finds slayer bosses once a tick and outlines them for {@link SlayerHighlightFeature}.
 * Hypixel shows a boss as a floating nametag ("☠ Revenant Horror 1.5M❤") with a "Name's SLAYER BOSS"
 * line just under it; the mob itself is the living entity right below the tag.
 */
public final class SlayerHighlightClient {
    private static final int MINE = 0xFFFF5555, OTHERS = 0xFFAAAAAA;
    /** Lower-case pieces of every slayer boss name (all tiers). */
    private static final String[] BOSS_KEYS = {
            "revenant horror", "atoned horror",            // Zombie
            "broodfather", "conjoined brood",              // Spider (tier 5 is the Primordial Broodfather)
            "sven packmaster", "packmaster soul",          // Wolf
            "voidgloom seraph",                            // Enderman
            "inferno demonlord",                           // Blaze
            "bloodfiend"                                   // Vampire (Riftstalker Bloodfiend)
    };

    private static final java.util.regex.Pattern COLOUR = java.util.regex.Pattern.compile("§.");

    private record Boss(Entity tag, Entity body, String name, boolean mine) {}

    private static SlayerHighlightFeature feature;
    private static final List<Boss> bosses = new ArrayList<>();
    private static final Set<Integer> logged = new HashSet<>();
    private static int ticks;

    private SlayerHighlightClient() {}

    public static void register(SlayerHighlightFeature f) {
        feature = f;
        ClientTickEvents.END_CLIENT_TICK.register(SlayerHighlightClient::tick);
        WorldRender.register(SlayerHighlightClient::render);
    }

    private static void tick(Minecraft mc) {
        bosses.clear();
        if (!feature.isEnabled() || mc.player == null || mc.level == null) { logged.clear(); return; }
        ticks++;
        Player me = mc.player;
        String myName = me.getName().getString();

        List<Entity> tags = new ArrayList<>();
        List<Entity> owners = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == me || e.distanceToSqr(me) > 64 * 64) continue;
            String n = name(e);
            if (n == null) continue;
            String low = n.toLowerCase(Locale.ROOT);
            if (SlayerSigns.owner(n, myName) != null) owners.add(e);
            else if (isBoss(low)) tags.add(e);
        }

        boolean svenHelper = Features.SVEN_T5 != null && Features.SVEN_T5.isEnabled();
        for (Entity tag : tags) {
            String n = name(tag);
            String low = n.toLowerCase(Locale.ROOT);
            if (svenHelper && low.contains("packmaster soul")) continue; // the Sven T5 Helper draws that one
            // Yours only if the owner line right by it has your name. No line at all = can't tell, so it
            // only counts when "Only Highlight My Bosses" is off.
            boolean mine = Boolean.TRUE.equals(mine(tag, owners, myName));
            if (feature.debug.get() && logged.add(tag.getId()))
                SkyHubClient.LOGGER.info("[slayer highlight] boss '{}' mine={} owner lines nearby={}", n, mine,
                        owners.stream().filter(o -> o.distanceToSqr(tag) < 4 * 4).map(SlayerHighlightClient::name).toList());
            if (feature.onlyMine.get() && !mine) continue;
            bosses.add(new Boss(tag, bodyFor(mc, tag, low.contains("bloodfiend")), n, mine));
        }
        if (ticks % 200 == 0) logged.removeIf(id -> mc.level.getEntity(id) == null);
    }

    private static void render(WorldRender.Frame fr) {
        if (!feature.isEnabled() || bosses.isEmpty()) return;
        WorldRender.Frame f = fr.occluded(); // never through walls
        for (Boss b : bosses) {
            if (b.tag().isRemoved()) continue;
            int col = b.mine() ? MINE : OTHERS;
            AABB box;
            if (b.body() != null && !b.body().isRemoved()) box = b.body().getBoundingBox().inflate(0.15);
            else {
                Vec3 t = b.tag().position();
                box = new AABB(t.x - 0.5, t.y - 2.0, t.z - 0.5, t.x + 0.5, t.y - 0.1, t.z + 0.5);
            }
            f.box(box, col, 3f);
            if (feature.showName.get())
                f.label(b.name(), new Vec3((box.minX + box.maxX) / 2, box.maxY + 0.6, (box.minZ + box.maxZ) / 2), 1.2f, col);
        }
    }

    static boolean isBoss(String low) {
        for (String k : BOSS_KEYS) if (low.contains(k)) return true;
        return false;
    }

    /** What the owner line closest to this nametag says: TRUE = yours, FALSE = someone else's, null = no line there. */
    public static Boolean mine(Entity tag, List<Entity> owners, String me) {
        Entity best = null;
        for (Entity o : owners)
            if (o.distanceToSqr(tag) < 3.5 * 3.5 && (best == null || o.distanceToSqr(tag) < best.distanceToSqr(tag))) best = o;
        String line = best == null ? null : name(best);
        return line == null ? null : SlayerSigns.owner(line, me);
    }

    /** The mob a floating nametag belongs to: the tag itself if it's a visible mob, else the nearest mob just below it. */
    static Entity bodyFor(Minecraft mc, Entity tag, boolean playerModel) {
        if (canBeBody(tag, playerModel)) return tag;
        Vec3 t = tag.position();
        // Hypixel makes the tag right after its mob, so the mob has the entity id before it
        Entity before = mc.level.getEntity(tag.getId() - 1);
        if (before instanceof LivingEntity && !(before instanceof ArmorStand) && before instanceof Player == playerModel && under(t, before) < 3) return before;
        String text = name(tag);
        if (text != null && text.toLowerCase(Locale.ROOT).contains("voidgloom")) {
            // it is tall and teleports, so the tag can be further off than the limits below, with other mobs closer
            Entity man = null;
            for (Entity e : mc.level.entitiesForRendering())
                if (e instanceof Enderman && under(t, e) < (man == null ? 2.5 : under(t, man))) man = e;
            if (man != null) return man;
        }
        Entity best = null; double bestD = Double.MAX_VALUE;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == tag || !canBeBody(e, playerModel)) continue;
            Vec3 p = e.position();
            double dy = t.y - p.y;
            if (dy < -0.5 || dy > 4.0) continue;
            double dh = Math.hypot(p.x - t.x, p.z - t.z);
            if (dh > 1.5) continue;
            double d = dh + Math.abs(dy) * 0.25;
            if (d < bestD) { bestD = d; best = e; }
        }
        return best;
    }

    /** How far this mob is to the side of a nametag at t, or a huge number if it isn't below it. */
    private static double under(Vec3 t, Entity mob) {
        Vec3 p = mob.position();
        double dy = t.y - p.y;
        return dy < -1 || dy > 6 ? 1e9 : Math.hypot(p.x - t.x, p.z - t.z);
    }

    /**
     * The vampire boss is a player model ({@code playerModel}), every other boss is a mob. Real players have
     * version 4 UUIDs, Hypixel's player-shaped mobs do not.
     */
    private static boolean canBeBody(Entity e, boolean playerModel) {
        if (!(e instanceof LivingEntity) || e.isInvisible()) return false;
        return playerModel ? e instanceof Player p && p.getUUID().version() != 4 : !(e instanceof Player);
    }

    static String name(Entity e) {
        try {
            if (e.getCustomName() == null) return null;
            String s = e.getCustomName().getString();
            // most names have no colour codes: don't build the pattern for every mob every tick
            return (s.indexOf('§') < 0 ? s : COLOUR.matcher(s).replaceAll("")).trim();
        } catch (RuntimeException ex) { return null; }
    }
}

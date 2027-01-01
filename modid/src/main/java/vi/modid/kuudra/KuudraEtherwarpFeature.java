package vi.modid.kuudra;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;
import vi.modid.render.WorldRender;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Kuudra Etherwarp Spots: once your pearl to the pile is in the air, marks where to look to Etherwarp to the next crate
 * from where you will land. After the landing the marks sit on the real blocks. Display only, it never moves your view.
 */
public class KuudraEtherwarpFeature extends Feature {
    private static final int AQUA = 0xFF55FFFF, GREEN = 0xFF55FF55, DIM = 0x9055FFFF;
    /** How long the marks stay after the pearl was seen, and how long to look for where it lands. In ticks. */
    private static final int STAY = 120, LOOK = 40;

    public final Setting.Bool early = add(new Setting.Bool("early", "Show Them While The Pearl Flies", true));
    public final Setting.Bool next = add(new Setting.Bool("next", "Green For Your Next Crate", true));
    public final Setting.Bool names = add(new Setting.Bool("names", "Names", true));
    public final Setting.Slider size = add(new Setting.Slider("size", "Mark Size", 1, 0.5, 2, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Kuudra Etherwarp Spots (debug)", false));

    private final Set<Integer> done = new HashSet<>();
    private EtherSpots.Area area;
    private Vec3 landing;
    private int left;
    private boolean landed;

    public KuudraEtherwarpFeature() {
        super("kuudra_etherwarp", "Kuudra Etherwarp Spots",
                "While your pearl flies to the pile, shows where to look to Etherwarp to the next crate once you land.",
                Category.COMBAT, "Kuudra");
    }

    public void install() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        WorldRender.register(this::draw);
    }

    private void stop() {
        area = null;
        landing = null;
        landed = false;
        left = 0;
    }

    private void tick(Minecraft mc) {
        if (!isEnabled() || mc.level == null || mc.player == null || !KuudraFight.supplies()) {
            if (area != null || !done.isEmpty()) {
                stop();
                done.clear();
            }
            return;
        }
        Vec3 me = mc.player.position();
        if (area != null) {
            double far = Math.hypot(me.x - landing.x, me.z - landing.z);
            if (far < 3 && !landed) {
                landed = true;
                if (debug.get()) KuudraFight.LOGGER.info("[kuudra ether] landed at {}, expected {}", me, landing);
            }
            // gone again: you warped, or walked off
            if (--left <= 0 || landed && far > 8) stop();
        }
        EtherSpots.Area from = EtherSpots.at(me.x, me.z);
        if (from == null) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e.getType() != EntityTypes.ENDER_PEARL || done.contains(e.getId())) continue;
            Entity owner = e instanceof Projectile p ? p.getOwner() : null;
            if (owner != null && owner != mc.player || e.tickCount > LOOK || e.tickCount <= 2 && e.distanceTo(mc.player) > 8) {
                done.add(e.getId()); // someone else's
                continue;
            }
            Vec3 at = e.position(), move = e.getDeltaMovement();
            double[] s = EtherSpots.thrown(at.x, at.y, at.z, move.x, move.y, move.z, e.tickCount);
            double[] l = EtherSpots.landing((x, y, z, tx, ty, tz) -> hit(mc, new Vec3(x, y, z), new Vec3(tx, ty, tz)), s[0], s[1], s[2], s[3], s[4], s[5]);
            if (l == null) continue;
            done.add(e.getId());
            boolean good = from.onPile(l[0], l[2]);
            if (debug.get()) KuudraFight.LOGGER.info("[kuudra ether] pearl from {} thrown at {} moving {} lands at {} {} {}, on the pile: {}", from.spot(), new Vec3(s[0], s[1], s[2]), new Vec3(s[3], s[4], s[5]), l[0], l[1], l[2], good);
            if (!good) continue; // the one to your next crate lands elsewhere, keep the marks for the first
            area = from;
            landing = new Vec3(l[0], l[1], l[2]);
            landed = false;
            left = STAY;
        }
    }

    private static double[] hit(Minecraft mc, Vec3 from, Vec3 to) {
        BlockHitResult h = mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return h.getType() == HitResult.Type.BLOCK ? new double[]{h.getLocation().x, h.getLocation().y, h.getLocation().z} : null;
    }

    /** Where to draw a mark: on its block, or before you land where it will be on your screen once you have. */
    private Vec3 place(EtherSpots.Target t, Vec3 camera) {
        // a bit under the top: your eyes are hardly higher than these blocks, so a look at the top itself can pass over
        Vec3 top = new Vec3(t.x() + 0.5, t.y() + 0.8, t.z() + 0.5);
        return landed ? top : camera.add(top.subtract(landing.add(0, EtherSpots.SNEAK_EYE, 0)));
    }

    private void draw(WorldRender.Frame f) {
        if (!isEnabled() || area == null || !landed && !early.get() || !KuudraFight.supplies()) return;
        SupplyLogic.Spot go = next.get() ? KuudraFight.SUPPLIES.next() : null;
        List<EtherSpots.Target> targets = area.targets();
        for (EtherSpots.Target t : targets) {
            boolean mine = t.crate() == go;
            int color = mine ? GREEN : go != null ? DIM : AQUA;
            Vec3 at = place(t, f.cameraPos());
            Vec3 dir = at.subtract(f.cameraPos()).normalize(), side = dir.cross(new Vec3(0, 1, 0)).normalize();
            double r = 0.7 * size.get(), far = at.distanceTo(f.cameraPos());
            KuudraPearlFeature.ring(f, at, side, side.cross(dir).normalize(), r, color);
            f.solidBox(AABB.ofSize(at, 0.25, 0.25, 0.25), color);
            if (names.get()) f.label((mine ? "NEXT: " : "") + t.label(), at.add(0, r + far * 0.045, 0), (float) Math.max(1, far / 9), color);
        }
    }
}

package vi.modid.kuudra;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vi.modid.alerts.Alerts;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;
import vi.modid.render.WorldRender;

/** Kuudra Supplies: marks the crates and the piles that still need one, and says which crate to get next. Display only. */
public class KuudraSuppliesFeature extends Feature {
    private static final int GOLD = 0xFFFFD54F, AQUA = 0xFF55FFFF, GREEN = 0xFF55FF55, RED = 0xFFFF5555, WHITE = 0xFFFFFFFF;

    public final Setting.Bool crates = add(new Setting.Bool("crates", "Mark The Crates", true));
    public final Setting.Bool reach = add(new Setting.Bool("reach", "Ring Around Each Crate (where a hook works)", true));
    public final Setting.Bool piles = add(new Setting.Bool("piles", "Mark The Piles That Still Need A Crate", true));
    public final Setting.Bool circle = add(new Setting.Bool("circle", "Ring Where You Can Drop It Off", true));
    public final Setting.Bool next = add(new Setting.Bool("next", "Say Which Crate To Get Next", true));
    public final Setting.Bool sound = add(new Setting.Bool("sound", "Sound With That Alert", true));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Kuudra Supplies (debug)", false));

    public KuudraSuppliesFeature() {
        super("kuudra_supplies", "Kuudra Supplies",
                "Markers on the crates and on the piles that still need one, and which crate to get after your first.",
                Category.COMBAT, "Kuudra");
    }

    public void install() { WorldRender.register(this::draw); }

    /** The missing crate was found, or someone said it in party chat. */
    void missingFound() {
        if (!isEnabled() || !next.get()) return;
        SupplyLogic.Spot none = KuudraFight.SUPPLIES.missing(), go = KuudraFight.SUPPLIES.next();
        Alerts.show("No " + none.label + (go == null ? "" : ". Next crate: " + go.label), GOLD, sound.get());
    }

    private void draw(WorldRender.Frame see) {
        Minecraft mc = Minecraft.getInstance();
        if (!isEnabled() || mc.player == null || KuudraFight.phase != KuudraLogic.SUPPLIES || !KuudraFight.on()) return;
        WorldRender.Frame f = see.occluded(); // hidden behind blocks, like the crates themselves
        SupplyLogic.Spot go = next.get() ? KuudraFight.SUPPLIES.next() : null, missing = KuudraFight.SUPPLIES.missing();
        for (SupplyLogic.Crate c : crates.get() ? KuudraFight.crates : java.util.List.<SupplyLogic.Crate>of()) {
            SupplyLogic.Spot spot = SupplyLogic.spotOf(c);
            boolean mine = go != null && spot == go;
            int color = mine ? GOLD : AQUA;
            Vec3 middle = new Vec3(c.x() + 0.5, SupplyLogic.CRATE_Y, c.z() + 0.5);
            f.box(AABB.ofSize(middle.add(0, -0.5, 0), 1, 1, 1), color, 3);
            f.line(middle, middle.add(0, 30, 0), color, mine ? 5 : 3);
            if (reach.get()) KuudraFight.circle(f, middle.add(0, 0.1, 1), 5, color & 0xFFFFFF | 0x90000000, 2);
            KuudraFight.label(f, (mine ? "NEXT: " : "") + (spot == null ? "Crate" : spot.label), middle.add(0, 2.5, 0), color);
        }
        if (!piles.get()) return;
        boolean aiming = vi.modid.core.Features.KUUDRA_PEARLS.aiming();
        for (SupplyLogic.Spot s : SupplyLogic.Spot.values()) {
            if (!s.hasPile() || KuudraFight.SUPPLIES.isFull(s)) continue;
            int color = s == missing ? RED : WHITE;
            Vec3 middle = new Vec3(s.pileX, SupplyLogic.PILE_Y, s.pileZ);
            f.box(AABB.ofSize(middle.add(0, 0.5, 0), 1, 1, 1), color, 3);
            // the aim rings float right over the piles, a beam would run through them
            if (!aiming) f.line(middle.add(0, 1, 0), middle.add(0, 25, 0), color, 2);
            KuudraFight.label(f, s.label + (s == missing ? " (no crate)" : ""), middle.add(0, 2.5, 0), color);
            if (!circle.get()) continue;
            boolean in = Math.hypot(mc.player.getX() - s.pileX, mc.player.getZ() - s.pileZ) <= SupplyLogic.PLACE_RADIUS;
            KuudraFight.circle(f, middle.add(0, 0.7, 0), SupplyLogic.PLACE_RADIUS, in ? GREEN : color, in ? 5 : 2);
        }
    }
}

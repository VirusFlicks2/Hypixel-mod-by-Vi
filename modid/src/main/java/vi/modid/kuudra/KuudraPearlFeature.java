package vi.modid.kuudra;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vi.modid.alerts.Alerts;
import vi.modid.client.puzzles.ServerTicks;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;
import vi.modid.render.WorldRender;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Kuudra Pearl Helper: a ring to aim at for each pearl you can throw from where you stand, a countdown to the throw
 * while you pull up a crate, and the safe spot blocks outlined. It only draws; you aim and throw.
 */
public class KuudraPearlFeature extends Feature {
    private static final int BLUE = 0xFF55FFFF, PURPLE = 0xFFFF77FF, GREEN = 0xFF55FF55, ORANGE = 0xFFFFAA00;
    private static final double AHEAD = 13, RING = 0.17;

    public final Setting.Bool spots = add(new Setting.Bool("safe_spots", "Highlight The Safe Spot Blocks", true));
    public final Setting.Choice which = add(new Setting.Choice("which_spots", "Which Safe Spots", List.of("All", "Nearest"), "All"));
    public final Setting.Bool aim = add(new Setting.Bool("aim", "Show Where To Aim", true));
    public final Setting.Bool twice = add(new Setting.Bool("double", "Also Show The Pearl To Your Next Crate", true));
    public final Setting.Bool names = add(new Setting.Bool("names", "Name Each Ring", true));
    public final Setting.Bool timer = add(new Setting.Bool("timer", "Countdown To The Throw", true));
    public final Setting.Bool sound = add(new Setting.Bool("sound", "Ding When It Is Time", true));
    public final Setting.Choice talisman = add(new Setting.Choice("talisman", "Your Kuudra Talisman (for the countdown)",
            List.of("None", "Tier 1", "Tier 2", "Tier 3"), "Tier 3"));
    public final Setting.Slider ping = add(new Setting.Slider("ping", "Your Ping (ms, throws this much earlier)", 100, 0, 400, 5));
    public final Setting.Slider size = add(new Setting.Slider("size", "Ring Size", 1.3, 0.5, 2, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Kuudra Pearls (debug)", false));

    private record Shot(PearlSpots.Throw to, PearlAim.Aim aim, boolean blocked) {}

    private PearlSpots.Area area;
    private List<Shot> shots = List.of();
    private final Set<String> ready = new HashSet<>();

    public KuudraPearlFeature() {
        super("kuudra_pearls", "Kuudra Pearl Helper",
                "Where to aim your pearls for the piles, when to throw them, and the safe spot blocks to stand on.",
                Category.COMBAT, "Kuudra");
    }

    public void install() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        WorldRender.register(this::draw);
    }

    int talisman() { return List.of("None", "Tier 1", "Tier 2", "Tier 3").indexOf(talisman.get()); }

    /** True while rings are on screen. */
    boolean aiming() { return !shots.isEmpty(); }

    void reset() {
        area = null;
        shots = List.of();
        ready.clear();
    }

    private void tick(Minecraft mc) {
        if (mc.player == null || !isEnabled() || !KuudraFight.supplies()) {
            shots = List.of();
            area = null;
            return;
        }
        Vec3 feet = mc.player.position();
        PearlSpots.Area before = area;
        area = PearlSpots.at(feet.x, feet.z, area);
        if (area != before && area != null) KuudraFight.log("area " + area.name(), "pearl area {}", area.name());
        List<Shot> now = new ArrayList<>();
        if (area != null && aim.get()) {
            for (PearlSpots.Throw t : area.throwing()) {
                if (!t.shown(KuudraFight.SUPPLIES.missing()) || t.kind() == PearlSpots.Kind.DOUBLE && !twice.get()) continue;
                PearlAim.Aim a = PearlAim.show(feet.x, feet.y, feet.z, t.x(), t.y(), t.z(), t.kind() != PearlSpots.Kind.LOW, mc.player.isShiftKeyDown());
                if (a != null) now.add(new Shot(t, a, t.kind() == PearlSpots.Kind.LOW && blocked(feet.add(0, 1.52, 0), a)));
            }
        }
        shots = now;
        if (!KuudraFight.PICKUP.picking(ServerTicks.millis())) ready.clear();
    }

    /** True if a crate giant stands in the pearl's way. */
    private static boolean blocked(Vec3 from, PearlAim.Aim a) {
        if (KuudraFight.giants.isEmpty()) return false;
        Vec3 at = from, move = new Vec3(a.x(), a.y(), a.z()).scale(1.5);
        for (int t = 0; t < a.ticks(); t++) {
            Vec3 next = at.add(move);
            for (AABB giant : KuudraFight.giants) if (giant.clip(at, next).isPresent()) return true;
            at = next;
            move = move.scale(0.99).add(0, -0.03, 0);
        }
        return false;
    }

    private void draw(WorldRender.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        if (!isEnabled() || mc.player == null || !KuudraFight.supplies()) return;
        if (spots.get()) {
            for (PearlSpots.Block b : which.get().equals("All") ? PearlSpots.allStand() : area == null ? List.<PearlSpots.Block>of() : area.stand()) spot(f, mc, b);
        }
        long now = ServerTicks.millis();
        boolean picking = timer.get() && KuudraFight.PICKUP.picking(now);
        for (Shot s : shots) {
            Vec3 dir = new Vec3(s.aim.x(), s.aim.y(), s.aim.z());
            Vec3 at = f.cameraPos().add(dir.scale(AHEAD));
            boolean twice = s.to.kind() == PearlSpots.Kind.DOUBLE;
            int color = s.blocked ? ORANGE : twice ? PURPLE : BLUE;
            String time = "";
            if (picking) {
                int ticks = KuudraFight.pickupTicks() + (twice ? PickupTimer.DOUBLE_LATER : 0);
                long left = KuudraFight.PICKUP.untilThrow(ticks, s.aim.ticks(), (int) Math.round(ping.get()), now);
                // once it said throw it stays, a late title must not take it back
                if (left <= 0 && ready.add(s.to.label()) && sound.get()) Alerts.ding(twice ? 1.2f : 1.6f);
                boolean go = ready.contains(s.to.label());
                time = PickupTimer.text(go ? 0 : left);
                if (go) color = GREEN;
            }
            Vec3 side = dir.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(dir).normalize();
            ring(f, at, side, up, RING * size.get(), color);
            f.solidBox(AABB.ofSize(at, 0.04, 0.04, 0.04), color);
            double off = RING * size.get();
            // the time goes below the ring: Hypixel's pickup title covers what is above the crosshair
            if (!time.isEmpty()) f.label(time, at.add(up.scale(-off - 0.06)), 2f, color);
            if (names.get()) f.label(s.blocked ? s.to.label() + " (giant in the way)" : s.to.label(), at.add(up.scale(off + 0.35)), 1.2f, color);
        }
    }

    /** Filled and outlined, green while you stand on it. */
    private static void spot(WorldRender.Frame f, Minecraft mc, PearlSpots.Block b) {
        boolean on = mc.player.getBlockX() == b.x() && mc.player.getBlockZ() == b.z() && Math.abs(mc.player.getY() - b.y() - 1) < 1.1;
        int color = on ? GREEN : BLUE;
        f.filledBox(new AABB(b.x(), b.y(), b.z(), b.x() + 1, b.y() + 1, b.z() + 1).inflate(0.005), color & 0xFFFFFF | 0x50000000);
        f.blockBox(b.x(), b.y(), b.z(), color, 3);
    }

    private static void ring(WorldRender.Frame f, Vec3 middle, Vec3 side, Vec3 up, double r, int color) {
        List<Vec3> points = new ArrayList<>();
        for (int i = 0; i <= 32; i++) {
            double a = Math.PI * 2 * i / 32;
            points.add(middle.add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r)));
        }
        f.line(points, color, 3);
    }
}

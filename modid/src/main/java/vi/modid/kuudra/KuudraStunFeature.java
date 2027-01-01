/*
 * Positions from IQ Addons (github.com/pehenrii/IQ), StunWaypointsFeature.java and custom_waypoints.json, Apache
 * License 2.0. Changed for Mod by Vi: drawn with our own markers.
 */
package vi.modid.kuudra;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vi.modid.client.puzzles.ServerTicks;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.render.WorldRender;

import java.util.List;
import java.util.Locale;

/** Kuudra Stun & DPS Spots: a timer until Kuudra eats you out of the cannon, the pod to break, and where to stand. Display only. */
public class KuudraStunFeature extends Feature {
    private static final int AQUA = 0xFF55FFFF, GREEN = 0xFF55FF55, GOLD = 0xFFFFD54F;
    private static final int[][] AGGRO = {{-89, 78, -79}, {-85, 78, -86}, {-83, 78, -93}};
    private static final int[][] DPS = {{-111, 78, -72}, {-111, 78, -73}, {-114, 76, -69}, {-114, 76, -70}};
    private static final int[] SKIP = {-175, 31, -156};

    public final Setting.Bool timer = add(new Setting.Bool("timer", "Timer Until You Are Eaten", true));
    public final Setting.Bool stun = add(new Setting.Bool("stun", "Mark The Pod To Break", true));
    public final Setting.Choice pod = add(new Setting.Choice("pod", "Which Pod", List.of("Left", "Right", "Back", "All"), "Left"));
    public final Setting.Bool skip = add(new Setting.Bool("skip", "Mark The Skip Block Inside Kuudra", true));
    public final Setting.Bool dps = add(new Setting.Bool("dps", "Mark The DPS Spots", true));
    private final Setting.Group layout = add(new Setting.Group("layout", "Timer Position & Size"));
    public final Setting.Slider x = inLayout(new Setting.Slider("x", "Timer X (%)", 50, 0, 100, 1));
    public final Setting.Slider y = inLayout(new Setting.Slider("y", "Timer Y (%)", 58, 0, 100, 1));
    public final Setting.Slider scale = inLayout(new Setting.Slider("scale", "Timer Size", 2.0, 0.5, 4.0, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Kuudra Stun (debug)", false));

    public KuudraStunFeature() {
        super("kuudra_stun", "Kuudra Stun & DPS Spots",
                "Countdown until Kuudra eats you, the pod to break inside, and the blocks for DPS.", Category.COMBAT, "Kuudra");
    }

    private <S extends Setting<?>> S inLayout(S s) { s.setGroup(layout); return add(s); }

    public void install() {
        HudManager.register(new HudWidget("Kuudra Eaten Timer", x, y, scale,
                () -> isEnabled() && timer.get() && KuudraFight.on() && KuudraFight.FIGHT.untilEaten(ServerTicks.now()) > 0,
                preview -> {
                    long left = preview ? 44 : KuudraFight.FIGHT.untilEaten(ServerTicks.now());
                    return KuudraFight.bigText(String.format(Locale.ROOT, "Eaten in %.2fs", left / 20.0), left > 20 ? GOLD : GREEN);
                }));
        WorldRender.register(this::draw);
    }

    private void draw(WorldRender.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        int phase = KuudraFight.phase;
        if (!isEnabled() || mc.player == null || phase < KuudraLogic.EATEN || phase > KuudraLogic.SKIP) return;
        Vec3 me = mc.player.position();
        if (me.y < 55 && Math.hypot(me.x + 161, me.z + 186) < 40) {
            if (stun.get() && phase <= KuudraLogic.STUN) {
                pod(f, "Right", -168, 28, -168);
                pod(f, "Left", -153, 27, -173);
                pod(f, "Back", -155, 29, -157);
            }
            if (skip.get()) block(f, SKIP, "Skip", AQUA);
            return;
        }
        if (!dps.get() || phase != KuudraLogic.EATEN) return;
        WorldRender.Frame hidden = f.occluded();
        for (int[] b : AGGRO) block(hidden, b, "Aggro", AQUA);
        for (int[] b : DPS) block(hidden, b, b == DPS[0] || b == DPS[2] ? "DPS" : "", GREEN);
    }

    private void pod(WorldRender.Frame f, String name, int bx, int by, int bz) {
        if (pod.get().equals("All") || pod.get().equals(name)) block(f, new int[]{bx, by, bz}, name + " pod", GOLD);
    }

    private static void block(WorldRender.Frame f, int[] b, String name, int color) {
        f.filledBox(new AABB(b[0], b[1], b[2], b[0] + 1, b[1] + 1, b[2] + 1).inflate(0.005), color & 0xFFFFFF | 0x50000000);
        f.blockBox(b[0], b[1], b[2], color, 3);
        if (!name.isEmpty()) KuudraFight.label(f, name, new Vec3(b[0] + 0.5, b[1] + 2, b[2] + 0.5), color);
    }
}

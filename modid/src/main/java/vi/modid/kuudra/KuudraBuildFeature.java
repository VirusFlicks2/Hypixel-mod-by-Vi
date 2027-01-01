package vi.modid.kuudra;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.hud.Panel;
import vi.modid.render.WorldRender;

import java.util.Locale;
import java.util.Map;

import static vi.modid.hud.Panel.*;

/** Kuudra Build: how far the Ballista is, who is fresh and for how long, and markers on the piles. Display only. */
public class KuudraBuildFeature extends Feature {
    public final Setting.Bool panel = add(new Setting.Bool("panel", "Progress Panel", true));
    public final Setting.Bool fresh = add(new Setting.Bool("fresh", "Fresh Tools Timers On The Panel", true));
    public final Setting.Bool piles = add(new Setting.Bool("piles", "Mark The Piles In Their Progress Colour", true));
    public final Setting.Bool team = add(new Setting.Bool("team", "Highlight Teammates You Can See", true));
    public final Setting.Bool freshGlow = add(new Setting.Bool("fresh_glow", "Highlight Fresh Teammates In Green", true));
    private final Setting.Group layout = add(new Setting.Group("layout", "Panel Position & Size"));
    public final Setting.Slider x = inLayout(new Setting.Slider("x", "Panel X (%)", 72, 0, 100, 1));
    public final Setting.Slider y = inLayout(new Setting.Slider("y", "Panel Y (%)", 45, 0, 100, 1));
    public final Setting.Slider scale = inLayout(new Setting.Slider("scale", "Panel Size", 1.0, 0.5, 3.0, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Kuudra Build (debug)", false));

    private ItemStack icon;

    public KuudraBuildFeature() {
        super("kuudra_build", "Kuudra Build",
                "Ballista progress, Fresh Tools timers, pile markers and teammate highlights.", Category.COMBAT, "Kuudra");
    }

    private <S extends Setting<?>> S inLayout(S s) { s.setGroup(layout); return add(s); }

    public void install() {
        HudManager.register(new HudWidget("Kuudra Build", x, y, scale,
                () -> isEnabled() && panel.get() && KuudraFight.phase == KuudraLogic.BUILD, this::content));
        WorldRender.register(f -> {
            if (!isEnabled() || !piles.get() || KuudraFight.phase != KuudraLogic.BUILD) return;
            WorldRender.Frame hidden = f.occluded();
            for (KuudraFight.Pile p : KuudraFight.piles) {
                if (p.percent() >= 100) continue;
                int color = FightLogic.pileColor(p.percent());
                hidden.box(AABB.ofSize(p.at().add(0, 0.5, 0), 1, 1, 1), color, 3);
                hidden.line(p.at().add(0, 1, 0), p.at().add(0, 20, 0), color, 3);
                KuudraFight.label(hidden, p.percent() + "%", p.at().add(0, 2.6, 0), color);
            }
        });
    }

    private HudWidget.Content content(boolean preview) {
        if (icon == null) icon = new ItemStack(Items.CROSSBOW);
        Panel p = new Panel("Kuudra Build", ORANGE, icon);
        int percent = preview ? 62 : KuudraFight.build, helping = preview ? 3 : KuudraFight.helping;
        if (percent < 0) p.note("Progress not seen yet", GRAY);
        else p.bar(percent / 100.0, percent + "%", percent >= 80 ? GREEN : GOLD);
        if (helping >= 0) p.line("Building", LABEL, String.valueOf(helping), helping >= 4 ? GREEN : WHITE, "", GRAY);
        if (fresh.get()) {
            Map<String, Long> who = preview ? Map.of("You", 7_400L) : KuudraFight.FIGHT.fresh(System.currentTimeMillis());
            who.forEach((name, left) -> p.line("Fresh: " + name, LABEL, String.format(Locale.ROOT, "%.1fs", left / 1000.0),
                    left > 3_000 ? GREEN : RED, "", GRAY));
        }
        return p.build();
    }
}

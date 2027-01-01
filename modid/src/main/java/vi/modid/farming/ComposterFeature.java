package vi.modid.farming;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

/** Composter: what is in it, when it runs out, and an alert before it does, wherever you are. Display and alerts only. */
public class ComposterFeature extends Feature {
    public final Setting.Bool everywhere = add(new Setting.Bool("everywhere", "Show Outside The Garden Too", false));
    public final Setting.Bool alert = add(new Setting.Bool("alert", "Alert When It Runs Low Or Is Empty", true));
    public final Setting.Slider lead = add(new Setting.Slider("lead", "Alert This Many Minutes Before It Is Empty", 15, 0, 120, 5));
    public final Setting.Bool alertEverywhere = add(new Setting.Bool("alert_everywhere", "Alert Outside The Garden Too", true));
    public final Setting.Bool sound = add(new Setting.Bool("sound", "Sound", true));
    private final Setting.Group layout = add(new Setting.Group("layout", "Panel Position & Size"));
    public final Setting.Slider x = in(layout, new Setting.Slider("x", "Panel X (%)", 2, 0, 100, 1));
    public final Setting.Slider y = in(layout, new Setting.Slider("y", "Panel Y (%)", 75, 0, 100, 1));
    public final Setting.Slider scale = in(layout, new Setting.Slider("scale", "Panel Size", 1.0, 0.5, 3.0, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Composter Lines (debug)", false));

    public ComposterFeature() {
        super("composter", "Composter",
                "What is in your composter and when it runs out, with an alert before it does. Open Composter Upgrades once so it "
                        + "knows your speed and costs.",
                Category.FARMING);
    }

    private <S extends Setting<?>> S in(Setting.Group g, S s) { s.setGroup(g); return add(s); }
}

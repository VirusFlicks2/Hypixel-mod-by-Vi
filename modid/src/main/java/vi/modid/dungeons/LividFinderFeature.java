package vi.modid.dungeons;

import vi.modid.core.Setting;

/** Livid Finder: shows which of the nine Livids on floor 5 is the real one. Display only. */
public class LividFinderFeature extends DungeonFeature {
    public final Setting.Bool box = add(new Setting.Bool("box", "Box Around The Real Livid", true));
    public final Setting.Bool alert = add(new Setting.Bool("alert", "Say Its Name And Colour On Screen", true));
    public final Setting.Bool timer = add(new Setting.Bool("timer", "Timer Until Livid Can Be Hurt", true));
    public final Setting.Slider width = add(new Setting.Slider("width", "Line Width", 4, 1, 8, 1));
    public final Setting.Slider x = inLayout(new Setting.Slider("x", "Timer X (%)", 50, 0, 100, 1));
    public final Setting.Slider y = inLayout(new Setting.Slider("y", "Timer Y (%)", 62, 0, 100, 1));
    public final Setting.Slider scale = inLayout(new Setting.Slider("scale", "Timer Size", 2.0, 0.5, 4.0, 0.1));

    public LividFinderFeature() {
        super("livid_finder", "Livid Finder (beta)",
                "Floor 5 boss: puts a box around the real Livid, from the wool colour in the ceiling. The box hides behind "
                        + "blocks and while you are blinded.", "Boss");
    }
}

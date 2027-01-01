package vi.modid.farming;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

/** Crop Milestones: progress of the crop you are farming, how fast, and how long until the next milestone. Display only. */
public class CropMilestonesFeature extends Feature {
    public final Setting.Bool onlyFarming = add(new Setting.Bool("only_farming", "Only Show While Farming", false));
    public final Setting.Bool pastMax = add(new Setting.Bool("past_max", "Keep Counting Past Milestone 46", true));
    public final Setting.Bool alert = add(new Setting.Bool("alert", "Alert For Milestones Past 46", true));
    public final Setting.Slider nearest = add(new Setting.Slider("nearest", "Other Crops To List (closest to their next one)", 3, 0, 12, 1));
    private final Setting.Group layout = add(new Setting.Group("layout", "Panel Position & Size"));
    public final Setting.Slider x = in(layout, new Setting.Slider("x", "Panel X (%)", 2, 0, 100, 1));
    public final Setting.Slider y = in(layout, new Setting.Slider("y", "Panel Y (%)", 42, 0, 100, 1));
    public final Setting.Slider scale = in(layout, new Setting.Slider("scale", "Panel Size", 1.0, 0.5, 3.0, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Crop Milestone Lines (debug)", false));

    public CropMilestonesFeature() {
        super("crop_milestones", "Crop Milestones",
                "Progress to the next milestone of the crop you farm, crops per hour and the time left. Type /cropmilestones once "
                        + "for exact numbers. Counting between two visits to that menu needs Cultivating on your tool.",
                Category.FARMING);
    }

    private <S extends Setting<?>> S in(Setting.Group g, S s) { s.setGroup(g); return add(s); }
}

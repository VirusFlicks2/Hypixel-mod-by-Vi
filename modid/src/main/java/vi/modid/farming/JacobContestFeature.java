package vi.modid.farming;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

import java.util.EnumMap;
import java.util.Map;

/** Jacob's Contest: the next contests and their crops, and how yours is going. Display and alerts only. */
public class JacobContestFeature extends Feature {
    public final Setting.Slider later = add(new Setting.Slider("later", "Later Contests To List", 3, 0, 8, 1));
    public final Setting.Bool everywhere = add(new Setting.Bool("everywhere", "Show Outside The Garden Too", false));
    public final Setting.Bool alert = add(new Setting.Bool("alert", "Alert Before A Contest", true));
    public final Setting.Slider lead = add(new Setting.Slider("lead", "Alert This Many Minutes Before", 2, 1, 15, 1));
    public final Setting.Bool alertEverywhere = add(new Setting.Bool("alert_everywhere", "Alert Outside The Garden Too", false));
    public final Setting.Bool sound = add(new Setting.Bool("sound", "Sound", true));
    private final Setting.Group picks = add(new Setting.Group("crops", "Alert Only For These Crops"));
    private final Map<Crop, Setting.Bool> wanted = new EnumMap<>(Crop.class);
    private final Setting.Group layout = add(new Setting.Group("layout", "Panel Position & Size"));
    public final Setting.Slider x = in(layout, new Setting.Slider("x", "Panel X (%)", 2, 0, 100, 1));
    public final Setting.Slider y = in(layout, new Setting.Slider("y", "Panel Y (%)", 12, 0, 100, 1));
    public final Setting.Slider scale = in(layout, new Setting.Slider("scale", "Panel Size", 1.0, 0.5, 3.0, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Contest Lines (debug)", false));

    public JacobContestFeature() {
        super("jacob_contest", "Jacob's Contest",
                "When the next farming contests are and which crops they have, with an alert before they start. In a contest it shows "
                        + "how many you have, where you end up at this pace, and your best. Open the Calendar to fill in later contests.",
                Category.FARMING);
        for (Crop c : Crop.values())
            wanted.put(c, in(picks, new Setting.Bool("crop_" + c.name().toLowerCase(java.util.Locale.ROOT), c.label, true)));
    }

    private <S extends Setting<?>> S in(Setting.Group g, S s) { s.setGroup(g); return add(s); }

    /** True if you want to hear about a contest with these crops. Unknown crops count as wanted. */
    public boolean wants(JacobContests.Crops c) {
        return c == null || c.crops.stream().anyMatch(this::wants);
    }

    public boolean wants(Crop c) { return wanted.get(c).get(); }
}

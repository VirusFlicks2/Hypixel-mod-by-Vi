package vi.modid.misc;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

/** Settings for the packed tab list. Drawn by client/CompactTabClient. */
public class CompactTabFeature extends Feature {
    public final Setting.Slider size = add(new Setting.Slider("size", "Size (gets smaller by itself if it doesn't fit)", 1, 0.5, 1.5, 0.05));
    public final Setting.Bool players = add(new Setting.Bool("players", "Show Players", true));
    public final Setting.Bool buffs = add(new Setting.Bool("buffs", "Show Effects, Cookie And Upgrades", true));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log The Tab List When You Open It (debug)", false));

    public CompactTabFeature() {
        super("compact_tab", "Compact Tab List",
                "Packs SkyBlock's tab list into short columns: one list of players, then each section, then your effects, "
                        + "cookie and upgrades. Empty space and adverts are left out. Use /widget to pick what Hypixel sends.",
                Category.MISC);
        setEnabled(true);
    }
}

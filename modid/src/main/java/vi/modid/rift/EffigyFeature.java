package vi.modid.rift;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

/**
 * Rift > Blood Effigy Waypoints: marks the six Blood Effigies at Stillgore Château that still have to be broken.
 * The places are from the SkyBlock wiki (December 2026).
 */
public class EffigyFeature extends Feature {
    public final Setting.Bool beam = add(new Setting.Bool("beam", "Beam Above Each Effigy", true));
    public final Setting.Bool distance = add(new Setting.Bool("distance", "Show Distance", true));
    public final Setting.Bool broken = add(new Setting.Bool("broken", "Also Show Broken Ones (Grey)", false));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Effigy Sidebar Line & Blocks (debug)", false));

    public EffigyFeature() {
        super("effigies", "Blood Effigy Waypoints",
                "Shows where the Blood Effigies you still have to break are while you are at Stillgore Château.",
                Category.RIFT);
        setEnabled(true);
    }
}

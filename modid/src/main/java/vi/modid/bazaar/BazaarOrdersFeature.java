package vi.modid.bazaar;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

/** Tells you when a Bazaar order fills or someone beats its price. Display and sound only, never touches an order. */
public class BazaarOrdersFeature extends Feature {
    public final Setting.Bool filled = add(new Setting.Bool("filled", "Alert When An Order Fills", true));
    public final Setting.Bool undercut = add(new Setting.Bool("undercut", "Alert When Undercut Or Outbid", true));
    public final Setting.Bool screen = add(new Setting.Bool("screen", "Big On-Screen Alert", true));
    public final Setting.Bool chat = add(new Setting.Bool("chat", "Chat Message", true));
    public final Setting.Bool sound = add(new Setting.Bool("sound", "Sound", true));
    public final Setting.Bool holdInRuns = add(new Setting.Bool("hold_in_runs", "Wait For Dungeons, Kuudra And Slayer Bosses", true));
    public final Setting.Slider every = add(new Setting.Slider("check_seconds", "Check Prices Every (seconds)", 30, 20, 120, 10));
    public final Setting.Slider again = add(new Setting.Slider("again_min", "Same Order Again After (min)", 5, 0, 60, 1));
    public final Setting.Action preview;
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Bazaar Orders (debug)", false));

    public BazaarOrdersFeature(Runnable onPreview) {
        super("bazaar_orders", "Bazaar Order Alerts",
                "Tells you when your buy order or sell offer fills, and when someone undercuts or outbids it. "
                        + "Open Manage Orders in the Bazaar once so it knows the orders you already have.", Category.ITEMS_PETS);
        preview = add(new Setting.Action("preview", "Try The Alerts", "Show", onPreview));
        setEnabled(true);
    }
}

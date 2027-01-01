package vi.modid.stonks;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

/**
 * Stonks Auction Reminder: tells you before the current Stonks Auction ends (Diaz's Stock Exchange perk), and much
 * louder when you have not bid in it. Display and sound only; it never bids for you.
 */
public class StonksReminderFeature extends Feature {
    public final Setting.Slider first = add(new Setting.Slider("first_min", "First Reminder (min before the end, 0 = off)", 60, 0, 300, 5));
    public final Setting.Slider second = add(new Setting.Slider("second_min", "Second Reminder (min before the end, 0 = off)", 30, 0, 300, 5));
    public final Setting.Bool afterBid = add(new Setting.Bool("after_bid", "Also Remind Me When I Have Bid", true));
    public final Setting.Bool screen = add(new Setting.Bool("screen", "Big On-Screen Alert", true));
    public final Setting.Bool chat = add(new Setting.Bool("chat", "Chat Message", true));
    public final Setting.Bool sound = add(new Setting.Bool("sound", "Sound", true));
    public final Setting.Bool holdInRuns = add(new Setting.Bool("hold_in_runs", "If I Have Bid, Wait Until I Leave Dungeons / Kuudra", true));
    public final Setting.Action preview;
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Stonks Auction (debug)", false));

    public StonksReminderFeature(Runnable onPreview) {
        super("stonks_reminder", "Stonks Auction Reminder",
                "While Diaz's Stock Exchange perk is active: reminds you before the Stonks Auction ends, louder if you have not bid.",
                Category.EVENTS, "Calendar");
        preview = add(new Setting.Action("preview", "Try The \"Not Bid Yet\" Reminder", "Show", onPreview));
        setEnabled(true);
    }
}

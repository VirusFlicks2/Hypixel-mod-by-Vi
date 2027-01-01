package vi.modid.dungeons;

import vi.modid.core.Setting;

/** Spirit Leap / Infinileap menu helper: the fancy menu, or with that off class and alive/dead on each head, plus a party list beside the menu. */
public class LeapHelperFeature extends DungeonFeature {
    public final Setting.Bool fancy = add(new Setting.Bool("fancy", "Fancy Leap Menu", true));
    public final Setting.Bool clickCards = add(new Setting.Bool("click_cards", "Click The Big Cards To Leap (your own risk)", false));
    public final Setting.Bool tooltip = add(new Setting.Bool("tooltip", "Class On Each Head's Tooltip", true));
    public final Setting.Bool panel = add(new Setting.Bool("panel", "Party List Next To The Normal Leap Menu", true));
    public final Setting.Slider x = inLayout(new Setting.Slider("x", "Panel X (%)", 80, 0, 100, 1));
    public final Setting.Slider y = inLayout(new Setting.Slider("y", "Panel Y (%)", 30, 0, 100, 1));
    public final Setting.Slider scale = inLayout(new Setting.Slider("scale", "Panel Size", 1.0, 0.5, 3.0, 0.1));

    public LeapHelperFeature() {
        super("leap_helper", "Spirit Leap Helper (beta)",
                "A new look for the Spirit Leap / Infinileap menu, with a big card per teammate in their class colour. "
                        + "With Fancy Leap Menu off: each teammate's class (and DEAD) on their head, and a party "
                        + "list by class next to the menu so you can find the Mage or Healer fast.", "Party");
    }
}

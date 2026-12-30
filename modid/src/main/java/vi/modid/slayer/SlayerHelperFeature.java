package vi.modid.slayer;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

/**
 * Combat > Slayers > Slayer Boss Helper: says what the boss is doing and what to do about it, for every slayer the
 * Sven T5 Helper doesn't cover. Shows and tells only: it never clicks, moves or swaps anything, and nothing it draws
 * shows through walls. The reading is done by {@code SlayerHelperClient}.
 */
public class SlayerHelperFeature extends Feature {
    public final Setting.Bool onlyMine = add(new Setting.Bool("only_mine", "Only My Own Boss", true));
    public final Setting.Bool panel = add(new Setting.Bool("panel", "Show Panel", true));
    public final Setting.Bool alerts = add(new Setting.Bool("alerts", "Big Alerts On Screen", true));
    public final Setting.Bool sound = add(new Setting.Bool("sound", "Sound With Alerts", true));
    public final Setting.Bool despawn = add(new Setting.Bool("despawn", "Warn 30 Seconds Before The Boss Leaves", true));

    public final Setting.Group zombie = add(new Setting.Group("zombie", "Zombie (Revenant)"));
    public final Setting.Bool boom = in(zombie, new Setting.Bool("boom", "Tier 5: Boom Countdown And 7 Block Circle", true));
    public final Setting.Bool tnt = in(zombie, new Setting.Bool("tnt", "Tier 5: Tell Me When I Stand Where TNT Lands", true));
    public final Setting.Bool enrage = in(zombie, new Setting.Bool("enrage", "Tier 3 And 4: Enrage Countdown", true));

    public final Setting.Group spider = add(new Setting.Group("spider", "Spider (Tarantula)"));
    public final Setting.Bool eggs = in(spider, new Setting.Bool("eggs", "Egg Sacs To Break", true));
    public final Setting.Bool conjoined = in(spider, new Setting.Bool("conjoined", "Tier 5: Second Boss Alert", true));

    public final Setting.Group enderman = add(new Setting.Group("enderman", "Enderman (Voidgloom)"));
    public final Setting.Bool hits = in(enderman, new Setting.Bool("hits", "Hit Shield Hits Left", true));
    public final Setting.Bool glyph = in(enderman, new Setting.Bool("glyph", "Yang Glyph (Beacon) Marker And Countdown", true));
    public final Setting.Bool heads = in(enderman, new Setting.Bool("heads", "Mark Floating Heads", true));
    public final Setting.Bool beams = in(enderman, new Setting.Bool("beams", "Tier 4: Beam Phase Countdown", true));

    public final Setting.Group blaze = add(new Setting.Group("blaze", "Blaze (Inferno)"));
    public final Setting.Bool attunement = in(blaze, new Setting.Bool("attunement", "Which Dagger And Mode To Use", true));
    public final Setting.Bool pillar = in(blaze, new Setting.Bool("pillar", "Fire Pillar Marker And Countdown", true));
    public final Setting.Bool pits = in(blaze, new Setting.Bool("pits", "Fire Pits Alert", true));

    public final Setting.Group vampire = add(new Setting.Group("vampire", "Vampire (Bloodfiend)"));
    public final Setting.Bool stake = in(vampire, new Setting.Bool("stake", "Steak Stake Alert At 20% Health", true));
    public final Setting.Bool claws = in(vampire, new Setting.Bool("claws", "Twinclaws Alert", true));
    public final Setting.Bool mania = in(vampire, new Setting.Bool("mania", "Mania: Am I On Green?", true));
    public final Setting.Bool impel = in(vampire, new Setting.Bool("impel", "Impel: Show What To Do", true));
    public final Setting.Bool spring = in(vampire, new Setting.Bool("spring", "Killer Spring And Blood Ichor Markers", true));

    public final Setting.Group layout = add(new Setting.Group("layout", "Panel Position & Size"));
    public final Setting.Slider x = in(layout, new Setting.Slider("x", "Panel X (%)", 100, 0, 100, 1));
    public final Setting.Slider y = in(layout, new Setting.Slider("y", "Panel Y (%)", 45, 0, 100, 1));
    public final Setting.Slider scale = in(layout, new Setting.Slider("scale", "Panel Size", 1.2, 0.5, 3.0, 0.1));

    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log What Is Around The Boss (debug)", false));

    public SlayerHelperFeature() {
        super("slayer_helper", "Slayer Boss Helper",
                "Tells you what your Zombie, Spider, Enderman, Blaze or Vampire boss is doing and what to do about it. "
                        + "Tier 5 Sven has its own helper.",
                Category.COMBAT, "Slayers");
        setEnabled(true);
    }

    private <S extends Setting<?>> S in(Setting.Group g, S s) { add(s); s.setGroup(g); return s; }
}

package vi.modid.dungeons;

import vi.modid.core.Setting;

/** Blood Camp Timer: when the Watcher moves, and where and when the blood mobs appear. Display only. */
public class BloodCampFeature extends DungeonFeature {
    public final Setting.Bool timer = add(new Setting.Bool("timer", "Timer Until The Watcher Moves", true));
    public final Setting.Bool alert = add(new Setting.Bool("alert", "Alert When It Moves", true));
    public final Setting.Bool inRoom = add(new Setting.Bool("in_room", "Timer And Alert Only In The Blood Room", false));
    public final Setting.Slider seconds = add(new Setting.Slider("seconds", "Watcher Moves After (s)", 20.5, 15, 40, 0.1));
    public final Setting.Bool spots = add(new Setting.Bool("spots", "Mark Where Blood Mobs Appear", true));
    public final Setting.Bool countdown = add(new Setting.Bool("countdown", "Countdown Above Each Spot", true));
    public final Setting.Slider width = add(new Setting.Slider("width", "Line Width", 4, 1, 8, 1));
    public final Setting.Slider x = inLayout(new Setting.Slider("x", "Timer X (%)", 50, 0, 100, 1));
    public final Setting.Slider y = inLayout(new Setting.Slider("y", "Timer Y (%)", 62, 0, 100, 1));
    public final Setting.Slider scale = inLayout(new Setting.Slider("scale", "Timer Size", 2.0, 0.5, 4.0, 0.1));

    public BloodCampFeature() {
        super("blood_camp", "Blood Camp Timer (beta)",
                "Blood room: counts down to when the Watcher starts to move, and marks where each blood mob will appear "
                        + "and when. The marks hide behind blocks.", "Run");
    }
}

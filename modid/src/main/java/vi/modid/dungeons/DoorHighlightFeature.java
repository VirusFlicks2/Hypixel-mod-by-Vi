package vi.modid.dungeons;

import vi.modid.core.Setting;

/** Door Highlight: boxes the locked Wither and Blood doors, green once your party has the key. Display only. */
public class DoorHighlightFeature extends DungeonFeature {
    public final Setting.Bool wither = add(new Setting.Bool("wither", "Wither Doors", true));
    public final Setting.Bool blood = add(new Setting.Bool("blood", "Blood Door", true));
    public final Setting.Bool fill = add(new Setting.Bool("fill", "Fill The Box", true));
    public final Setting.Slider width = add(new Setting.Slider("width", "Line Width", 4, 1, 8, 1));

    public DoorHighlightFeature() {
        super("door_highlight", "Door Highlight (beta)",
                "Puts a box around locked Wither doors and the Blood door: red while your party has no key for it, green "
                        + "once it can be opened. The box goes when the door opens, and hides behind blocks.", "Run");
    }
}

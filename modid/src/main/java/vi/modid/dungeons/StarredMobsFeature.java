package vi.modid.dungeons;

import vi.modid.core.Setting;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Starred Mob Highlight: the mobs that must die before a room counts as cleared (a ✯ in their nametag) and the
 * minibosses get the vanilla glowing outline around the model. Only while in view, never through walls.
 */
public class StarredMobsFeature extends DungeonFeature {
    private static final Map<String, Integer> COLOURS = new LinkedHashMap<>();
    static {
        COLOURS.put("Yellow", 0xFFFF55);
        COLOURS.put("Orange", 0xFFAA00);
        COLOURS.put("Red", 0xFF5555);
        COLOURS.put("Pink", 0xFF55FF);
        COLOURS.put("Purple", 0xC050FF);
        COLOURS.put("Blue", 0x5577FF);
        COLOURS.put("Cyan", 0x55FFFF);
        COLOURS.put("Green", 0x55FF55);
        COLOURS.put("White", 0xFFFFFF);
    }
    private static final List<String> NAMES = List.copyOf(COLOURS.keySet());

    /** Minibosses that look like players. "Diamond Guy" is the name the Angry Archaeologist's player model has. */
    private static final Set<String> MINIBOSSES = Set.of("Lost Adventurer", "Frozen Adventurer", "Angry Archaeologist",
            "Diamond Guy", "Shadow Assassin", "King Midas");

    public final Setting.Choice starred = add(new Setting.Choice("starred", "Starred Mob Color", NAMES, "Yellow"));
    public final Setting.Bool minibosses = add(new Setting.Bool("minibosses", "Highlight Minibosses Too", true));
    public final Setting.Choice miniboss = add(new Setting.Choice("miniboss", "Miniboss Color", NAMES, "Pink"));

    public StarredMobsFeature() {
        super("starred_mobs", "Starred Mob Highlight",
                "Mobs with a star in their name must die before the room is cleared. They glow while you can see them, and "
                        + "so do minibosses, in their own color. Never through walls.", "Run");
        setEnabled(true);
    }

    public static int rgb(Setting.Choice colour) { return COLOURS.get(colour.get()); }

    /** True for a nametag such as "✯ Zombie Soldier 1.2M❤". Item stars are ✪, so they don't count. */
    public static boolean isStarred(String tag) { return tag.indexOf('✯') >= 0; }

    /** True if this is the whole name of a miniboss's player model. Real names have no spaces. */
    public static boolean isMiniboss(String name) { return MINIBOSSES.contains(name); }

    /** True if a nametag is a miniboss's. */
    public static boolean namesMiniboss(String tag) {
        for (String m : MINIBOSSES) if (tag.contains(m)) return true;
        return false;
    }
}

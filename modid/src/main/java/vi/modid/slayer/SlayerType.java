package vi.modid.slayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The six slayers, told apart by the boss name under "Slayer Quest" on the sidebar. Plain Java. */
public enum SlayerType {
    REVENANT("Revenant", "revenant", "atoned horror"),
    TARANTULA("Tarantula", "tarantula", "broodfather", "conjoined brood"),
    SVEN("Sven", "sven"),
    VOIDGLOOM("Voidgloom", "voidgloom"),
    BLOODFIEND("Bloodfiend", "bloodfiend"),
    INFERNO("Inferno", "inferno demonlord");

    public final String label;
    private final String[] words;

    SlayerType(String label, String... words) {
        this.label = label;
        this.words = words;
    }

    /** The slayer of a boss name such as "Revenant Horror IV", or null if it isn't one we know. */
    public static SlayerType of(String boss) {
        String b = boss.toLowerCase(Locale.ROOT);
        for (SlayerType t : values()) for (String w : t.words) if (b.contains(w)) return t;
        return null;
    }

    /** Like {@link #of}, and also by what Hypixel calls the slayer itself: "Zombie Slayer", "Enderman". */
    public static SlayerType named(String text) {
        SlayerType t = of(text);
        if (t != null) return t;
        String s = text.toLowerCase(Locale.ROOT);
        String[] skills = {"zombie", "spider", "wolf", "enderman", "vampire", "blaze"};
        SlayerType[] types = {REVENANT, TARANTULA, SVEN, VOIDGLOOM, BLOODFIEND, INFERNO};
        for (int i = 0; i < skills.length; i++) if (s.contains(skills[i])) return types[i];
        return null;
    }

    static SlayerType byLabel(String label) {
        for (SlayerType t : values()) if (t.label.equals(label)) return t;
        return null;
    }

    static List<String> labels() {
        List<String> out = new ArrayList<>();
        for (SlayerType t : values()) out.add(t.label);
        return out;
    }
}

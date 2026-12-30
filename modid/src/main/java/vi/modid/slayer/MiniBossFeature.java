package vi.modid.slayer;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Combat > Slayers > Mini-Boss Alerts: a big alert when a slayer mini-boss spawns for you (from Hypixel's chat line) and
 * an outline around mini-bosses you can see.
 */
public class MiniBossFeature extends Feature {
    public final Setting.Bool alert = add(new Setting.Bool("alert", "Alert When One Spawns", true));
    public final Setting.Bool onlyBig = add(new Setting.Bool("only_big", "Alert Only For The Stronger Ones", false));
    public final Setting.Bool sound = add(new Setting.Bool("sound", "Sound With The Alert", true));
    public final Setting.Bool outline = add(new Setting.Bool("outline", "Outline Mini-Bosses You Can See", true));
    public final Setting.Bool onlyQuest = add(new Setting.Bool("only_quest", "Outline Only Those Of The Slayer I'm Doing", true));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Mini-Boss Lines (debug)", false));

    /** One kind of mini-boss. big = the stronger of the two its tier can spawn. */
    public record Mini(String name, SlayerType slayer, boolean big) {}

    /** From the SkyBlock wiki's mini-boss list, December 2026. */
    private static final List<Mini> ALL = List.of(
            new Mini("Revenant Sycophant", SlayerType.REVENANT, false), new Mini("Revenant Champion", SlayerType.REVENANT, false),
            new Mini("Deformed Revenant", SlayerType.REVENANT, true), new Mini("Atoned Champion", SlayerType.REVENANT, false),
            new Mini("Atoned Revenant", SlayerType.REVENANT, true),
            new Mini("Tarantula Vermin", SlayerType.TARANTULA, false), new Mini("Tarantula Beast", SlayerType.TARANTULA, false),
            new Mini("Mutant Tarantula", SlayerType.TARANTULA, true), new Mini("Primordial Jockey", SlayerType.TARANTULA, false),
            new Mini("Primordial Viscount", SlayerType.TARANTULA, true),
            new Mini("Pack Enforcer", SlayerType.SVEN, false), new Mini("Sven Follower", SlayerType.SVEN, false),
            new Mini("Sven Alpha", SlayerType.SVEN, true), new Mini("Follower Soul", SlayerType.SVEN, false),
            new Mini("Primal Soul", SlayerType.SVEN, true),
            new Mini("Voidling Devotee", SlayerType.VOIDGLOOM, false), new Mini("Voidling Radical", SlayerType.VOIDGLOOM, false),
            new Mini("Voidcrazed Maniac", SlayerType.VOIDGLOOM, true),
            new Mini("Flare Demon", SlayerType.INFERNO, false), new Mini("Kindleheart Demon", SlayerType.INFERNO, false),
            new Mini("Burningsoul Demon", SlayerType.INFERNO, true));

    /** For a mini-boss that isn't in the list yet: "MINIBOSS! A X has spawned!", "SLAYER MINI-BOSS X has spawned!". */
    private static final Pattern SPAWNED = Pattern.compile("^(?:SLAYER )?MINI-?\\s?BOSS\\W+(?:An? )?(.+?)(?: has)? spawned\\b.*$", Pattern.CASE_INSENSITIVE);

    public MiniBossFeature() {
        super("slayer_minis", "Mini-Boss Alerts",
                "Tells you when a slayer mini-boss spawns and outlines the ones you can see. The stronger ones are gold.",
                Category.COMBAT, "Slayers");
        setEnabled(true);
    }

    /** The mini-boss named in a nametag or chat line, or null. */
    public static Mini in(String text) {
        String low = text.toLowerCase(Locale.ROOT);
        for (Mini m : ALL) if (low.contains(m.name().toLowerCase(Locale.ROOT))) return m;
        return null;
    }

    /** The mini-boss this chat line says has spawned, or null. Lines typed by players don't count. */
    public static Mini spawned(String line) {
        String low = line.toLowerCase(Locale.ROOT);
        if (!low.contains("spawned") || line.matches("^[^!]{0,60}: .*")) return null;
        Mini known = in(line);
        if (known != null) return known;
        Matcher m = SPAWNED.matcher(line);
        return m.matches() ? new Mini(m.group(1), null, false) : null;
    }
}

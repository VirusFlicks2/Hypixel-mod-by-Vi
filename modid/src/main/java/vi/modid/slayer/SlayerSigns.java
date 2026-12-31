package vi.modid.slayer;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the floating texts around a slayer boss mean, and what each boss does at which health. Plain Java.
 * Health steps and times are from the SkyBlock wiki (December 2026). The exact wording of the texts is not confirmed,
 * so they are matched loosely.
 */
public final class SlayerSigns {
    /** Something the boss starts doing once its health falls to this part of its maximum. */
    public record Step(double at, String what) {}

    public enum Attunement {
        ASHEN(0xFFAAAAAA, true), AURIC(0xFFFFD54F, true), SPIRIT(0xFFFFFFFF, false), CRYSTAL(0xFF55FFFF, false);

        public final int color;
        /** True for the Firedust line of daggers, false for the Twilight line. */
        public final boolean firedust;

        Attunement(int color, boolean firedust) { this.color = color; this.firedust = firedust; }

        public String dagger() { return firedust ? "Firedust" : "Twilight"; }
    }

    /** A boss's shield: what it is attuned to and the hits until that changes (0 = not shown). */
    public record Shield(Attunement attunement, int hits) {}

    /** A fire pillar: seconds until it explodes and the hits it still needs. */
    public record Pillar(int seconds, int hits) {}

    private static final Pattern HITS = Pattern.compile("\\b(\\d{1,3})\\s*Hits?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PILLAR = Pattern.compile("(\\d{1,2})s\\s+(\\d)\\s*hits?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SHIELD = Pattern.compile("\\b(ASHEN|SPIRIT|AURIC|CRYSTAL)\\b(?:[^0-9A-Za-z]*(\\d{1,2})(?![\\d:]))?");
    private static final Pattern CLOCK = Pattern.compile("(?<![\\d:])(\\d{1,2}):(\\d\\d)(?![\\d:])");
    private static final Pattern IMPEL = Pattern.compile("\\b(CLICK UP|CLICK DOWN|JUMP|SNEAK)\\b");
    private static final Pattern ROMAN = Pattern.compile("\\b(I|II|III|IV|V)$");
    private static final Pattern ATTUNED = Pattern.compile("attuned?\\b.*?\\b(ashen|spirit|auric|crystal)\\b", Pattern.CASE_INSENSITIVE);
    private static final String[] FIREDUST = {"firedust dagger", "kindlebane dagger", "pyrochaos dagger"};
    private static final String[] TWILIGHT = {"twilight dagger", "mawdredge dagger", "deathripper dagger"};
    private static final List<String> NUMERALS = List.of("I", "II", "III", "IV", "V");

    /** The whole health of a tag that shows both: "9.2M/60M❤". */
    private static final Pattern FULL_HP = Pattern.compile("/([\\d.,]+[kKmMbB]?\\s*[❤\\uE010])");

    private SlayerSigns() {}

    /**
     * Whose boss this line says it is: TRUE = mine, FALSE = someone else's, null = not such a line. Hypixel puts
     * "VirusFlicks' SLAYER BOSS" or "Dave's SLAYER BOSS" on every slayer boss (seen in game, December 2026); other
     * mobs have "Spawned by: Dave".
     */
    public static Boolean owner(String line, String me) {
        String low = line.toLowerCase(Locale.ROOT);
        if (low.contains("spawned by")) return Pattern.compile("(?<!\\w)" + Pattern.quote(me.toLowerCase(Locale.ROOT)) + "(?!\\w)").matcher(low).find();
        int at = low.indexOf(" slayer boss");
        if (at <= 0 || !low.substring(0, at).matches(".*(?:'s|')")) return null;
        String who = low.substring(0, low.lastIndexOf('\'', at));
        return who.substring(who.lastIndexOf(' ') + 1).equals(me.toLowerCase(Locale.ROOT));
    }

    /** The boss's whole health if the tag shows it, else -1. */
    public static double fullHp(String tag) {
        Matcher m = FULL_HP.matcher(tag);
        return m.find() ? SvenT5Tracker.parseHp(m.group(1)) : -1;
    }

    /** Hits left on a Voidgloom's shield, or -1. */
    public static int hits(String tag) {
        Matcher m = HITS.matcher(tag);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    public static Pillar pillar(String tag) {
        Matcher m = PILLAR.matcher(tag);
        return m.find() ? new Pillar(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))) : null;
    }

    public static Shield shield(String tag) {
        Matcher m = SHIELD.matcher(tag);
        if (!m.find()) return null;
        return new Shield(Attunement.valueOf(m.group(1)), m.group(2) == null ? 0 : Integer.parseInt(m.group(2)));
    }

    /** Seconds on the clock over the boss ("02:47"), or -1. */
    public static int clock(String tag) {
        Matcher m = CLOCK.matcher(tag);
        return m.find() ? Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2)) : -1;
    }

    /** What an Impel asks for ("CLICK UP"), or null. */
    public static String impel(String tag) {
        Matcher m = IMPEL.matcher(tag);
        return m.find() ? m.group(1) : null;
    }

    /** The mode in a dagger's description, or null if it isn't there. */
    public static Attunement attuned(String loreLine) {
        Matcher m = ATTUNED.matcher(loreLine);
        return m.find() ? Attunement.valueOf(m.group(1).toUpperCase(Locale.ROOT)) : null;
    }

    /** TRUE for a dagger of the Firedust line, FALSE for the Twilight line, null for anything else. */
    public static Boolean firedustDagger(String itemName) {
        String n = itemName.toLowerCase(Locale.ROOT);
        for (String d : FIREDUST) if (n.contains(d)) return true;
        for (String d : TWILIGHT) if (n.contains(d)) return false;
        return null;
    }

    /** The tier at the end of a quest name ("Revenant Horror IV"), or 0. */
    public static int tier(String quest) {
        Matcher m = ROMAN.matcher(quest.trim());
        return m.find() ? NUMERALS.indexOf(m.group(1)) + 1 : 0;
    }

    /** The tier a boss with this much health must at least be. */
    public static int tierByHealth(SlayerType type, double maxHp) {
        double[] hp = switch (type) {
            case REVENANT -> new double[]{500, 20e3, 400e3, 1.5e6, 10e6};
            case TARANTULA -> new double[]{750, 30e3, 900e3, 2.4e6, 10e6};
            case VOIDGLOOM -> new double[]{300e3, 12e6, 50e6, 210e6};
            case INFERNO -> new double[]{2.5e6, 10e6, 45e6, 150e6};
            case BLOODFIEND -> new double[]{625, 1100, 1800, 2400, 3000};
            case SVEN -> new double[0];
        };
        int tier = 1;
        for (int i = 0; i < hp.length; i++) if (maxHp >= hp[i] * 0.9) tier = i + 1;
        return tier;
    }

    /** What happens at which health, highest first. */
    public static List<Step> steps(SlayerType type, int tier) {
        double third = 1 / 3.0, twoThirds = 2 / 3.0;
        return switch (type) {
            case REVENANT -> tier < 5 ? List.of() : List.of(new Step(third, "Faster TNT"));
            case TARANTULA -> tier < 3 ? List.of() : List.of(new Step(twoThirds, "Egg sacs"), new Step(third, "Egg sacs"));
            case VOIDGLOOM -> switch (tier) {
                case 1 -> List.of(new Step(twoThirds, "Hit shield"), new Step(third, "Hit shield"));
                case 2 -> List.of(new Step(twoThirds, "Hit shield"), new Step(0.5, "Glyphs"), new Step(third, "Hit shield"));
                case 3 -> List.of(new Step(twoThirds, "Shield, glyphs"), new Step(third, "Shield, heads"));
                default -> List.of(new Step(5 / 6.0, "Beams"), new Step(twoThirds, "Shield, glyphs"), new Step(0.5, "Beams"),
                        new Step(third, "Shield, heads"), new Step(1 / 6.0, "Beams"));
            };
            case INFERNO -> tier < 3 ? List.of(new Step(0.5, "Demons"))
                    : List.of(new Step(twoThirds, "Demons"), new Step(third, "Demons, pits"));
            case BLOODFIEND -> switch (tier) {
                case 1 -> List.of(new Step(0.5, "Mania"), new Step(0.2, "Steak Stake"));
                case 2 -> List.of(new Step(0.6, "Mania"), new Step(0.2, "Steak Stake"));
                case 3, 4 -> List.of(new Step(0.75, "Mania"), new Step(0.4, "Mania"), new Step(0.2, "Steak Stake"));
                default -> List.of(new Step(0.8, "Mania"), new Step(0.6, "Mania"), new Step(0.4, "Mania"), new Step(0.2, "Steak Stake"));
            };
            case SVEN -> List.of();
        };
    }

    /** The next step still to come at this health, or null. */
    public static Step next(SlayerType type, int tier, double health) {
        for (Step s : steps(type, tier)) if (health > s.at() + 0.01) return s;
        return null;
    }
}

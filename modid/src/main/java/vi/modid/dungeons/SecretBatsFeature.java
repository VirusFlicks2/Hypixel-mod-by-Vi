package vi.modid.dungeons;

import vi.modid.core.Setting;

import java.util.regex.Pattern;

/** Secret Bats: a beacon where a room's secret bat spawns, and a glow on the bat itself. Both only while in view. */
public class SecretBatsFeature extends DungeonFeature {
    private static final Pattern BAT = Pattern.compile("(?i)\\bbat\\b");
    private static final Pattern STAND = Pattern.compile("(?i)^(?:t\\s?\\d+|\\d+\\s?t)\\b");

    public final Setting.Bool beacon = add(new Setting.Bool("beacon", "Beacon Where The Bat Spawns", true));
    public final Setting.Bool glow = add(new Setting.Bool("glow", "Bat Glows While In View", true));

    public SecretBatsFeature() {
        super("secret_bats", "Secret Bats",
                "Marks where a secret bat spawns in the room you are in, and makes the bat glow. Never through walls. The spots come "
                        + "from your dungeon waypoints, so only rooms with a bat in them have a beacon. The glow works in every room.", "Run");
        setEnabled(true);
    }

    /** True if this waypoint is where a bat is, not where to stand or what to break to hit one. */
    public static boolean isBat(OdinWaypoint w) {
        String t = w.title();
        return t != null && BAT.matcher(t).find() && (w.secret() || !STAND.matcher(t).find() && !t.toLowerCase(java.util.Locale.ROOT).contains("break"));
    }

    /**
     * True for the health secret bats have: 100, or more in steps of 100 when a mayor or Master Mode raises it. Ordinary bats
     * and the ones a Spirit Sceptre shoots have less.
     */
    public static boolean isSecretHealth(float max) { return max >= 100 && max <= 800 && max % 100 == 0; }
}

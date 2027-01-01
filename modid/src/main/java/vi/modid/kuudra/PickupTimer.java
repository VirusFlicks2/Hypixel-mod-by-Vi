/*
 * Timing from IQ Addons (github.com/pehenrii/IQ), features/kuudra/waypoints/PearlWaypointFeature.java, Apache License
 * 2.0. Changed for Mod by Vi: a small class of its own, on the server's clock.
 */
package vi.modid.kuudra;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Follows the "[||||||] 41%" title while you pull a crate up, to say when to throw the pearl. Plain Java. */
final class PickupTimer {
    private static final Pattern TITLE = Pattern.compile("^\\[[|\\s]+]\\s*(\\d{1,3})%$");
    /** The title moves in 17 steps: 5, 11, 17 and so on, then 100. */
    private static final int STEPS = 17;
    private static final long LOST_MS = 750;
    /** Ticks a pick up takes: by tier (Basic, Hot, Burning, Fiery and up), then by Kuudra talisman (none, 1, 2, 3). */
    private static final int[][] TICKS = {{60, 55, 50, 45}, {80, 75, 65, 60}, {100, 90, 80, 70}, {120, 110, 100, 85}};
    /** The pearl to your next crate should land a little after the pick up. */
    static final int DOUBLE_LATER = 10;

    private long started = -1, seen = -1;
    private int step = -1;

    /** The percentage in a title, -1 if it is another title. */
    static int percent(String title) {
        Matcher m = TITLE.matcher(title.trim());
        return m.matches() ? Integer.parseInt(m.group(1)) : -1;
    }

    static int ticks(String tier, int talisman) {
        int row = switch (tier) { case "Basic" -> 0; case "Hot" -> 1; case "Burning" -> 2; default -> 3; };
        return TICKS[row][Math.max(0, Math.min(3, talisman))];
    }

    void reset() {
        started = seen = -1;
        step = -1;
    }

    /** A new percentage. ticks: how long this pick up takes. */
    void percent(int percent, int ticks, long now) {
        if (!picking(now)) reset();
        seen = now;
        int s = percent <= 0 ? -1 : percent >= 100 ? STEPS - 1 : Math.min(STEPS - 2, percent / 6);
        if (percent <= 0) started = now;
        else if (started < 0 || s != step) started = now - Math.round(ticks * 50.0 * (s + 1) / STEPS);
        step = s;
    }

    boolean picking(long now) { return seen >= 0 && now - seen <= LOST_MS; }

    /** Milliseconds until the throw, 0 or less = now. flight: ticks the pearl flies. */
    long untilThrow(int ticks, double flight, int pingMs, long now) {
        return Math.round((ticks - flight) * 50) - pingMs - (now - started);
    }

    static String text(long ms) { return ms <= 0 ? "THROW" : String.format(Locale.ROOT, "%.2fs", ms / 1000.0); }
}

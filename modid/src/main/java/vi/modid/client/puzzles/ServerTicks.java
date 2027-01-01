package vi.modid.client.puzzles;

/** Counts the server's own ticks, so a countdown stays right when the server lags. Hypixel sends one ping each tick. */
public final class ServerTicks {
    private ServerTicks() {}

    private static final int NO_PINGS = 20, LATE_MS = 150;

    private static long now;
    private static int sincePing = NO_PINGS;
    private static long clock, clockAt, pingAt;

    public static long now() { return now; }

    /** From ServerPingMixin. */
    public static void ping(int id) {
        if (id == 0) return; // not one of the every-tick ones
        now++;
        sincePing = 0;
        millis();
        pingAt = System.currentTimeMillis();
    }

    /** A clock that stands still while the server does, for countdowns finer than a tick. Only differences mean something. */
    public static long millis() {
        long t = System.currentTimeMillis();
        // one late ping is normal; without any at all (single player) it just runs
        long until = sincePing >= NO_PINGS ? t : Math.max(clockAt, Math.min(t, pingAt + LATE_MS));
        if (clockAt > 0) clock += Math.max(0, until - clockAt);
        clockAt = t;
        return clock;
    }

    /** Every game tick. Without pings (single player) those count instead. */
    static void clientTick() { if (sincePing < NO_PINGS) sincePing++; else now++; }
}

package vi.modid.client.puzzles;

/** Counts the server's own ticks, so a countdown stays right when the server lags. Hypixel sends one ping each tick. */
public final class ServerTicks {
    private ServerTicks() {}

    private static final int NO_PINGS = 20;

    private static long now;
    private static int sincePing = NO_PINGS;

    public static long now() { return now; }

    /** From ServerPingMixin. */
    public static void ping(int id) {
        if (id == 0) return; // not one of the every-tick ones
        now++;
        sincePing = 0;
    }

    /** Every game tick. Without pings (single player) those count instead. */
    static void clientTick() { if (sincePing < NO_PINGS) sincePing++; else now++; }
}

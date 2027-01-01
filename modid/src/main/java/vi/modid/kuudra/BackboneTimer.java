/*
 * Timings and the "behind it" check from IQ Addons (github.com/pehenrii/IQ), BackboneAlertFeature.java and
 * BackboneAlertManager.java, Apache License 2.0. Changed for Mod by Vi: runs on a tick number, without Minecraft types.
 */
package vi.modid.kuudra;

/** Counts from a Bonemerang throw to the moment it hits Kuudra's back. All times are server ticks. Plain Java. */
final class BackboneTimer {
    private static final int FLIGHT = 22, HEAD_START = 2, AGAIN_AFTER = 32, SHOW = 20;

    private long thrown = -1, due = -1, hitAt = -1, readyAt = Long.MIN_VALUE;

    void reset() {
        thrown = due = hitAt = -1;
        readyAt = Long.MIN_VALUE;
    }

    /** You threw it. early: how many ticks sooner to say it. False if the last one is not back yet. */
    boolean thrown(long now, int early) {
        if (now < readyAt) return false;
        readyAt = now + AGAIN_AFTER;
        thrown = now;
        due = now + Math.max(1, FLIGHT - HEAD_START - early);
        hitAt = -1;
        return true;
    }

    boolean flying() { return due >= 0; }

    /** True once per throw, at the moment to pull. */
    boolean tick(long now) { return due >= 0 && now >= due && hit(now); }

    /** The bone was seen behind its target, so it is now. False if this throw was already called. */
    boolean hit(long now) {
        if (due < 0) return false;
        due = -1;
        hitAt = now;
        return true;
    }

    /** True for a second after the hit. */
    boolean pull(long now) { return hitAt >= 0 && now - hitAt < SHOW; }

    /** How far the throw is, 0 to 1. */
    double progress(long now) { return due < 0 ? 0 : Math.max(0, Math.min(1, (now - thrown) / (double) (due - thrown))); }

    /** Is the bone close to this mob and behind it? dx, dy, dz: bone minus the mob's feet; look: where the mob faces. */
    static boolean behind(double dx, double dy, double dz, double lookX, double lookZ, double width) {
        double reach = 0.6 + width / 2, flat = Math.hypot(dx, dz), look = Math.hypot(lookX, lookZ);
        if (dx * dx + dy * dy + dz * dz > reach * reach || flat < 0.01 || look < 0.01) return false;
        return (dx * lookX + dz * lookZ) / (flat * look) < -0.35;
    }
}

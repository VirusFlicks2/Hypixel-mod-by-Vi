/*
 * Adapted from IQ Addons (github.com/pehenrii/IQ), utils/pearl/FlatLandingAim.java and FlatPearlSolver.java, Apache
 * License 2.0. Changed for Mod by Vi: one class without Minecraft types, no caching, no block checks along the way.
 */
package vi.modid.kuudra;

/**
 * Where to look to land an ender pearl on a spot. A pearl starts just under your eyes at 1.5 blocks a tick, and every
 * tick it moves, slows down by 1% and falls a little faster. Plain Java.
 */
final class PearlAim {
    private static final double SPEED = 1.5, DRAG = 0.99F, GRAVITY = 0.03F;
    private static final double STAND_EYE = 1.62, SNEAK_EYE = 1.27, BELOW_EYE = 0.1F, TO_THE_SIDE = 0.16F;
    private static final int MAX_TICKS = 300;
    /** The game throws every pearl slightly off, by this much. */
    private static final double SPREAD = 0.0075F, PITCH_SPREAD = Math.toDegrees(SPREAD);
    private static final double PITCH_STEP = 0.04, PITCH_SPAN = 1.5, SIGMAS = 2.5;
    private static final double[] SPEEDS = sigmas(5), SPEED_WEIGHT = weights(SPEEDS);
    private static final double[] SIDES = sigmas(9), SIDE_WEIGHT = weights(SIDES);

    /** A direction to look in (length 1) and how many ticks the pearl flies. */
    record Aim(double x, double y, double z, double ticks) {}

    private record Landing(double x, double z, double ticks) {}

    private PearlAim() {}

    /** The low throw: the look with the best chance to land on the 2x2 blocks around the target. null if out of reach. */
    static Aim low(double fx, double fy, double fz, double tx, double ty, double tz, boolean sneaking) {
        double up = (sneaking ? SNEAK_EYE : STAND_EYE) - BELOW_EYE;
        Aim exact = solve(fx, fy + up, fz, tx, ty, tz, false);
        double rx = tx - fx, rz = tz - fz, range = Math.hypot(rx, rz);
        if (exact == null || range < 1e-6) return null;
        double sideX = -rz / range, sideZ = rx / range;
        double yaw = Math.atan2(-exact.x, exact.z), middle = Math.toDegrees(Math.asin(-exact.y));
        int noise = (int) Math.ceil(SIGMAS * PITCH_SPREAD / PITCH_STEP);
        int half = (int) Math.round(PITCH_SPAN / PITCH_STEP) + noise;
        double first = middle - half * PITCH_STEP;

        double[] chance = new double[2 * half + 1];
        for (int i = 0; i < chance.length; i++) {
            for (int s = 0; s < SPEEDS.length; s++) {
                Landing l = fly(fx, fy + up, fz, yaw, first + i * PITCH_STEP, ty, SPEED * (1 + SPEEDS[s] * SPREAD));
                if (l == null) continue;
                double wide = SPREAD * SPEED * (1 - Math.pow(DRAG, Math.floor(l.ticks))) / (1 - DRAG), hit = 0;
                for (int k = 0; k < SIDES.length; k++) {
                    double shift = SIDES[k] * wide;
                    if (onPile(l.x + sideX * shift, tx) && onPile(l.z + sideZ * shift, tz)) hit += SIDE_WEIGHT[k];
                }
                chance[i] += SPEED_WEIGHT[s] * hit;
            }
        }
        double[] offsets = new double[2 * noise + 1];
        for (int k = -noise; k <= noise; k++) offsets[k + noise] = k * PITCH_STEP / PITCH_SPREAD;
        double[] weight = weights(offsets);
        double best = 1e-9;
        int at = -1;
        for (int c = noise; c < chance.length - noise; c++) {
            double sum = 0;
            for (int k = -noise; k <= noise; k++) sum += weight[k + noise] * chance[c + k];
            if (sum > best + 1e-9 || at >= 0 && Math.abs(sum - best) <= 1e-9 && Math.abs(c - half) < Math.abs(at - half)) {
                best = Math.max(best, sum);
                at = c;
            }
        }
        if (at < 0) return null;
        double pitch = first + at * PITCH_STEP;
        Landing l = fly(fx, fy + up, fz, yaw, pitch, ty, SPEED);
        if (l == null) return null;
        double p = Math.toRadians(pitch);
        return new Aim(-Math.sin(yaw) * Math.cos(p), -Math.sin(p), Math.cos(yaw) * Math.cos(p), l.ticks);
    }

    /** What to show: the low throw or the high one over everything; if the spot is out of reach, the closest try. */
    static Aim show(double fx, double fy, double fz, double tx, double ty, double tz, boolean high, boolean sneaking) {
        Aim aim = high ? null : low(fx, fy, fz, tx, ty, tz, sneaking);
        if (aim == null) aim = solve(fx, fy + 1.5, fz, tx, ty, tz, high);
        return aim != null ? aim : closest(fx, fy + 1.5, fz, tx, ty, tz, high);
    }

    /** A pearl lands where it was at the start of the tick in which it hits, and the pile is 2x2 blocks. */
    private static boolean onPile(double at, double target) {
        return Math.abs(Math.floor(at) + 0.5 - target) <= 0.5 + 1e-9;
    }

    private static Landing fly(double x, double y, double z, double yaw, double pitchDegrees, double floor, double speed) {
        double pitch = Math.toRadians(pitchDegrees);
        x -= Math.cos(yaw) * TO_THE_SIDE;
        z -= Math.sin(yaw) * TO_THE_SIDE;
        double vx = -Math.sin(yaw) * Math.cos(pitch) * speed, vy = -Math.sin(pitch) * speed, vz = Math.cos(yaw) * Math.cos(pitch) * speed;
        for (int t = 0; t < MAX_TICKS; t++) {
            double next = y + vy;
            if (y >= floor && next < floor) return new Landing(x, z, t + (y - floor) / (y - next));
            x += vx;
            y = next;
            z += vz;
            vx *= DRAG;
            vy = vy * DRAG - GRAVITY;
            vz *= DRAG;
        }
        return null;
    }

    /** The exact low or high throw from a point to a point, null if out of reach. */
    static Aim solve(double ox, double oy, double oz, double tx, double ty, double tz, boolean high) {
        double dx = tx - ox, dz = tz - oz, dy = ty - oy, far = Math.hypot(dx, dz);
        if (!Double.isFinite(far) || far < 1e-6 || !Double.isFinite(dy)) return null;
        double slowed = 0, power = 1, fallen = 0, falling = 0;
        for (int n = 0; n < 240; n++) {
            // the target lies somewhere on this tick's step: solve for how far along it, at exactly the pearl's speed
            double up = dy + fallen;
            double a = falling * falling - SPEED * SPEED * power * power;
            double b = 2 * (up * falling - SPEED * SPEED * slowed * power);
            double c = far * far + up * up - SPEED * SPEED * slowed * slowed;
            double d = b * b - 4 * a * c;
            if (d >= 0) {
                double q = -0.5 * (b + Math.copySign(Math.sqrt(d), b));
                boolean line = Math.abs(a) < 1e-12;
                double one = line ? -c / b : q / a, two = !line && q != 0 ? c / q : Double.NaN;
                if (two < one) { double swap = one; one = two; two = swap; }
                for (double part : new double[]{one, two}) {
                    if (!Double.isFinite(part) || part < -1e-9 || part > 1 + 1e-9) continue;
                    part = Math.max(0, Math.min(1, part));
                    double factor = slowed + part * power;
                    if (factor <= 0) continue;
                    double flat = far / factor, vy = (up + part * falling) / factor;
                    if (vy > flat != high) continue;
                    return new Aim(dx / far * flat / SPEED, vy / SPEED, dz / far * flat / SPEED, n + part);
                }
            }
            slowed += power;
            fallen += falling;
            power *= DRAG;
            falling = falling * DRAG + GRAVITY;
        }
        return null;
    }

    private static Aim closest(double ox, double oy, double oz, double tx, double ty, double tz, boolean high) {
        double dx = tx - ox, dz = tz - oz, dy = ty - oy, far = Math.hypot(dx, dz);
        if (!Double.isFinite(far) || far < 1e-6) return null;
        double slowed = 0, power = 1, fallen = 0, falling = 0, error = Double.MAX_VALUE;
        Aim best = null;
        for (int t = 1; t <= 240; t++) {
            slowed += power;
            fallen += falling;
            power *= DRAG;
            falling = falling * DRAG + GRAVITY;
            double flat = far / slowed, vy = (dy + fallen) / slowed;
            if (vy > flat != high) continue;
            double speed = Math.hypot(flat, vy), off = Math.abs(speed - SPEED);
            if (off >= error) continue;
            error = off;
            best = new Aim(dx / far * flat / speed, vy / speed, dz / far * flat / speed, t);
        }
        return best;
    }

    private static double[] sigmas(int points) {
        double[] out = new double[points];
        for (int i = 0; i < points; i++) out[i] = -SIGMAS + 2 * SIGMAS * i / (points - 1);
        return out;
    }

    private static double[] weights(double[] sigmas) {
        double[] out = new double[sigmas.length];
        double sum = 0;
        for (int i = 0; i < out.length; i++) sum += out[i] = Math.exp(-0.5 * sigmas[i] * sigmas[i]);
        for (int i = 0; i < out.length; i++) out[i] /= sum;
        return out;
    }
}

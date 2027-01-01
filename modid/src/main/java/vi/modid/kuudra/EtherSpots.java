/*
 * Positions and the landing maths from IQ Addons (github.com/pehenrii/IQ), new_etherwarp_waypoints.json,
 * EtherwarpWaypointsFeature.java and utils/pearl/PearlServerLanding.java, Apache License 2.0. Changed for Mod by Vi:
 * one class without Minecraft types, and only a pearl that really lands on your pile counts.
 */
package vi.modid.kuudra;

import java.util.List;

import static vi.modid.kuudra.SupplyLogic.Spot.*;

/** Where to Etherwarp to from the pile your first pearl lands on, and where that pearl puts you. Plain Java. */
final class EtherSpots {
    /** Your eyes while you sneak, which you do to Etherwarp. */
    static final double SNEAK_EYE = 1.27;
    private static final double DRAG = 0.99F, GRAVITY = 0.03F, HALF_WIDTH = 0.3, GROUND = 24;

    /** The block to warp onto. crate: the next crate it is for. */
    record Target(String label, SupplyLogic.Spot crate, int x, int y, int z) {}

    /** Where you throw from, and the square around the pile the pearl has to land in. */
    record Area(SupplyLogic.Spot spot, double x1, double z1, double x2, double z2, double landX, double landZ, List<Target> targets) {
        boolean has(double x, double z) { return x >= x1 && x <= x2 && z >= z1 && z <= z2; }
        boolean onPile(double x, double z) { return Math.abs(x - landX) <= 2.5 && Math.abs(z - landZ) <= 2.5; }
    }

    /** The first solid thing between two points as {x, y, z}, or null. */
    interface World { double[] hit(double x, double y, double z, double toX, double toY, double toZ); }

    private static final Target CANNON = new Target("X Cannon", X_CANNON, -130, 78, -115), COAL = new Target("X Coal", X_CANNON, -135, 78, -128),
            SQ = new Target("Square", SQUARE, -140, 78, -91), BORDER = new Target("Shop Border", SHOP, -71, 78, -135),
            SAFE = new Target("Shop Safe", SHOP, -88, 78, -128);

    static final List<Area> AREAS = List.of(
            new Area(X, -139.5, -143.5, -130.5, -134.5, -106, -113, List.of(CANNON, SQ, COAL)),
            new Area(EQUALS, -74.5, -94.5, -59.5, -81.5, -106, -99, List.of(SQ, CANNON, BORDER, SAFE)),
            new Area(TRIANGLE, -76.5, -127.5, -63.5, -115.5, -94, -106, List.of(SQ, CANNON, BORDER, SAFE)),
            new Area(SLASH, -122.5, -83.5, -104.5, -64.5, -98, -99, List.of(SQ, CANNON)));

    private EtherSpots() {}

    static Area at(double x, double z) {
        for (Area a : AREAS) if (a.has(x, z)) return a;
        return null;
    }

    /**
     * Back to the throw: your game moved the pearl this many ticks, falling first and moving after. Hypixel moves first and
     * lets it fall after, so the way from there has to start at the throw. {x, y, z, vx, vy, vz}
     */
    static double[] thrown(double x, double y, double z, double vx, double vy, double vz, int ticks) {
        for (int t = 0; t < ticks; t++) {
            x -= vx; y -= vy; z -= vz;
            vx /= DRAG; vy = vy / DRAG + GRAVITY; vz /= DRAG;
        }
        return new double[]{x, y, z, vx, vy, vz};
    }

    /** Where a pearl with this place and speed puts you, or null if it hits nothing. */
    static double[] landing(World world, double x, double y, double z, double vx, double vy, double vz) {
        if (vx * vx + vy * vy + vz * vz < 1e-10) return null;
        for (int t = 0; t < 90; t++) {
            if (world.hit(x, y, z, x + vx, y + vy, z + vz) != null) {
                // Hypixel puts you in the middle of the block the pearl was in just before it hit, and you drop to the floor
                double mx = Math.floor(x) + 0.5, mz = Math.floor(z) + 0.5, floor = Double.NEGATIVE_INFINITY;
                for (double[] o : new double[][]{{0, 0}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
                    double cx = mx + o[0] * HALF_WIDTH, cz = mz + o[1] * HALF_WIDTH;
                    double[] ground = world.hit(cx, y, cz, cx, y - GROUND, cz);
                    if (ground != null) floor = Math.max(floor, ground[1]);
                }
                return new double[]{mx, Double.isInfinite(floor) ? y : floor, mz};
            }
            x += vx; y += vy; z += vz;
            vx *= DRAG; vy = vy * DRAG - GRAVITY; vz *= DRAG;
        }
        return null;
    }
}

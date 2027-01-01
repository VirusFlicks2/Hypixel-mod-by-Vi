/*
 * Positions from IQ Addons (github.com/pehenrii/IQ), config/preset/BuiltInPearlWaypoints.java, Apache License 2.0.
 * Changed for Mod by Vi: the two Square labels name the pile the pearl lands on.
 */
package vi.modid.kuudra;

import java.util.ArrayList;
import java.util.List;

import static vi.modid.kuudra.SupplyLogic.Spot.*;

/** Which pearls can be thrown from where, and the blocks that are good to stand on while you do. Plain Java. */
final class PearlSpots {
    /** LOW flies under everything, HIGH goes over it, DOUBLE is the high one to your next crate. */
    enum Kind { LOW, HIGH, DOUBLE }

    /** One throw. onlyIf: shown only while this crate is the missing one (if one is missing); notIf: hidden then. */
    record Throw(String label, Kind kind, double x, double y, double z, SupplyLogic.Spot onlyIf, SupplyLogic.Spot notIf) {
        boolean shown(SupplyLogic.Spot missing) {
            if (missing == null) return true;
            return notIf != missing && (onlyIf == null || onlyIf == missing);
        }
    }

    record Block(int x, int y, int z) {}

    record Area(String name, int x1, int z1, int x2, int z2, List<Throw> throwing, List<Block> stand) {
        boolean has(double x, double z) { return x >= x1 && x <= x2 && z >= z1 && z <= z2; }
    }

    private static Throw low(SupplyLogic.Spot pile, SupplyLogic.Spot onlyIf) {
        return new Throw(pile.label, Kind.LOW, pile.pileX, 79, pile.pileZ, onlyIf, null);
    }
    private static Throw high(SupplyLogic.Spot pile) {
        return new Throw(pile.label + " (high)", Kind.HIGH, pile.pileX, 79, pile.pileZ, null, null);
    }
    private static Throw twice(SupplyLogic.Spot crate, double x, double y, double z, SupplyLogic.Spot notIf) {
        return new Throw("To " + crate.label, Kind.DOUBLE, x, y, z, null, notIf);
    }
    private static Throw toCannon(SupplyLogic.Spot notIf) { return twice(X_CANNON, -129.5, 79, -113.5, notIf); }
    private static Throw toSquare(SupplyLogic.Spot notIf) { return twice(SQUARE, -140.5, 77, -87, notIf); }
    private static Throw toShop() { return twice(SHOP, -73.5, 79, -133, null); }

    static final List<Area> AREAS = List.of(
            new Area("X", -150, -153, -124, -133, List.of(low(X, null), toSquare(null)), List.of(new Block(-135, 77, -139))),
            new Area("X Cannon", -150, -133, -124, -103, List.of(low(X_CANNON, null), high(X_CANNON)),
                    List.of(new Block(-131, 78, -115), new Block(-135, 78, -129))),
            // Square has no pile of its own: its crate goes to whichever pile is missing one
            new Area("Square", -150, -94, -124, -78, List.of(low(X, X), low(X_CANNON, X_CANNON), low(EQUALS, EQUALS),
                    low(SLASH, SLASH), low(TRIANGLE, TRIANGLE), low(SHOP, SHOP)),
                    List.of(new Block(-141, 78, -91), new Block(-142, 77, -87))),
            new Area("Slash", -124, -92, -105, -62, List.of(low(SLASH, null), toCannon(X_CANNON), toSquare(SQUARE)),
                    List.of(new Block(-114, 77, -69))),
            new Area("Equals", -84, -105, -54, -62, List.of(low(EQUALS, null), toShop()), List.of(new Block(-66, 76, -87))),
            new Area("Triangle", -78, -126, -54, -105, List.of(low(TRIANGLE, null), toShop()), List.of(new Block(-68, 77, -123))),
            new Area("Shop", -96, -153, -54, -126, List.of(low(SHOP, null), high(SHOP)),
                    List.of(new Block(-86, 78, -129), new Block(-71, 79, -135))));

    private PearlSpots() {}

    /** The area you are in. Two overlap at the edge, so the one you were in is kept until you leave it. */
    static Area at(double x, double z, Area before) {
        if (before != null && before.has(x, z)) return before;
        for (Area a : AREAS) if (a.has(x, z)) return a;
        return null;
    }

    static List<Block> allStand() {
        List<Block> out = new ArrayList<>();
        for (Area a : AREAS) out.addAll(a.stand);
        return out;
    }
}

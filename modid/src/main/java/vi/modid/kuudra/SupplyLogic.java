/*
 * Positions and the "which crate next" table from IQ Addons (github.com/pehenrii/IQ), model/spot and
 * features/kuudra/alerts/CratePriorityFeature.java, Apache License 2.0. Changed for Mod by Vi: nothing is sent to party
 * chat, and the missing crate is also worked out when all six crates are in view.
 */
package vi.modid.kuudra;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The supplies part of a run: the seven crate spots, the six piles, and which crate is missing. Plain Java. */
final class SupplyLogic {
    /** A crate spot. pile: the middle of its 2x2 pile; crate: about where its crate comes up; stand: where you wait for it. */
    enum Spot {
        X("X", -106, -113, -142.5, -151, -134.5, -138.5),
        X_CANNON("X Cannon", -110, -106, -143, -125, -130.5, -114.5),
        SQUARE("Square", 0, 0, -143, -80, -140.5, -90.5),
        SLASH("Slash", -98, -99, -113.5, -68.5, -113.5, -68.5),
        EQUALS("Equals", -106, -99, -65.5, -87.5, -65.5, -87.5),
        TRIANGLE("Triangle", -94, -106, -67.5, -122.5, -67.5, -122.5),
        SHOP("Shop", -98, -113, -81, -143, -85.5, -128.5);

        final String label;
        final int pileX, pileZ;
        final double crateX, crateZ, standX, standZ;

        Spot(String label, int pileX, int pileZ, double crateX, double crateZ, double standX, double standZ) {
            this.label = label;
            this.pileX = pileX; this.pileZ = pileZ;
            this.crateX = crateX; this.crateZ = crateZ;
            this.standX = standX; this.standZ = standZ;
        }

        /** Square's crate has no pile of its own, it fills the one whose crate is missing. */
        boolean hasPile() { return this != SQUARE; }
    }

    static final double PILE_Y = 78.4, PLACE_RADIUS = 2, CRATE_Y = 75;
    private static final double NEAR = 18, STAND_NEAR = 15;
    /** Only these four are where a player waits for the first crate. */
    private static final List<Spot> FIRST = List.of(Spot.X, Spot.SLASH, Spot.EQUALS, Spot.TRIANGLE);
    private static final Map<String, Spot> NAMES = Map.ofEntries(
            Map.entry("triangle", Spot.TRIANGLE), Map.entry("tri", Spot.TRIANGLE), Map.entry("x", Spot.X),
            Map.entry("xc", Spot.X_CANNON), Map.entry("xcannon", Spot.X_CANNON), Map.entry("x cannon", Spot.X_CANNON),
            Map.entry("equals", Spot.EQUALS), Map.entry("eq", Spot.EQUALS), Map.entry("slash", Spot.SLASH),
            Map.entry("shop", Spot.SHOP), Map.entry("square", Spot.SQUARE));
    private static final Pattern PARTY = Pattern.compile("^Party > (?:\\[[^]]+] ?)?\\w{1,16}(?: \\S)?: (.+)$");
    private static final Pattern MISSING = Pattern.compile("\\b(?:no|missing) (x cannon|xcannon|xc|x|triangle|tri|equals|eq|slash|shop|square)\\b");

    /** One crate: where it floats (its corner) and the giant under it that carries it. */
    record Crate(double x, double z, int id) {}

    private Spot mine, missing;
    private final Set<Spot> full = EnumSet.noneOf(Spot.class);
    private long cratesSince;
    private boolean checked;

    void reset() {
        mine = missing = null;
        full.clear();
        cratesSince = 0;
        checked = false;
    }

    /** The spot you started at, or null. */
    Spot mine() { return mine; }
    /** The one without a crate, or null while not known. */
    Spot missing() { return missing; }
    boolean isFull(Spot pile) { return full.contains(pile); }

    /** The giant holds the crate out to its side. */
    static Crate crate(double giantX, double giantZ, float giantYaw, int id) {
        double a = Math.toRadians(giantYaw + 130);
        return new Crate(giantX + 3.7 * Math.cos(a), giantZ + 3.7 * Math.sin(a), id);
    }

    /** Where you are while the run starts: that decides which first crate is yours. */
    void standing(double x, double z) {
        for (Spot s : FIRST) if (Math.hypot(x - s.crateX, z - s.crateZ) < (s == Spot.X ? 30 : STAND_NEAR)) mine = s;
    }

    /** Call with every crate in view. True when this found out which one is missing. */
    boolean crates(List<Crate> seen, long now) {
        if (missing != null || checked || seen.isEmpty()) return false;
        if (cratesSince == 0) cratesSince = now;
        if (now - cratesSince < 500) return false; // they do not all appear in the same tick
        // later on crates have been taken, so a spot without one says nothing
        if (now - cratesSince > 2_500) {
            checked = true;
            return false;
        }
        Set<Spot> with = EnumSet.noneOf(Spot.class);
        for (Crate c : seen) {
            Spot s = spotOf(c);
            if (s != null) with.add(s);
        }
        if (with.size() == 6) missing = EnumSet.complementOf(EnumSet.copyOf(with)).iterator().next();
        else if (mine != null && !with.contains(mine)) missing = mine;
        return missing != null;
    }

    /** The spot this crate belongs to: the closest one within reach. */
    static Spot spotOf(Crate c) {
        Spot best = null;
        double d = NEAR;
        for (Spot s : Spot.values()) {
            double at = Math.hypot(c.x - s.crateX, c.z - s.crateZ);
            if (at < d) { d = at; best = s; }
        }
        return best;
    }

    /** A party message such as "no tri" or "missing xc". True if it named the missing crate. */
    boolean partyChat(String line) {
        Matcher p = PARTY.matcher(line);
        if (!p.matches()) return false;
        Matcher m = MISSING.matcher(p.group(1).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll(" +", " "));
        if (!m.find()) return false;
        Spot said = NAMES.get(m.group(1));
        if (said == missing) return false;
        missing = said;
        return true;
    }

    /** A "SUPPLIES RECEIVED" text floats over this spot, so that pile has its crate. */
    void received(double x, double y, double z) {
        for (Spot s : Spot.values()) {
            if (s.hasPile() && Math.hypot(x - s.pileX, z - s.pileZ) <= 2 && Math.abs(y - PILE_Y) <= 5) full.add(s);
        }
    }

    /** The crate to get after your first one, or null if your spot or the missing crate is not known. */
    Spot next() {
        if (mine == null || missing == null) return null;
        return switch (mine) {
            case X -> missing == Spot.X ? Spot.SHOP : missing == Spot.X_CANNON ? Spot.SQUARE : Spot.X_CANNON;
            case SLASH -> missing == Spot.SQUARE ? Spot.X_CANNON : missing == Spot.SLASH ? Spot.SHOP : Spot.SQUARE;
            case EQUALS -> switch (missing) {
                case X_CANNON, SQUARE, EQUALS -> Spot.SHOP;
                default -> Spot.SQUARE;
            };
            case TRIANGLE -> switch (missing) {
                case X, SHOP -> Spot.X_CANNON;
                case SLASH, EQUALS -> Spot.SQUARE;
                default -> Spot.SHOP;
            };
            default -> null;
        };
    }
}

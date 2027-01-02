package vi.modid.dungeons;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Follows the party by the player markers on the dungeon map item. The game only knows where nearby players are, but
 * the map marks the whole party. Markers carry no name, so each one is tied to a teammate by where we last saw them:
 * in person, or on the map a moment ago. Plain Java, positions are {col, row, yaw}, in rooms (1.0 = one room) from the grid's corner.
 * The yaw is only passed along, so a marker's direction stays with the teammate it is tied to.
 */
public final class MapPeople {
    /** How far a marker may be from where a player was, in rooms. The map updates a little later than the world. */
    private static final double REACH = 1.2;
    /** Updates a position is shown for after its marker went missing, and how long it still helps to name a marker. */
    private static final int SHOW = 20, REMEMBER = 200;

    private static final class Seen {
        double[] pos;
        int age;
        Seen(double[] pos) { this.pos = pos; }
    }

    private record Pair(String name, int marker, double dist) {}

    private final Map<String, Seen> seen = new HashMap<>();
    private List<double[]> unnamed = List.of();

    public void clear() { seen.clear(); unnamed = List.of(); }

    /** Where a teammate is, or null if not known right now. */
    public double[] of(String name) {
        Seen s = seen.get(name);
        return s == null || s.age > SHOW ? null : s.pos;
    }

    /** Markers that belong to someone in the party, but we can't tell who yet. */
    public List<double[]> unnamed() { return unnamed; }

    /**
     * One update.
     * @param markers every player marker on the map
     * @param near    players the game itself can see right now, with their real position
     * @param alive   names of the living party members (empty = not read yet)
     */
    public void update(List<double[]> markers, Map<String, double[]> near, Collection<String> alive) {
        boolean[] used = new boolean[markers.size()];
        match(markers, used, near); // markers of players we can see are theirs

        Map<String, double[]> far = new HashMap<>();
        Set<String> missing = new HashSet<>(alive);
        missing.removeAll(near.keySet());
        for (String n : missing) {
            Seen s = seen.get(n);
            if (s != null && s.age <= REMEMBER) far.put(n, s.pos);
        }
        Map<String, double[]> found = match(markers, used, far);

        // one marker and one teammate left: that must be them (also after a leap or a warp)
        List<double[]> left = new ArrayList<>();
        for (int i = 0; i < used.length; i++) if (!used[i]) left.add(markers.get(i));
        missing.removeAll(found.keySet());
        if (left.size() == 1 && missing.size() == 1) {
            found.put(missing.iterator().next(), left.get(0));
            left.clear();
            missing.clear();
        }
        // a marker of someone we can see may lag far behind them: only show markers somebody is missing for
        unnamed = missing.isEmpty() && !alive.isEmpty() ? List.of() : left;

        for (Seen s : seen.values()) s.age++;
        near.forEach((n, p) -> seen.put(n, new Seen(p)));
        found.forEach((n, p) -> seen.put(n, new Seen(p)));
        // never draw someone twice: once as their old position and once as an unnamed marker
        if (!unnamed.isEmpty()) for (String n : missing) {
            Seen s = seen.get(n);
            if (s != null) s.age = Math.max(s.age, SHOW + 1);
        }
    }

    /** Ties players to markers, closest pairs first. Marks the markers it used. */
    private static Map<String, double[]> match(List<double[]> markers, boolean[] used, Map<String, double[]> where) {
        List<Pair> pairs = new ArrayList<>();
        where.forEach((name, p) -> {
            for (int i = 0; i < used.length; i++) {
                double d = Math.hypot(markers.get(i)[0] - p[0], markers.get(i)[1] - p[1]);
                if (!used[i] && d <= REACH) pairs.add(new Pair(name, i, d));
            }
        });
        pairs.sort(java.util.Comparator.comparingDouble(Pair::dist));
        Map<String, double[]> out = new HashMap<>();
        for (Pair p : pairs) {
            if (used[p.marker] || out.containsKey(p.name)) continue;
            used[p.marker] = true;
            out.put(p.name, markers.get(p.marker));
        }
        return out;
    }
}

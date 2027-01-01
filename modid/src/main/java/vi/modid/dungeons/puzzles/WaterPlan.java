package vi.modid.dungeons.puzzles;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** The lever pulls that solve a Water Board, and which are still to do. Times are seconds after the water was let in. Plain Java. */
public final class WaterPlan {
    /** In the order to pull the ones that come before the water. x, y, z: its place in the room. The water lever comes last. */
    public enum Lever {
        COAL("coal_block", 20, 61, 10), GOLD("gold_block", 20, 61, 15), QUARTZ("quartz_block", 20, 61, 20),
        DIAMOND("diamond_block", 10, 61, 20), EMERALD("emerald_block", 10, 61, 15), CLAY("hardened_clay", 10, 61, 10),
        WATER("water", 15, 60, 5);
        public final String id;
        public final int x, y, z;
        Lever(String id, int x, int y, int z) { this.id = id; this.x = x; this.y = y; this.z = z; }
    }

    /** nth: 0 for that lever's first pull, 1 for its second, and so on. */
    public record Pull(Lever lever, int nth, double seconds) {}

    private final List<Pull> pulls = new ArrayList<>();

    /** times: for each lever, when to pull it (an entry of water-solutions.json). */
    public WaterPlan(Map<String, List<Double>> times) {
        for (Lever l : Lever.values()) {
            List<Double> t = times.getOrDefault(l.id, List.of());
            for (int i = 0; i < t.size(); i++) pulls.add(new Pull(l, i, t.get(i)));
        }
        pulls.sort(Comparator.comparingDouble(Pull::seconds)); // keeps the lever order among those at 0
    }

    /** What is left, next one first. pulled: how often each lever was pulled so far, by its ordinal. */
    public List<Pull> left(int[] pulled) {
        return pulls.stream().filter(p -> p.nth() >= pulled[p.lever().ordinal()]).toList();
    }
}

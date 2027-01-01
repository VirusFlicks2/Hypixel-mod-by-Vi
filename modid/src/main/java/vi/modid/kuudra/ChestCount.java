/*
 * Menu titles, slots and wording from IQ Addons (github.com/pehenrii/IQ), utils/kuudra/CroesusMenu.java and
 * features/kuudra/tracker, Apache License 2.0. Changed for Mod by Vi: a free and a paid chest of one run count once.
 */
package vi.modid.kuudra;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Counts the runs whose chests are still waiting. Hypixel keeps 60 at most. Plain Java. */
final class ChestCount {
    static final int MAX = 60;
    static final List<Integer> RUN_SLOTS = List.of(10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43);
    private static final Pattern TITLE = Pattern.compile("^(?:\\((\\d+)/(\\d+)\\)\\s*)?(?:croesus|vesuvius)$", Pattern.CASE_INSENSITIVE);
    private static final long SAME_RUN_MS = 60_000, MENU_MS = 120_000;

    int count;
    private KuudraChestLogic.Type lastType;
    private long lastOpened;

    private final Map<Integer, Integer> pages = new HashMap<>();
    private int of, shownPage, shownRuns, sameFor;
    private long pagesAt;

    /** {page, pages} of a Croesus or Vesuvius menu, null for any other title. */
    static int[] page(String title) {
        Matcher m = TITLE.matcher(title.trim());
        if (!m.matches()) return null;
        if (m.group(1) == null) return new int[]{1, 1};
        int page = Integer.parseInt(m.group(1)), all = Integer.parseInt(m.group(2));
        return page >= 1 && page <= all ? new int[]{page, all} : null;
    }

    /** A Kuudra run with chests you have not opened. */
    static boolean waiting(String name, List<String> lore) {
        return name.replace('’', '\'').toLowerCase(java.util.Locale.ROOT).contains("kuudra's hollow")
                && lore.stream().anyMatch(l -> l.contains("Chests expire in"));
    }

    void runEnded() {
        pages.clear();
        lastType = null;
        count = Math.min(MAX, count + 1);
    }

    /** A reward chest was opened. */
    void opened(KuudraChestLogic.Type type, long now) {
        pages.clear();
        boolean other = lastType != null && lastType != type && now - lastOpened < SAME_RUN_MS;
        lastType = other ? null : type;
        lastOpened = now;
        if (!other) count = Math.max(0, count - 1);
    }

    /**
     * Every tick with a Croesus or Vesuvius page open. The count is set once every page was seen, each unchanged for a
     * few ticks because the items arrive one by one. True if that changed it.
     */
    boolean menu(int[] page, int runs, long now) {
        if (now - pagesAt > MENU_MS || page[1] != of) pages.clear();
        of = page[1];
        pagesAt = now;
        if (page[0] != shownPage || runs != shownRuns) {
            shownPage = page[0];
            shownRuns = runs;
            sameFor = 0;
            return false;
        }
        if (++sameFor != 5) return false;
        pages.put(page[0], runs);
        if (pages.size() < of) return false;
        int seen = Math.min(MAX, pages.values().stream().mapToInt(Integer::intValue).sum());
        if (seen == count) return false;
        count = seen;
        return true;
    }

    void menuClosed() { shownPage = 0; }
}

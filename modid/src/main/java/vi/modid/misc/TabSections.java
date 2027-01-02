package vi.modid.misc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sorts Hypixel's tab list into sections and packs them into columns. Plain Java: lines are named by their place in
 * the list. Hypixel sends columns of 20 lines, each with a title ("Players (17)", "Info") on its first line.
 */
public final class TabSections {
    public static final int ROWS = 20;
    private static final Pattern PLAYER = Pattern.compile("^\\[\\d+] .+");
    private static final Pattern GOD_POTION = Pattern.compile("^You have a God Potion active! (.+)$");
    private static final Pattern EFFECTS = Pattern.compile("^You have (\\d+) (active|non-god) effects?\\b.*");

    private TabSections() {}

    /** Lines that belong together. People: a column of its own, such as the player list or your dungeon party. */
    public static final class Block {
        public final List<Integer> lines = new ArrayList<>();
        public final boolean people;
        /** Only the heading arrived: Hypixel's list was full. */
        public boolean cutOff;
        Block(boolean people) { this.people = people; }
    }

    /** True for SkyBlock's tab list. Lobbies and other games keep the normal one. */
    public static boolean isSkyBlock(List<String> lines) {
        if (lines.size() < ROWS * 2) return false;
        for (String l : lines) if (l.startsWith("Area: ") || l.startsWith("Dungeon: ")) return true;
        return false;
    }

    public static boolean isPlayer(String line) { return PLAYER.matcher(line.trim()).matches(); }

    /** The list of players on the island, not your dungeon party or guests. */
    public static boolean isPlayerList(List<String> lines, Block b) {
        return b.people && lines.get(b.lines.get(0) / ROWS * ROWS).trim().startsWith("Players");
    }

    /** The lines have no colour codes, and keep the leading spaces that mark the inside of a section. */
    public static List<Block> blocks(List<String> lines) {
        List<Block> out = new ArrayList<>();
        String lastTitle = null;
        for (int start = 0; start < lines.size(); start += ROWS) {
            int end = Math.min(lines.size(), start + ROWS);
            String title = lines.get(start).trim();
            boolean people = !title.isEmpty() && !title.equals("Info");
            boolean goesOn = title.equals(lastTitle);
            lastTitle = title;

            Block now = null;
            boolean inside = false; // the line before was indented
            // A section that didn't fit goes on in the next column, and so does the player list
            if (goesOn && !out.isEmpty() && start + 1 < end) {
                String first = lines.get(start + 1);
                if (!first.isBlank() && (people || first.startsWith(" "))) now = out.get(out.size() - 1);
            }
            if (people && !goesOn) {
                now = new Block(true);
                now.lines.add(start);
                out.add(now);
            }
            for (int i = start + 1; i < end; i++) {
                String l = lines.get(i);
                if (l.isBlank()) { now = null; inside = false; continue; }
                boolean indented = l.startsWith(" ");
                if (now == null || inside && !indented && !people) {
                    now = new Block(people);
                    out.add(now);
                }
                now.lines.add(i);
                inside = indented;
            }
        }
        if (!out.isEmpty()) {
            Block last = out.get(out.size() - 1);
            int i = last.lines.get(last.lines.size() - 1);
            last.cutOff = !last.people && last.lines.size() == 1 && i == lines.size() - 1 && lines.get(i).endsWith(":");
        }
        return out;
    }

    /** A shorter way to say a line from under the tab list, "" to leave it out, or null to show it as it is. */
    public static String shorten(String line) {
        String l = line.trim();
        if (l.toUpperCase(Locale.ROOT).contains("HYPIXEL.NET") || l.startsWith("Use \"/effects\"")
                || l.equals("ground to buff yourself!") || l.equals("shop in the hub.")) return "";
        Matcher m = GOD_POTION.matcher(l);
        if (m.matches()) return "God Potion: " + m.group(1);
        m = EFFECTS.matcher(l);
        if (m.matches()) return (m.group(2).equals("active") ? "Effects: " : "Other Effects: ") + m.group(1);
        if (l.startsWith("No effects active.")) return "None";
        if (l.startsWith("Not active! Obtain booster cookies")) return "Not active";
        return null;
    }

    /** A piece of a section in its column. Pieces of a section that was too tall follow each other. */
    public record Piece(int block, int from, int to, int y) {}

    /**
     * Fills columns from top to bottom, in order, none taller than limit unless one line is. rows = lines per block.
     * People and the rest never share a column.
     */
    public static List<List<Piece>> pack(int[] rows, boolean[] people, int lineH, int gap, int limit) {
        int most = Math.max(1, limit / lineH);
        List<List<Piece>> out = new ArrayList<>();
        int y = 0;
        for (int b = 0; b < rows.length; b++) {
            boolean turn = b == 0 || people[b] != people[b - 1];
            for (int from = 0; from < rows[b]; from += most) {
                int to = Math.min(rows[b], from + most), h = (to - from) * lineH;
                if (turn || y + gap + h > limit) { out.add(new ArrayList<>()); y = 0; }
                else y += gap;
                turn = false;
                out.get(out.size() - 1).add(new Piece(b, from, to, y));
                y += h;
            }
        }
        return out;
    }

    /** As many columns as pack() needs for this limit, but made as short as they can be without another column. */
    public static List<List<Piece>> packEven(int[] rows, boolean[] people, int lineH, int gap, int limit) {
        List<List<Piece>> best = pack(rows, people, lineH, gap, limit);
        int pieces = count(best);
        for (int l = limit - 1; l >= lineH; l--) {
            List<List<Piece>> next = pack(rows, people, lineH, gap, l);
            if (next.size() > best.size() || count(next) > pieces) break;
            best = next;
        }
        return best;
    }

    private static int count(List<List<Piece>> columns) {
        int n = 0;
        for (List<Piece> c : columns) n += c.size();
        return n;
    }
}

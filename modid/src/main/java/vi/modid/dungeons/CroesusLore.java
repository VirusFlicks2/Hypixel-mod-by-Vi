package vi.modid.dungeons;

import vi.modid.skyblock.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a reward chest's lore in a Croesus run menu: "Contents", one item per line, "Cost", then "FREE" or
 * "250,000 Coins" and, after the first chest of a run, "Dungeon Chest Key". "Already opened!" marks a taken chest.
 * No Minecraft classes, so it can be tested alone.
 */
public final class CroesusLore {
    private static final Pattern COINS = Pattern.compile("^([\\d,]+) Coins$");

    /** One lore line, colour codes removed. color is its RGB text colour, -1 if it has none. */
    public record Line(String text, int color) {}

    public record Item(String name, int color) {}

    public record Chest(List<Item> items, double coins, boolean needsKey, boolean opened) {}

    private CroesusLore() {}

    /** The chest, or null if this lore lists no contents. */
    public static Chest read(List<Line> lore) {
        List<Item> items = new ArrayList<>();
        double coins = 0;
        boolean contents = false, cost = false, needsKey = false, opened = false;
        for (Line line : lore) {
            String t = line.text();
            if (t.isEmpty()) continue;
            if (t.equalsIgnoreCase("Already opened!")) { opened = true; continue; }
            if (t.equalsIgnoreCase("Contents")) { contents = true; cost = false; continue; }
            if (t.equalsIgnoreCase("Cost")) { cost = true; contents = false; continue; }
            if (contents) {
                items.add(new Item(t, line.color()));
            } else if (cost) {
                Matcher m = COINS.matcher(t);
                if (m.matches()) coins += Text.amount(m.group(1));
                else if (t.equalsIgnoreCase("Dungeon Chest Key")) needsKey = true;
            }
        }
        return items.isEmpty() ? null : new Chest(items, coins, needsKey, opened);
    }

    /** RGB of a § colour code that stands for a rarity, -1 for any other code. */
    public static int colorOfCode(char code) {
        return switch (Character.toLowerCase(code)) {
            case 'f' -> 0xFFFFFF;
            case 'a' -> 0x55FF55;
            case '9' -> 0x5555FF;
            case '5' -> 0xAA00AA;
            case '6' -> 0xFFAA00;
            case 'd' -> 0xFF55FF;
            default -> -1;
        };
    }

    /** The rarity number in price lists (0 common ... 5 mythic) for a name's colour, -1 if it is no rarity colour. */
    public static int rarity(int color) {
        return switch (color) {
            case 0xFFFFFF -> 0;
            case 0x55FF55 -> 1;
            case 0x5555FF -> 2;
            case 0xAA00AA -> 3;
            case 0xFFAA00 -> 4;
            case 0xFF55FF -> 5;
            default -> -1;
        };
    }
}

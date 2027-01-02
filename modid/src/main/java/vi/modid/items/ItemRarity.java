package vi.modid.items;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Works out an item's rarity from its text. Plain Java, no game classes. */
public final class ItemRarity {
    private static final String LINE =
            "(?:SHINY )?(VERY SPECIAL|UNCOMMON|COMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|ULTIMATE|ADMIN)(?: [A-Z' -]+)?(?: \\(ID [A-Z]\\d+\\))?";
    /** "LEGENDARY SWORD", "COMMON WATER SHARD (ID C5)", or "a MYTHIC BOW a" when recombobulated. */
    private static final Pattern RARITY = Pattern.compile("^(?:\\S " + LINE + " \\S|" + LINE + ")$");
    /** The colour codes between "[Lvl 100]" and the pet's name. */
    private static final Pattern PET = Pattern.compile("\\[Lvl \\d+]((?:§.|\\s)+)[^§\\s]");

    private ItemRarity() {}

    /** The rarity named on the item's own rarity line, e.g. "LEGENDARY", or null. Menus add lines under it, so look from the bottom up. */
    public static String fromLore(List<String> lore) {
        for (int i = lore.size() - 1; i >= 0; i--) {
            Matcher m = RARITY.matcher(lore.get(i));
            if (m.matches()) return (m.group(1) != null ? m.group(1) : m.group(2)).replace(' ', '_');
        }
        return null;
    }

    /** Pets in the Pets menu have no rarity line, only a coloured name. Takes the name with its § codes. */
    public static String fromPetName(String name) {
        Matcher m = PET.matcher(name);
        if (!m.find()) return null;
        String codes = m.group(1);
        for (int i = codes.lastIndexOf('§'); i >= 0; i = codes.lastIndexOf('§', i - 1)) {
            String tier = switch (codes.charAt(i + 1)) {
                case 'f' -> "COMMON";
                case 'a' -> "UNCOMMON";
                case '9' -> "RARE";
                case '5' -> "EPIC";
                case '6' -> "LEGENDARY";
                case 'd' -> "MYTHIC";
                case 'b' -> "DIVINE";
                case 'c' -> "SPECIAL";
                default -> null;
            };
            if (tier != null) return tier;
            if (i == 0) break;
        }
        return null;
    }
}

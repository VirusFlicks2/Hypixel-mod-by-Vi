package vi.modid.items;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

import java.util.List;

/** Colours the enchantments in an item's text by how good their level is. Maxed ones move through the rainbow (chroma). */
public class EnchantColorsFeature extends Feature {
    public static final String CHROMA = "Chroma";
    private static final List<String> COLORS = List.of(CHROMA, "Gold", "Yellow", "Green", "Aqua", "Blue", "Purple", "Pink",
            "Red", "White", "Gray", "Dark Gray");

    public final Setting.Choice max = add(new Setting.Choice("max", "Maxed Enchants", COLORS, CHROMA));
    public final Setting.Choice high = add(new Setting.Choice("high", "Above The Enchanting Table's Best Level", COLORS, "Gold"));
    public final Setting.Choice normal = add(new Setting.Choice("normal", "The Enchanting Table's Best Level", COLORS, "Blue"));
    public final Setting.Choice low = add(new Setting.Choice("low", "Lower Levels", COLORS, "Gray"));
    public final Setting.Choice ultimate = add(new Setting.Choice("ultimate", "Ultimate Enchants", COLORS, "Pink"));
    public final Setting.Slider speed = add(new Setting.Slider("chroma_speed", "Chroma Speed (0 = not moving)", 6, 0, 20, 1));
    public final Setting.Slider size = add(new Setting.Slider("chroma_size", "Chroma Width (higher = wider colors)", 30, 5, 100, 5));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Enchants With No Known Max Level (debug)", false));

    public EnchantColorsFeature() {
        super("enchant_colors", "Enchant Colors",
                "Colors the enchants on your items by their level. Maxed enchants get a moving rainbow (chroma). "
                        + "Click a color to change it.",
                Category.ITEMS_PETS);
        setEnabled(true);
    }

    public Setting.Choice color(EnchantLevels.Tier tier) {
        return switch (tier) {
            case MAX -> max;
            case HIGH -> high;
            case NORMAL -> normal;
            case LOW -> low;
            case ULTIMATE -> ultimate;
        };
    }

    /** RGB of a colour name from the list. Chroma has no single colour, so the caller handles it. */
    public static int rgb(String name) {
        return switch (name) {
            case "Gold" -> 0xFFAA00;
            case "Yellow" -> 0xFFFF55;
            case "Green" -> 0x55FF55;
            case "Aqua" -> 0x55FFFF;
            case "Blue" -> 0x5555FF;
            case "Purple" -> 0xAA00AA;
            case "Pink" -> 0xFF55FF;
            case "Red" -> 0xFF5555;
            case "Gray" -> 0xAAAAAA;
            case "Dark Gray" -> 0x555555;
            default -> 0xFFFFFF;
        };
    }
}

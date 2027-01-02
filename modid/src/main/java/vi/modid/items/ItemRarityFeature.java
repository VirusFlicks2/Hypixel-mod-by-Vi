package vi.modid.items;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

import java.util.List;

/** Colours the slot behind each item by its rarity. Drawing is in {@link vi.modid.client.ItemRarityClient}. */
public class ItemRarityFeature extends Feature {
    public static final String FILLED = "Filled", OUTLINE = "Outline";

    public final Setting.Choice style = add(new Setting.Choice("style", "Style", List.of(FILLED, OUTLINE), FILLED));
    public final Setting.Slider opacity = add(new Setting.Slider("opacity", "How Strong The Color Is", 0.5, 0.1, 1.0, 0.05));
    public final Setting.Bool hotbar = add(new Setting.Bool("hotbar", "Show On The Hotbar Too", true));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Items Without A Rarity (debug)", false));

    public ItemRarityFeature() {
        super("item_rarity", "Item Rarity Background",
                "Colors the slot behind each item by its rarity, in your inventory, in menus and on the hotbar.",
                Category.ITEMS_PETS);
        setEnabled(true);
    }
}

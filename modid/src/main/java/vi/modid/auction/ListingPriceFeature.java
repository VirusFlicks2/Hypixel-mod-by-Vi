package vi.modid.auction;

import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;

/** Tells you what to list an item for while you make an auction, from the listings that are really like yours. */
public class ListingPriceFeature extends Feature {
    public final Setting.Bool copy = add(new Setting.Bool("copy", "Copy The Price (paste it with Ctrl+V)", true));
    public final Setting.Bool chat = add(new Setting.Bool("chat", "Say In Chat What Was Copied", true));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Listing Prices (debug)", false));
    public final Setting.Slider x = add(new Setting.Slider("x", "Panel X %", 92, 0, 100, 0.1));
    public final Setting.Slider y = add(new Setting.Slider("y", "Panel Y %", 40, 0, 100, 0.1));
    public final Setting.Slider scale = add(new Setting.Slider("scale", "Panel Size", 1, 0.5, 2.5, 0.05));

    public ListingPriceFeature() {
        super("listing_price", "Auction Listing Price",
                "When you put an item in the Create BIN Auction menu, compares it with the listings that are up now, "
                        + "counting enchants, stars, rarity and pet level, and copies a price that beats the cheapest one like yours.",
                Category.ITEMS_PETS);
        setEnabled(true);
    }
}

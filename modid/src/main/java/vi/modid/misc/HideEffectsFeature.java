package vi.modid.misc;

import vi.modid.core.Category;
import vi.modid.core.Feature;

/** Hides the potion effect boxes the game draws beside the inventory. The effects themselves are not touched. */
public class HideEffectsFeature extends Feature {
    public HideEffectsFeature() {
        super("hide_inventory_effects", "Hide Potion Effects In Inventory",
                "Hides the potion effect boxes to the right of your inventory. You still have the effects, and /effects "
                        + "still lists them.",
                Category.MISC);
        setEnabled(true);
    }
}

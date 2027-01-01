/*
 * Menu titles and slots from IQ Addons (github.com/pehenrii/IQ), features/generic/LoadoutsFeature.java and
 * WardrobeFeature.java, Apache License 2.0. Changed for Mod by Vi: uses your own hotbar keys, and never queues a click.
 */
package vi.modid.combat;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;
import vi.modid.skyblock.Text;

/**
 * Loadout Keys: with the Loadouts or Armor Sets menu open, your hotbar keys click the matching set. One key press is one
 * click on a slot you could have clicked yourself; it never opens a menu or clicks by itself.
 */
public class LoadoutKeysFeature extends Feature {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    private static final int[] LOADOUTS = {14, 15, 16, 23, 24, 25, 32, 33, 34, 41, 42, 43};
    private static final int WARDROBE = 36, NEXT = 44, PREVIOUS = 17;

    public final Setting.Bool loadouts = add(new Setting.Bool("loadouts", "In The Loadouts Menu", true));
    public final Setting.Bool wardrobe = add(new Setting.Bool("wardrobe", "In The Armor Sets Menu (wardrobe)", true));
    public final Setting.Bool pages = add(new Setting.Bool("pages", "Left And Right Arrow Turn Loadout Pages", true));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Loadout Keys (debug)", false));

    public LoadoutKeysFeature() {
        super("loadout_keys", "Loadout Keys",
                "Your hotbar keys (1 to 9) pick a set while the Loadouts or Armor Sets menu is open.", Category.COMBAT);
    }

    public void install() {
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (screen instanceof AbstractContainerScreen<?> menu)
                ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> !pressed(mc, menu, event));
        });
    }

    /** True if the key was used here, so Minecraft does not also swap the item into your hotbar. */
    private boolean pressed(Minecraft mc, AbstractContainerScreen<?> menu, KeyEvent event) {
        if (!isEnabled() || mc.player == null || mc.gameMode == null) return false;
        String title = Text.strip(menu.getTitle().getString());
        boolean sets = loadouts.get() && title.contains("Loadouts"), armour = wardrobe.get() && title.contains("Armor Sets");
        if (!sets && !armour) return false;
        int slot = -1;
        for (int i = 0; i < 9 && slot < 0; i++) {
            if (mc.options.keyHotbarSlots[i].matches(event)) slot = sets ? LOADOUTS[i] : WARDROBE + i;
        }
        if (slot < 0 && sets && pages.get()) {
            if (event.key() == InputConstants.KEY_RIGHT) slot = NEXT;
            else if (event.key() == InputConstants.KEY_LEFT) slot = PREVIOUS;
        }
        if (slot < 0) return false;
        var slots = menu.getMenu().slots;
        Slot s = slot < slots.size() ? slots.get(slot) : null;
        boolean there = s != null && !(s.container instanceof Inventory) && !s.getItem().isEmpty() && menu.getMenu().getCarried().isEmpty();
        // the page arrows are not on every page, and another item may be in their place
        if (there && (slot == NEXT || slot == PREVIOUS) && !Text.name(s.getItem()).contains("Page")) there = false;
        if (debug.get()) LOGGER.info("[loadout keys] '{}' slot {} '{}', clicked {}", title, slot, s == null ? "" : Text.name(s.getItem()), there);
        if (there) mc.gameMode.handleContainerInput(menu.getMenu().containerId, slot, 0, ContainerInput.PICKUP, mc.player);
        return true;
    }
}

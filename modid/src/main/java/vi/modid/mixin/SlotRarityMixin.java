package vi.modid.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import vi.modid.client.ItemRarityClient;

/** Rarity colour behind the items in the inventory and in menus. */
@Mixin(AbstractContainerScreen.class)
public class SlotRarityMixin {
	@Inject(method = "extractSlot", at = @At("HEAD"))
	private void modbyvi$rarityBehindItem(GuiGraphicsExtractor g, Slot slot, int mx, int my, CallbackInfo ci) {
		ItemRarityClient.slot(g, slot.getItem(), slot.x, slot.y);
	}
}

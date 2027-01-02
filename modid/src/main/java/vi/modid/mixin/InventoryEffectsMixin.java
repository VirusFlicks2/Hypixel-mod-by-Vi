package vi.modid.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import vi.modid.core.Features;

/** Leaves out the potion effect boxes beside the inventory, and the text you get when hovering them. */
@Mixin(EffectsInInventory.class)
public class InventoryEffectsMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void modbyvi$hideEffects(GuiGraphicsExtractor g, int mx, int my, CallbackInfo ci) {
		if (Features.HIDE_EFFECTS != null && Features.HIDE_EFFECTS.isEnabled()) ci.cancel();
	}
}

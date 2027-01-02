package vi.modid.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import vi.modid.client.ItemRarityClient;

/** Rarity colour behind the items on the hotbar. */
@Mixin(Hud.class)
public class HotbarRarityMixin {
	@Inject(method = "extractSlot", at = @At("HEAD"))
	private void modbyvi$rarityBehindItem(GuiGraphicsExtractor g, int x, int y, DeltaTracker delta, Player player, ItemStack stack,
			int seed, CallbackInfo ci) {
		ItemRarityClient.hotbar(g, stack, x, y);
	}
}

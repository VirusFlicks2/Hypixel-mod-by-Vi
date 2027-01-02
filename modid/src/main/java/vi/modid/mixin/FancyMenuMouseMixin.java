package vi.modid.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import vi.modid.client.FancyMenu;

/** When we draw a menu larger than it is, points the game at the real item under the one you clicked. */
@Mixin(AbstractContainerScreen.class)
public class FancyMenuMouseMixin {
	@ModifyVariable(method = {"mouseClicked", "mouseDragged", "mouseReleased"}, at = @At("HEAD"), argsOnly = true)
	private MouseButtonEvent modbyvi$toRealMenu(MouseButtonEvent event) {
		return FancyMenu.toMenu(this, event);
	}
}

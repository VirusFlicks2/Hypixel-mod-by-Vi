package vi.modid.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import vi.modid.client.CompactTabClient;

/** Draws SkyBlock's tab list in packed columns instead of the game's own way. */
@Mixin(PlayerTabOverlay.class)
public abstract class CompactTabMixin {
	@Shadow
	private Component footer;

	@Shadow
	private List<PlayerInfo> getPlayerInfos() { throw new AssertionError(); }

	@Shadow
	public abstract Component getNameForDisplay(PlayerInfo info);

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void modbyvi$compact(GuiGraphicsExtractor g, int screenWidth, Scoreboard scoreboard, Objective objective, CallbackInfo ci) {
		if (CompactTabClient.draw(g, getPlayerInfos(), this::getNameForDisplay, footer)) ci.cancel();
	}
}

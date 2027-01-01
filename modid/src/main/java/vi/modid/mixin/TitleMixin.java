package vi.modid.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vi.modid.skyblock.TitleFeed;

/** Hands the server's big titles and subtitles to {@link TitleFeed}. Changes nothing. */
@Mixin(ClientPacketListener.class)
public abstract class TitleMixin {
    @Inject(method = "setTitleText", at = @At("HEAD"))
    private void modbyvi$title(ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) TitleFeed.title(packet.text()); // the first call is on the network thread
    }

    @Inject(method = "setSubtitleText", at = @At("HEAD"))
    private void modbyvi$subtitle(ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) TitleFeed.title(packet.text());
    }
}

package vi.modid.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vi.modid.client.puzzles.ServerTicks;

/** Lets the Water Board countdown follow the server's ticks. Changes nothing. */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ServerPingMixin {
    @Inject(method = "handlePing", at = @At("HEAD"))
    private void modbyvi$serverTick(ClientboundPingPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) ServerTicks.ping(packet.getId()); // the first call is on the network thread
    }
}

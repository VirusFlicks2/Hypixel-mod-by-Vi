package vi.modid.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import vi.modid.render.HiddenParticles;

/** Lets {@link HiddenParticles} tell the particles the server sends from the ones the game makes. Changes nothing. */
@Mixin(ClientPacketListener.class)
public abstract class ServerParticleMixin {
    @WrapMethod(method = "handleParticleEvent")
    private void modbyvi$serverParticle(ClientboundLevelParticlesPacket packet, Operation<Void> original) {
        // called on the network thread first, which only passes it on to the game's own thread
        if (Minecraft.getInstance().isSameThread()) HiddenParticles.serverSends(() -> original.call(packet));
        else original.call(packet);
    }
}

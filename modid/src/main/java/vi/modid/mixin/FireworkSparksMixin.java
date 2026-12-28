package vi.modid.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vi.modid.core.Features;

/** Hide Particles: a firework makes no sparks. Its sound still plays. */
@Mixin(targets = "net.minecraft.client.particle.FireworkParticles$Starter")
public abstract class FireworkSparksMixin {
    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void modbyvi$hideSparks(CallbackInfo ci) {
        if (Features.HIDE_PARTICLES.hidesNow(Features.HIDE_PARTICLES.fireworks)) ci.cancel();
    }
}

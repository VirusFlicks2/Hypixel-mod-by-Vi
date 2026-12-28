package vi.modid.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vi.modid.core.Features;

/** Hide Particles: the bits of a block being mined and the dust of an explosion, which skip the usual way in. */
@Mixin(ClientLevel.class)
public abstract class BlockBitsMixin {
    @Inject(method = "addDestroyBlockEffect", at = @At("HEAD"), cancellable = true)
    private void modbyvi$hideBrokenBits(CallbackInfo ci) {
        if (Features.HIDE_PARTICLES.hidesNow(Features.HIDE_PARTICLES.blocks)) ci.cancel();
    }

    // not addBreakingBlockEffects, which also plays the digging sound
    @Inject(method = "addBreakingParticles", at = @At("HEAD"), cancellable = true)
    private void modbyvi$hideDiggingBits(CallbackInfo ci) {
        if (Features.HIDE_PARTICLES.hidesNow(Features.HIDE_PARTICLES.blocks)) ci.cancel();
    }

    @Inject(method = "trackExplosionEffects", at = @At("HEAD"), cancellable = true)
    private void modbyvi$hideExplosionDust(CallbackInfo ci) {
        if (Features.HIDE_PARTICLES.hidesNow(Features.HIDE_PARTICLES.explosions)) ci.cancel();
    }
}

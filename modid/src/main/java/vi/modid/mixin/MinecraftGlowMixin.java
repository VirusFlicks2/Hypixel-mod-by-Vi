package vi.modid.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vi.modid.client.DianaHighlightClient;
import vi.modid.client.SecretBatsClient;
import vi.modid.client.StarredMobsClient;
import vi.modid.core.Features;
import vi.modid.kuudra.KuudraFight;
import vi.modid.party.PartyGlowClient;
import vi.modid.slayer.SvenGlowHighlight;

/** Party Glow, Diana Mob Highlight, Kuudra teammates, Starred Mob Highlight, Secret Bats and Golden Goblin Highlight: gives the chosen entities the vanilla glowing outline. */
@Mixin(Minecraft.class)
public abstract class MinecraftGlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void modbyvi$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (PartyGlowClient.shouldGlow(entity) || SvenGlowHighlight.shouldGlow(entity) || DianaHighlightClient.glowColour(entity) != null
                || KuudraFight.glowColour(entity) != null || StarredMobsClient.glowColour(entity) != null
                || SecretBatsClient.glowColour(entity) != null
                || Features.GOLDEN_GOBLIN != null && Features.GOLDEN_GOBLIN.glowColour(entity) != null) cir.setReturnValue(true);
    }
}

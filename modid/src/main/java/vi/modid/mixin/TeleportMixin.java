package vi.modid.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vi.modid.client.puzzles.PuzzleSolversClient;

/** Tells the Teleport Maze solver when the server has moved you. Changes nothing. */
@Mixin(ClientPacketListener.class)
public abstract class TeleportMixin {
    @Inject(method = "handleMovePlayer", at = @At("TAIL")) // the end is only reached on the game's own thread
    private void modbyvi$teleported(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        PuzzleSolversClient.teleported();
    }
}

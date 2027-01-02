package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import vi.modid.core.Features;
public class EffectsShot implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext c) {
        try (var w = c.worldBuilder().create()) {
            var s = w.getServer();
            c.runOnClient(mc -> mc.options.guiScale().set(2));
            s.runCommand("gamemode survival @a"); s.runCommand("time set noon");
            s.runCommand("effect give @a minecraft:strength infinite 7"); s.runCommand("effect give @a minecraft:haste infinite 3"); s.runCommand("effect give @a minecraft:night_vision infinite 1");
            c.waitTicks(40);
            System.out.println("EFFECTSCHECK default on = " + Features.HIDE_EFFECTS.isEnabled());
            for (boolean on : new boolean[]{false, true}) {
                c.runOnClient(mc -> Features.HIDE_EFFECTS.setEnabled(on));
                c.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
                c.waitTicks(10); c.takeScreenshot("effects-" + (on ? "hidden" : "shown"));
                c.setScreen(() -> null);
            }
        }
    }
}

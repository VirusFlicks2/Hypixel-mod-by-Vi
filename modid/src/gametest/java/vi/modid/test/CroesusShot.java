package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import vi.modid.core.Features;
import vi.modid.mixin.AbstractContainerScreenAccessor;
import java.util.*;
public class CroesusShot implements FabricClientGameTest {
    static ItemStack chest(Item i, String name, String... lore) {
        var s = new ItemStack(i); s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        s.set(DataComponents.LORE, new ItemLore(Arrays.stream(lore).map(l -> (Component) Component.literal(l)).toList())); return s;
    }
    static void open(Minecraft mc, boolean opened) {
        var m = ChestMenu.fourRows(77, mc.player.getInventory());
        String key = opened ? "§9Dungeon Chest Key" : null;
        m.getSlot(11).set(opened ? chest(Items.OAK_PLANKS, "§fWood", "§7Contents", "§dUndead Essence §8x12", "", "§7Cost", "§aFREE", "", "§aAlready opened!")
                : chest(Items.OAK_PLANKS, "§fWood", "§7Contents", "§dUndead Essence §8x12", "", "§7Cost", "§aFREE", "", "§eClick to open!"));
        m.getSlot(12).set(c(Items.GOLD_BLOCK, "§6Gold", "100,000 Coins", key, "§fEnchanted Book (§9Infinite Quiver VI§f)", "§dUndead Essence §8x30", "§dWither Essence §8x10"));
        m.getSlot(13).set(c(Items.DIAMOND_BLOCK, "§bDiamond", "250,000 Coins", key, "§fEnchanted Book (§d§lBank II§f)", "§9Master Skull - Tier 1", "§fEnchanted Book (§d§lUltimate Jerry II§f)"));
        m.getSlot(14).set(c(Items.EMERALD_BLOCK, "§2Emerald", "500,000 Coins", key, "§6Recombobulator 3000", "§fEnchanted Book (§9Feather Falling VI§f)", "§9Scarf Shard"));
        m.getSlot(15).set(c(Items.OBSIDIAN, "§5Obsidian", "1,000,000 Coins", key, "§5Adaptive Blade", "§9Necromancer's Brooch", "§7[Lvl 1] §6Spirit", "§5Adaptive Chestplate", "§5Warped Stone", "§5Bonzo's Staff", "§6Shiny Necron's Handle", "§fEnchanted Book (§9Thunderlord 7§f)"));
        if (opened) m.getSlot(15).set(chest(Items.OBSIDIAN, "§5Obsidian", "§7Contents", "§6Shiny Necron's Handle", "", "§7Cost", "§61,000,000 Coins", "", "§aAlready opened!"));
        mc.gui.setScreen(new ContainerScreen(m, mc.player.getInventory(), Component.literal("Master Catacombs - Floor III")));
    }
    static ItemStack c(Item i, String name, String coins, String key, String... items) {
        var l = new ArrayList<String>(); l.add("§7Contents"); l.addAll(List.of(items)); l.add(""); l.add("§7Cost"); l.add("§6" + coins); if (key != null) l.add(key); l.add(""); l.add("§eClick to open!");
        return chest(i, name, l.toArray(new String[0]));
    }
    @Override public void runTest(ClientGameTestContext c) {
        try (var w = c.worldBuilder().create()) {
            c.waitTicks(40);
            c.runOnClient(mc -> { mc.options.guiScale().set(2); Features.CHEST_VALUE.setEnabled(true); Features.CHEST_VALUE.debug.set(true); open(mc, false); });
            c.waitTicks(160); c.takeScreenshot("croesus-a");
            c.runOnClient(mc -> open(mc, true)); c.waitTicks(20);
            double[] p = c.computeOnClient(mc -> { var b = (AbstractContainerScreenAccessor) mc.gui.screen(); double s = mc.getWindow().getGuiScale(); return new double[]{(b.modbyvi$getLeftPos() + 8 + 4 * 18 + 8) * s, (b.modbyvi$getTopPos() + 18 + 18 + 8) * s}; });
            c.getInput().setCursorPos(p[0], p[1]); c.waitTicks(10); c.takeScreenshot("croesus-b-hover");
        }
    }
}

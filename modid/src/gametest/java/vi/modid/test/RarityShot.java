package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import vi.modid.core.Features;
import java.util.List;
public class RarityShot implements FabricClientGameTest {
    static ItemStack item(Item i, String name, ChatFormatting c, String... lore) {
        ItemStack s = new ItemStack(i);
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(c));
        s.set(DataComponents.LORE, new ItemLore(java.util.Arrays.stream(lore).map(l -> (Component) Component.literal(l)).toList()));
        return s;
    }
    @Override public void runTest(ClientGameTestContext c) {
        try (var w = c.worldBuilder().create()) {
            c.runOnClient(mc -> mc.options.guiScale().set(3));
            w.getServer().runCommand("gamemode survival @a");
            c.waitTicks(40);
            System.out.println("RARITYCHECK default on = " + Features.ITEM_RARITY.isEnabled());
            c.runOnClient(mc -> {
                var inv = mc.player.getInventory();
                List<ItemStack> l = List.of(
                    item(Items.DIAMOND_SWORD, "Aspect", ChatFormatting.GOLD, "Damage: 5", "LEGENDARY SWORD"),
                    item(Items.BOW, "Bow", ChatFormatting.LIGHT_PURPLE, "a MYTHIC DUNGEON BOW a"),
                    item(Items.STICK, "Stick", ChatFormatting.WHITE, "COMMON"),
                    item(Items.EMERALD, "Gem", ChatFormatting.GREEN, "UNCOMMON"),
                    item(Items.LAPIS_LAZULI, "Lapis", ChatFormatting.BLUE, "RARE"),
                    item(Items.ENDER_PEARL, "Pearl", ChatFormatting.DARK_PURPLE, "EPIC PICKAXE"),
                    item(Items.NETHER_STAR, "Divine", ChatFormatting.AQUA, "DIVINE"),
                    item(Items.CAKE, "Cake", ChatFormatting.RED, "SPECIAL"),
                    item(Items.NETHER_STAR, "SkyBlock Menu", ChatFormatting.GREEN, "Click to open!"),
                    new ItemStack(Items.DIRT),
                    item(Items.CHICKEN_SPAWN_EGG, "§7[Lvl 100] §6Bee", ChatFormatting.WHITE, "Farming Pet", "Click to summon!"),
                    item(Items.PRISMARINE_SHARD, "Shard", ChatFormatting.WHITE, "COMMON WATER SHARD (ID C5)"),
                    item(Items.GOLDEN_HELMET, "Hat", ChatFormatting.RED, "VERY SPECIAL HATCESSORY"));
                for (int i = 0; i < l.size(); i++) inv.setItem(i, l.get(i));
                ItemStack pet = item(Items.EGG, "", ChatFormatting.GRAY, "Click to summon!");
                pet.set(DataComponents.CUSTOM_NAME, Component.literal("[Lvl 7] ").withStyle(ChatFormatting.GRAY).append(Component.literal("Wolf").withStyle(ChatFormatting.DARK_PURPLE)));
                inv.setItem(13, pet);
            });
            for (String m : new String[]{"filled", "outline", "off"}) {
                c.runOnClient(mc -> { Features.ITEM_RARITY.setEnabled(!m.equals("off")); Features.ITEM_RARITY.style.set(m.equals("outline") ? "Outline" : "Filled"); });
                c.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
                c.waitTicks(5); c.takeScreenshot("rarity-" + m);
                c.setScreen(() -> null);
                c.waitTicks(2); if (m.equals("filled")) c.takeScreenshot("rarity-hotbar");
            }
        }
    }
}

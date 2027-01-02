package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import vi.modid.core.Features;
public class EnchantShot implements FabricClientGameTest {
    static String l(String color, String text) { return "{text:\"" + text + "\",color:\"" + color + "\",italic:false}"; }
    @Override public void runTest(ClientGameTestContext c) {
        try (var w = c.worldBuilder().create()) {
            var s = w.getServer();
            c.runOnClient(mc -> mc.options.guiScale().set(2));
            s.runCommand("gamemode survival @a"); s.runCommand("time set noon");
            String lore = String.join(",",
                l("gray", "Damage: +270"), l("gray", "Strength: +150"), l("gray", ""),
                "{text:\"\",italic:false,extra:[{text:\"Ultimate Wise V\",color:\"light_purple\",bold:true},{text:\", \",color:\"blue\"},{text:\"Champion X\",color:\"blue\"},{text:\" 3,142,907\",color:\"dark_gray\"}]}",
                l("blue", "Sharpness VII, Critical VI, Cleave V,"), l("blue", "Cubism V, Ender Slayer VII, Execute V,"),
                l("blue", "Experience V, Fire Aspect III, Looting IV,"), l("blue", "Luck VII, Scavenger III, Smite VII,"),
                l("blue", "Thunderlord VI, Vampirism V, Made Up IV"), l("gray", ""),
                l("gray", "Requires Combat V to use"), l("gray", "Increases damage by 5%, Strength by 3"),
                l("gold", "Ability: Instant Transmission  RIGHT CLICK"), l("gray", "§9Growth VII, §9Protection V"), "{text:\"LEGENDARY SWORD\",color:\"gold\",bold:true,italic:false}");
            s.runCommand("give @a diamond_sword[custom_name={text:\"Heroic Test Blade\",color:\"gold\",italic:false},lore=[" + lore + "],custom_data={id:\"TEST_BLADE\",enchantments:{sharpness:7}}]");
            for (String r : new String[]{"COMMON BOW","RARE HELMET","EPIC BOOTS","MYTHIC PICKAXE"}) s.runCommand("give @a golden_apple[lore=[" + l("gray", r) + "],custom_data={id:\"R\"}]");
            s.runCommand("give @a iron_sword[lore=[" + l("blue", "Sharpness VII") + "],custom_data={id:\"NO_ENCHANTS\"}]");
            c.waitTicks(20);
            for (int slot = 0; slot < 2; slot++) { int n = slot;
                c.runOnClient(mc -> {
                    var st = mc.player.getInventory().getItem(n);
                    Features.ENCHANT_COLORS.debug.set(true);
                    for (boolean on : new boolean[]{false, true}) {
                        Features.ENCHANT_COLORS.setEnabled(on);
                        for (Component line : st.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL))
                            if (on) System.out.println("ENCH " + n + " " + on + " [" + line.getString() + "] parts=" + line.toFlatList().size());
                    }
                });
            }
            c.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
            c.waitTicks(5);
            int[] win = c.computeOnClient(mc -> new int[]{mc.getWindow().getScreenWidth(), mc.getWindow().getScreenHeight(), mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight()});
            double gx = (win[2] - 176) / 2.0 + 16, gy = (win[3] - 166) / 2.0 + 150;
            c.getInput().setCursorPos(gx * win[0] / win[2], gy * win[1] / win[3]);
            c.runOnClient(mc -> Features.ENCHANT_COLORS.setEnabled(false));
            c.waitTicks(5); c.takeScreenshot("enchants-off");
            c.runOnClient(mc -> Features.ENCHANT_COLORS.setEnabled(true));
            c.waitTicks(5); c.takeScreenshot("enchants-on1");
            c.waitTicks(15); c.takeScreenshot("enchants-on2");
        }
    }
}

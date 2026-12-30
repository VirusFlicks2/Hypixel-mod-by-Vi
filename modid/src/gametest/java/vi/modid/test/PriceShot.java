package vi.modid.test;
import com.google.gson.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import vi.modid.auction.*;
import vi.modid.core.Features;
import java.util.*;
public class PriceShot implements FabricClientGameTest {
    static ItemStack item(Item i, String name, String nbt, int n, String... lore) throws Exception {
        ItemStack s = new ItemStack(i, n);
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(TagParser.parseCompoundFully(nbt)));
        List<Component> l = new ArrayList<>(); for (String x : lore) l.add(Component.literal(x));
        s.set(DataComponents.LORE, new ItemLore(l));
        return s;
    }
    static Object get(String f) throws Exception { var x = Class.forName("vi.modid.client.ListingPriceClient").getDeclaredField(f); x.setAccessible(true); return x.get(null); }
    static void inject(net.minecraft.client.Minecraft mc, String res) throws Exception {
        var k = Class.forName("vi.modid.client.ListingPriceClient"); List<JsonObject> raw = new ArrayList<>();
        for (JsonElement e : JsonParser.parseReader(new java.io.InputStreamReader(PriceShot.class.getResourceAsStream("/" + res)))
                .getAsJsonArray()) raw.add(e.getAsJsonObject());
        var ls = AuctionLookup.class.getDeclaredMethod("listings", List.class); ls.setAccessible(true);
        @SuppressWarnings("unchecked") var r = new AuctionLookup.Result((List<ListingAdvice.Listing>) ls.invoke(null, raw), res.startsWith("chal") ? 198000 : 0, 9);
        var fc = Class.forName("vi.modid.client.ListingPriceClient$Found").getDeclaredConstructors()[0]; fc.setAccessible(true);
        var p = k.getDeclaredField("problem"); p.setAccessible(true); p.set(null, null);
        for (var m : k.getDeclaredMethods()) if (m.getName().equals("show")) { m.setAccessible(true); m.invoke(null, mc, get("item"), fc.newInstance(r, null, System.currentTimeMillis())); }
    }
    @Override public void runTest(ClientGameTestContext c) {
        try (var w = c.worldBuilder().create()) {
            c.runOnClient(mc -> { mc.options.guiScale().set(2); Features.LISTING_PRICE.debug.set(true); });
            c.waitTicks(100);
            String[] names = {"chalice", "hyperion", "griffin", "scrolls"};
            for (String n : names) {
                c.runOnClient(mc -> { try {
                    ItemStack s = switch (n) {
                        case "chalice" -> item(Items.PLAYER_HEAD, "Handy Blood Chalice", "{id:\"HANDY_BLOOD_CHALICE\",uuid:\"x\"}", 1, "", "§f§lCOMMON ACCESSORY", "", "Click to pickup!");
                        case "griffin" -> item(Items.PLAYER_HEAD, "§7[Lvl 100] §6Griffin", "{id:\"PET\",petInfo:'{\"type\":\"GRIFFIN\",\"tier\":\"LEGENDARY\",\"exp\":3.0E7,\"candyUsed\":0,\"heldItem\":\"DWARF_TURTLE_SHELMET\"}'}", 1, "§6§lLEGENDARY");
                        case "scrolls" -> item(Items.IRON_SWORD, "§dHeroic Hyperion ✪✪✪✪✪", "{id:\"HYPERION\",rarity_upgrades:1,hot_potato_count:10,upgrade_level:5,enchantments:{ultimate_wise:5,sharpness:6},ability_scroll:[\"IMPLOSION_SCROLL\",\"SHADOW_WARP_SCROLL\",\"WITHER_SHIELD_SCROLL\"]}", 1, "§d§l§ka§r §d§lMYTHIC DUNGEON SWORD §d§l§ka");
                        default -> item(Items.IRON_SWORD, "§dHeroic Hyperion ✪✪✪✪✪", "{id:\"HYPERION\",rarity_upgrades:1,hot_potato_count:10,upgrade_level:5,enchantments:{ultimate_wise:5,sharpness:6}}", 1, "§d§l§ka§r §d§lMYTHIC DUNGEON SWORD §d§l§ka");
                    };
                    var inv = mc.player.getInventory(); var menu = ChestMenu.sixRows(1, inv); menu.getSlot(13).set(s);
                    mc.gui.setScreen(new ContainerScreen(menu, inv, Component.literal("Create BIN Auction")));
                } catch (Exception e) { throw new RuntimeException(e); } });
                c.waitTicks(200);
                String st = c.computeOnClient(mc -> { try {
                    String o = "item=" + get("item") + " advice=" + get("advice") + " problem=" + get("problem") + " clip=" + mc.keyboardHandler.getClipboard();
                    if (get("problem") != null && !n.equals("griffin")) { inject(mc, n.equals("chalice") ? "chal.json" : "hyp.json"); o += "\nINJECTED " + get("advice") + " clip=" + mc.keyboardHandler.getClipboard(); }
                    return o; } catch (Exception e) { throw new RuntimeException(e); } });
                System.out.println("PRICECHECK " + n + ": " + st);
                c.waitTicks(5); c.takeScreenshot("price-" + n);
            }
        }
    }
}

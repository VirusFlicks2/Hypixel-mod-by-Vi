package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import vi.modid.bazaar.BazaarOrders;
import vi.modid.core.*;
import vi.modid.mining.BazaarPrices;
import vi.modid.skyblock.ItemPricer;
import java.util.*;
public class BazaarShot implements FabricClientGameTest {
    static ItemStack item(Item i, String name, String... lore) {
        var s = new ItemStack(i); s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        s.set(DataComponents.LORE, new ItemLore(Arrays.stream(lore).map(l -> (Component) Component.literal(l)).toList())); return s;
    }
    ClientGameTestContext c; TestSingleplayerContext w; StringBuilder bad = new StringBuilder();
    void chat(String s) { w.getServer().runCommand("tellraw @a {text:\"" + s + "\"}"); c.waitTicks(4); }
    void open(String title, Map<Integer, ItemStack> items) {
        w.getServer().runOnServer(s -> {
            var box = new SimpleContainer(54); items.forEach(box::setItem);
            s.getPlayerList().getPlayers().get(0).openMenu(new SimpleMenuProvider((id, inv, p) -> new ChestMenu(MenuType.GENERIC_9x6, id, inv, box, 6), Component.literal(title)));
        });
        c.waitTicks(25);
    }
    void close() { c.runOnClient(mc -> mc.player.closeContainer()); c.waitTicks(8); }
    @SuppressWarnings("unchecked") List<BazaarOrders.Order> orders() {
        return c.computeOnClient(mc -> { try {
            var f = Class.forName("vi.modid.client.BazaarOrdersClient").getDeclaredField("saved"); f.setAccessible(true); var s = f.get(null);
            var o = s.getClass().getDeclaredField("orders"); o.setAccessible(true); return List.copyOf((List<BazaarOrders.Order>) o.get(s));
        } catch (Exception e) { throw new RuntimeException(e); } });
    }
    void check(String what, boolean ok) { System.out.println("BZCHECK " + (ok ? "ok " : "FAIL ") + what + " " + orders()); if (!ok) bad.append("\n").append(what); }
    BazaarOrders.Order order(String name) { return orders().stream().filter(o -> o.name.equals(name)).findFirst().orElse(null); }
    static String n(double d) { return String.format(Locale.ROOT, "%,.1f", d); }
    @Override public void runTest(ClientGameTestContext c) {
        this.c = c;
        try (var w = c.worldBuilder().create()) {
            this.w = w;
            w.getServer().runCommand("time set noon"); c.waitTicks(40);
            c.runOnClient(mc -> { mc.getWindow().setWindowed(1280, 720); Features.MOD_SETTINGS.testMode.set(true);
                mc.getConnection().getListedOnlinePlayers().forEach(p -> p.setTabListDisplayName(Component.literal("Area: Hub"))); });
            c.waitTicks(10); c.runOnClient(mc -> { mc.options.guiScale().set(2); mc.resizeGui(); ItemPricer.tickShared(); });
            for (int i = 0; i < 60 && !c.computeOnClient(mc -> ItemPricer.pricesLoaded() && ItemPricer.items().loaded()); i++) { c.runOnClient(mc -> ItemPricer.tickShared()); c.waitTicks(20); }
            String names = new String(BazaarShot.class.getResourceAsStream("/names.txt").readAllBytes(), "UTF-8");
            var missing = c.computeOnClient(mc -> { try { var m = Class.forName("vi.modid.client.BazaarOrdersClient").getDeclaredMethod("id", String.class); m.setAccessible(true);
                var out = new ArrayList<String>(); for (String s : names.split("\n")) if (m.invoke(null, s) == null) out.add(s); return out; } catch (Exception e) { throw new RuntimeException(e); } });
            System.out.println("BZCHECK names without an id: " + missing);
            double sell = c.computeOnClient(mc -> ItemPricer.bazaar().price("ENCHANTED_MITHRIL", true)), buy = c.computeOnClient(mc -> ItemPricer.bazaar().price("ENCHANTED_DIAMOND", false));
            System.out.println("BZCHECK live prices " + sell + " " + buy);
            c.runOnClient(mc -> vi.modid.client.BazaarOrdersClient.preview()); c.waitTicks(5); c.takeScreenshot("bazaar-1-preview"); c.waitTicks(80);
            // an offer placed in chat after its confirm menu, far above the market, and one that stays the best
            double high = Math.round(sell * 12) / 10.0, low = Math.round(sell * 2) / 10.0;
            open("Confirm Sell Offer", Map.of(13, item(Items.DIAMOND, "Sell Offer", "Price per unit: " + n(high) + " coins")));
            close(); chat("[Bazaar] Sell Offer Setup! 64x Enchanted Mithril for " + String.format(Locale.ROOT, "%,.0f", high * 64 * 0.99) + " coins.");
            check("confirm price used", order("Enchanted Mithril") != null && order("Enchanted Mithril").price == high);
            // the menu adds the others
            var box = new HashMap<Integer, ItemStack>();
            box.put(10, item(Items.DIAMOND, "SELL Enchanted Mithril", "Worth 1M coins", "", "Offer amount: 64x", "Filled: 0/64 (0%)", "", "Price per unit: " + n(high) + " coins"));
            box.put(11, item(Items.DIAMOND, "BUY Enchanted Diamond", "Order amount: 1,024x", "Price per unit: " + n(buy * 0.5) + " coins"));
            box.put(12, item(Items.FEATHER, "SELL Griffin Feather", "Offer amount: 5x", "Price per unit: 0.3 coins"));
            box.put(49, item(Items.ARROW, "Go Back", "To Bazaar"));
            open("Your Bazaar Orders", box); check("menu read", orders().size() == 3); close();
            boolean told = false;
            for (int i = 0; i < 100 && !told; i++) { c.waitTicks(20); told = order("Enchanted Mithril").told && order("Enchanted Diamond").told; }
            c.takeScreenshot("bazaar-2-beaten");
            check("both told", told); check("best one not told", !order("Griffin Feather").told);
            System.out.println("BZCHECK book " + BazaarPrices.book("ENCHANTED_MITHRIL").sellOffers().subList(0, 3) + " age " + (System.currentTimeMillis() - BazaarPrices.booksAt()));
            c.waitTicks(80);
            chat("[Bazaar] Your Sell Offer for 64x Enchanted Mithril was filled!"); chat("[Bazaar] Your Buy Order for 1,024x Enchanted Diamond was filled!"); c.waitTicks(45);
            c.takeScreenshot("bazaar-3-filled"); c.waitTicks(80);
            chat("[Bazaar] Claimed 1,000 coins from selling 64x Enchanted Mithril at " + n(high) + " each!"); check("claimed", orders().size() == 2);
            // in a dungeon it waits
            c.runOnClient(mc -> mc.getConnection().getListedOnlinePlayers().forEach(p -> p.setTabListDisplayName(Component.literal("Dungeon: Catacombs")))); c.waitTicks(40);
            chat("[Bazaar] Your Sell Offer for 5x Griffin Feather was filled!"); c.waitTicks(80); c.takeScreenshot("bazaar-4-dungeon");
            c.runOnClient(mc -> mc.getConnection().getListedOnlinePlayers().forEach(p -> p.setTabListDisplayName(Component.literal("Area: Hub")))); c.waitTicks(145); c.takeScreenshot("bazaar-5-after");
            open("Your Bazaar Orders", Map.of(49, item(Items.ARROW, "Go Back"))); check("empty menu clears", orders().isEmpty()); close();
            c.runOnClient(mc -> mc.setScreenAndShow(new vi.modid.client.gui.SkyHubScreen())); c.waitTicks(10); c.takeScreenshot("bazaar-6-menu"); c.runOnClient(mc -> mc.setScreenAndShow(null));
            if (!bad.isEmpty()) throw new AssertionError(bad);
        } catch (java.io.IOException e) { throw new RuntimeException(e); }
    }
}

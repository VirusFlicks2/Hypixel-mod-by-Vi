package vi.modid.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import vi.modid.alerts.Alerts;
import vi.modid.bazaar.AlertLogic;
import vi.modid.bazaar.BazaarItems;
import vi.modid.bazaar.BazaarOrders;
import vi.modid.bazaar.BazaarOrders.Order;
import vi.modid.bazaar.BazaarOrders.Verdict;
import vi.modid.bazaar.BazaarOrdersFeature;
import vi.modid.core.Features;
import vi.modid.core.Profiles;
import vi.modid.core.SafeFiles;
import vi.modid.mining.BazaarPrices;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.ItemPricer;
import vi.modid.skyblock.SkyBlockLocation;
import vi.modid.skyblock.Text;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static vi.modid.hud.Panel.*;

/**
 * Keeps your Bazaar orders per SkyBlock profile (skyhub_bazaar_orders.json), compares them with the live order book and
 * gives the alerts. The orders are kept up to date even while the feature is off, so turning it on starts out right.
 */
public final class BazaarOrdersClient {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE = "skyhub_bazaar_orders.json";
    /** Fills this close together become one alert. */
    private static final long GATHER_MS = 1_500;
    /** A run or boss fight only counts as over after this long, as the sidebar can blink. */
    private static final long FREE_MS = 5_000;
    private static final int MAX_LINES = 5;

    private static final class Saved { List<Order> orders = new ArrayList<>(); }

    /** An order that was beaten, and the better price. */
    private record Beaten(Order order, double best) {}

    private static BazaarOrdersFeature feature;
    private static Saved saved = new Saved();
    private static final List<Order> FILLS = new ArrayList<>(); // filled, not told yet
    private static long firstFill, busyAt, checkedAt;
    private static boolean fillsWaited;
    private static int ticks;
    private static BazaarOrders.Confirm confirm;
    private static String menuSeen = "", menuDone = "";
    private static final Map<String, String> IDS = new HashMap<>(); // item name -> Bazaar id
    private static boolean idsHaveItemList;
    private static int idsFrom;

    private BazaarOrdersClient() {}

    public static void register(BazaarOrdersFeature f) {
        feature = f;
        Profiles.store(BazaarOrdersClient::save, BazaarOrdersClient::load);
        ChatFeed.register((message, overlay) -> {
            if (!overlay) onChat(Text.strip(message.getString()));
        });
        ClientTickEvents.END_CLIENT_TICK.register(BazaarOrdersClient::tick);
    }

    private static void load() {
        Saved read = SafeFiles.readJson(Profiles.file(FILE), GSON, Saved.class, SkyHubClient.LOGGER);
        saved = read == null || read.orders == null ? new Saved() : read;
        saved.orders.removeIf(o -> o == null || o.name == null);
        FILLS.clear();
        menuDone = "";
    }

    private static void save() {
        Path file = Profiles.file(FILE);
        try {
            SafeFiles.write(file, GSON.toJson(saved));
        } catch (IOException e) {
            SkyHubClient.LOGGER.warn("Could not save {}", file, e);
        }
    }

    private static void log(String text, Object... args) {
        if (feature.debug.get()) SkyHubClient.LOGGER.info("[bazaar orders] " + text, args);
    }

    private static void onChat(String line) {
        if (!line.startsWith("[Bazaar]") || StonksReminderClient.onAlpha()) return;
        long now = System.currentTimeMillis();
        BazaarOrders.Event e = BazaarOrders.chat(saved.orders, line, confirm, Features.MOD_SETTINGS.taxFraction(), now);
        log("chat '{}' -> {}", line, e == null ? "ignored" : e.type() + " " + e.order());
        if (e == null) return;
        if (e.type() == BazaarOrders.Type.PLACED) confirm = null;
        if (e.type() == BazaarOrders.Type.FILLED && feature.isEnabled() && feature.filled.get()) {
            if (FILLS.isEmpty()) firstFill = now;
            FILLS.add(e.order());
        }
        save();
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null) return;
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> menu) readMenu(menu);
        else menuSeen = menuDone = "";
        if (++ticks % 20 != 0) return;
        String island = SkyBlockLocation.island();
        boolean on = feature.isEnabled() && !island.isEmpty() && !StonksReminderClient.onAlpha();
        if (!feature.isEnabled()) FILLS.clear();
        long now = System.currentTimeMillis();
        if (!on || !feature.undercut.get() || saved.orders.stream().noneMatch(o -> BazaarOrders.open(o, now))) {
            BazaarPrices.watch(Set.of(), 0);
            if (!on) return;
        } else watch(now);
        if (feature.holdInRuns.get() && StonksReminderClient.busy(mc, island)) busyAt = now;
        if (feature.holdInRuns.get() && now - busyAt < FREE_MS) {
            fillsWaited |= !FILLS.isEmpty();
            return; // an order that is beaten now is told afterwards, if it still is
        }
        if (!FILLS.isEmpty() && now - firstFill >= GATHER_MS) {
            filled(List.copyOf(FILLS), fillsWaited);
            FILLS.clear();
            fillsWaited = false;
        }
        if (feature.undercut.get()) check(now);
    }

    // ------------------------------------------------------------------ prices

    private static void watch(long now) {
        ItemPricer.tickShared();
        Set<String> ids = new HashSet<>();
        for (Order o : saved.orders) if (BazaarOrders.open(o, now)) {
            String id = id(o.name);
            if (id != null) ids.add(id);
        }
        BazaarPrices.watch(ids, Math.round(feature.every.get() * 1000));
    }

    /** The Bazaar id behind a name in chat or a menu, or null if it is not known (yet). */
    static String id(String name) {
        BazaarPrices bz = ItemPricer.bazaar();
        if (!bz.isLoaded()) return null;
        boolean items = ItemPricer.items().loaded();
        if (items != idsHaveItemList || idsFrom != bz.ids().size()) {
            idsHaveItemList = items;
            idsFrom = bz.ids().size();
            IDS.clear();
            for (String id : bz.ids()) IDS.put(Text.norm(BazaarItems.name(id)), id);
        }
        String id = IDS.get(Text.norm(name));
        if (id == null) id = IDS.get(Text.norm(name + " (Enchanted Book)"));
        if (id != null) return id;
        id = ItemPricer.idFor(name);
        return bz.ids().contains(id) ? id : null;
    }

    private static void check(long now) {
        long dataAt = BazaarPrices.booksAt();
        if (dataAt == checkedAt) return;
        checkedAt = dataAt;
        long again = Math.round(feature.again.get() * 60_000);
        List<Beaten> beaten = new ArrayList<>();
        boolean changed = false;
        for (Order o : List.copyOf(saved.orders)) {
            if (!BazaarOrders.open(o, now)) continue;
            String id = id(o.name);
            boolean told = o.told;
            double slack = o.slack;
            Verdict v = BazaarOrders.judge(o, saved.orders, id == null ? null : BazaarPrices.book(id), dataAt, now);
            if (BazaarOrders.tell(o, v, now, again)) beaten.add(new Beaten(o, v.best()));
            changed |= told != o.told || slack != o.slack;
            log("{} ({}) -> {} {}", o, id, v.state(), v.best());
        }
        if (changed) save();
        if (!beaten.isEmpty()) beaten(beaten);
    }

    // ------------------------------------------------------------------ menus

    private static void readMenu(AbstractContainerScreen<?> menu) {
        String title = Text.strip(menu.getTitle().getString());
        boolean orders = title.endsWith("Bazaar Orders");
        if (!orders && !title.startsWith("Confirm ") || ticks % 5 != 0) return;
        List<Slot> slots = menu.getMenu().slots;
        List<BazaarOrders.Seen> seen = new ArrayList<>();
        boolean complete = true, any = false;
        StringBuilder all = new StringBuilder(title);
        for (int i = 0; i < slots.size() - 36; i++) { // 36 = your own inventory
            ItemStack stack = slots.get(i).getItem();
            if (stack.isEmpty()) continue;
            any = true;
            String name = Text.name(stack);
            List<String> lore = Text.lore(stack);
            if (!orders) {
                double price = BazaarOrders.priceLine(lore);
                if (price > 0) confirm = new BazaarOrders.Confirm(title.contains("Buy"), price, System.currentTimeMillis());
                if (!lore.isEmpty()) all.append('|').append(name).append(lore);
                continue;
            }
            BazaarOrders.Seen s = BazaarOrders.menu(name, lore);
            if (s != null) seen.add(s);
            else if (BazaarOrders.unread(name, lore) || name.contains("Next Page") || name.contains("Previous Page")) complete = false;
            if (s != null || !lore.isEmpty()) all.append('|').append(name).append(lore);
        }
        String now = all.toString();
        boolean settled = any && now.equals(menuSeen); // the same twice, so it is not still filling up
        menuSeen = now;
        if (!settled || now.equals(menuDone)) return;
        menuDone = now;
        log("menu {}", now);
        if (!orders || StonksReminderClient.onAlpha()) return;
        if (BazaarOrders.sync(saved.orders, seen, complete, System.currentTimeMillis())) save();
        log("menu had {} orders, complete {}: {}", seen.size(), complete, saved.orders);
    }

    // ------------------------------------------------------------------ alerts

    private static String what(Order o) { return Text.count(o.amount) + "x " + o.name; }

    /** Hypixel already says it in chat, so there is a line of ours only when the alert had to wait. */
    private static void filled(List<Order> fills, boolean waited) {
        if (feature.screen.get()) Alerts.show(fills.size() > 1 ? fills.size() + " Bazaar orders filled!"
                : (fills.getFirst().buy ? "Bought " : "Sold ") + what(fills.getFirst()) + "!", GREEN, false);
        if (feature.sound.get()) Alerts.ding(1.5f);
        if (!waited || !feature.chat.get()) return;
        for (int i = 0; i < Math.min(MAX_LINES, fills.size()); i++) {
            Order o = fills.get(i);
            Chat.say("§aYour " + o.kind() + " for §f" + what(o) + "§a was filled.");
        }
        more(fills.size());
    }

    private static void beaten(List<Beaten> list) {
        Order first = list.getFirst().order();
        boolean buys = list.stream().allMatch(b -> b.order().buy), sells = list.stream().noneMatch(b -> b.order().buy);
        String how = buys ? "outbid" : sells ? "undercut" : "beaten";
        if (feature.screen.get()) Alerts.show(list.size() > 1 ? list.size() + " Bazaar orders " + how + "!"
                : first.name + " " + how + "!", GOLD, false);
        if (feature.sound.get()) Alerts.ding(0.8f);
        if (!feature.chat.get()) return;
        for (int i = 0; i < Math.min(MAX_LINES, list.size()); i++) {
            Order o = list.get(i).order();
            double best = list.get(i).best();
            Chat.say(Component.literal("§eYour " + o.kind() + " for §f" + what(o) + "§e was " + (o.buy ? "outbid" : "undercut")
                    + " by §6" + AlertLogic.formatPrice(Math.abs(best - o.price)) + "§e. Best price now: §6"
                    + AlertLogic.formatPrice(best) + "§e. ").append(openOrders()));
        }
        more(list.size());
    }

    private static void more(int count) {
        if (count > MAX_LINES) Chat.say("§7...and " + (count - MAX_LINES) + " more.");
    }

    private static Component openOrders() {
        String command = "/managebazaarorders";
        return Component.literal("§e§l[Open Orders]").withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to run " + command + " (needs a Booster Cookie)"))));
    }

    /** Called by the "Show" button. */
    public static void preview() {
        Order sold = new Order(), mine = new Order();
        sold.name = "Griffin Feather";
        sold.amount = 64;
        mine.name = "Enchanted Mithril";
        mine.amount = 1024;
        mine.buy = true;
        mine.price = 2375.9;
        filled(List.of(sold), false);
        beaten(List.of(new Beaten(mine, 2376)));
    }
}

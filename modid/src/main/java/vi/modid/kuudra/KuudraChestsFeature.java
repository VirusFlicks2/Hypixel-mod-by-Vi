package vi.modid.kuudra;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vi.modid.alerts.Alerts;
import vi.modid.client.Chat;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Features;
import vi.modid.core.Profiles;
import vi.modid.core.SafeFiles;
import vi.modid.core.Setting;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.hud.Panel;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.ItemPricer;
import vi.modid.skyblock.LowestBinPrices;
import vi.modid.skyblock.Text;

import java.io.IOException;
import java.util.List;

import static vi.modid.hud.Panel.*;

/** Kuudra Chests: how many unopened runs you have of the 60 Hypixel keeps, and what the open reward chest is worth. Display only. */
public class KuudraChestsFeature extends Feature {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    private static final String FILE = "skyhub_kuudra_chests.json";

    public final Setting.Bool counter = add(new Setting.Bool("counter", "Count Unopened Chests (limit 60)", true));
    public final Setting.Slider warnAt = add(new Setting.Slider("warn_at", "Alert From This Many", 55, 10, 60, 1));
    public final Setting.Bool value = add(new Setting.Bool("value", "Value Of The Chest You Have Open", true));
    private final Setting.Group layout = add(new Setting.Group("layout", "Counter Position & Size"));
    public final Setting.Slider x = in(layout, new Setting.Slider("x", "Counter X (%)", 0, 0, 100, 1));
    public final Setting.Slider y = in(layout, new Setting.Slider("y", "Counter Y (%)", 10, 0, 100, 1));
    public final Setting.Slider scale = in(layout, new Setting.Slider("scale", "Counter Size", 1.0, 0.5, 3.0, 0.1));
    private final Setting.Group valueLayout = add(new Setting.Group("value_layout", "Chest Value Position & Size"));
    public final Setting.Slider vx = in(valueLayout, new Setting.Slider("value_x", "Chest Value X (%)", 90, 0, 100, 1));
    public final Setting.Slider vy = in(valueLayout, new Setting.Slider("value_y", "Chest Value Y (%)", 30, 0, 100, 1));
    public final Setting.Slider vscale = in(valueLayout, new Setting.Slider("value_scale", "Chest Value Size", 1.0, 0.5, 3.0, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Kuudra Chest Count (debug)", false));

    private final ChestCount chests = new ChestCount();
    private final KuudraChestReader reader = new KuudraChestReader();
    private KuudraChestLogic.Chest open;
    private long lastChange;
    private ItemStack icon;

    public KuudraChestsFeature() {
        super("kuudra_chests", "Kuudra Chests",
                "Counts your unopened Kuudra chests toward the limit of 60, and shows what the open chest is worth.",
                Category.COMBAT, "Kuudra");
    }

    private <S extends Setting<?>> S in(Setting.Group g, S s) { s.setGroup(g); return add(s); }

    public void install() {
        Profiles.store(this::save, () -> {
            Integer saved = SafeFiles.readJson(Profiles.file(FILE), new Gson(), Integer.class, LOGGER);
            chests.count = saved == null ? 0 : Math.max(0, Math.min(ChestCount.MAX, saved));
        });
        KuudraRun.onEnd((tier, ms, completed) -> {
            if (!isEnabled() || !counter.get()) return;
            chests.runEnded();
            changed("run ended");
            if (chests.count >= warnAt.get()) Alerts.show("Kuudra chests: " + chests.count + "/60", chests.count >= ChestCount.MAX ? RED : ORANGE, true);
        });
        ChatFeed.register((message, overlay) -> {
            if (overlay || !isEnabled() || !counter.get()) return;
            KuudraChestLogic.Type type = KuudraChestLogic.typeOfLine(Text.strip(message.getString()));
            if (type == null) return;
            chests.opened(type, System.currentTimeMillis());
            changed("opened a " + type + " chest");
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        HudManager.register(new HudWidget("Kuudra Chest Count", x, y, scale,
                () -> isEnabled() && counter.get() && (KuudraRun.logic().inHollow(System.currentTimeMillis())
                        || lastChange > 0 && System.currentTimeMillis() - lastChange < 300_000),
                preview -> {
                    int n = preview ? 41 : chests.count;
                    return KuudraFight.bigText("Kuudra chests: " + n + "/60", n >= ChestCount.MAX ? RED : n >= warnAt.get() ? ORANGE : WHITE);
                }));
        HudManager.register(new HudWidget("Kuudra Chest Value", vx, vy, vscale, () -> isEnabled() && value.get() && open != null, this::panel).interactive());
    }

    private void changed(String why) {
        lastChange = System.currentTimeMillis();
        save();
        if (debug.get()) LOGGER.info("[kuudra count] {}: {} of 60", why, chests.count);
    }

    private void save() {
        try {
            SafeFiles.write(Profiles.file(FILE), String.valueOf(chests.count));
        } catch (IOException e) {
            LOGGER.warn("Could not save the Kuudra chest count", e);
        }
    }

    private void tick(Minecraft mc) {
        open = null;
        if (!isEnabled()) return;
        if (value.get() && reader.tick(mc, false, (chest, kismet) -> {})) {
            open = reader.open();
            ItemPricer.tickShared();
            LowestBinPrices.SHARED.tick();
        }
        int[] page = counter.get() && mc.gui.screen() instanceof AbstractContainerScreen<?> cs ? ChestCount.page(Text.strip(cs.getTitle().getString())) : null;
        if (page == null) {
            chests.menuClosed();
            return;
        }
        List<Slot> slots = ((AbstractContainerScreen<?>) mc.gui.screen()).getMenu().slots;
        int runs = 0, filled = 0;
        for (Slot s : slots) {
            if (s.container instanceof Inventory || s.getItem().isEmpty()) continue;
            filled++;
            if (ChestCount.RUN_SLOTS.contains(s.index) && ChestCount.waiting(Text.name(s.getItem()), Text.lore(s.getItem()))) runs++;
        }
        if (filled == 0) return; // not arrived yet
        int before = chests.count;
        if (chests.menu(page, runs, System.currentTimeMillis())) {
            changed("counted in the menu");
            Chat.say("Kuudra chests counted: §e" + before + "§r to §a" + chests.count + "§r of 60");
        }
    }

    private HudWidget.Content panel(boolean preview) {
        if (icon == null) icon = new ItemStack(Items.CHEST);
        if (preview) {
            Panel p = new Panel("Paid Chest", GOLD, icon).tag("Infernal", null);
            p.line("Crimson Essence x1,650", LABEL, "2.31M", GOLD, "", GRAY);
            p.line("Aurora Chestplate", LABEL, "4.10M", GOLD, "", GRAY);
            p.divider();
            p.line("Key (est.)", LABEL, "-2.94M", RED, "", GRAY);
            return p.line("Profit", LABEL, "3.47M", GREEN, "", GRAY).build();
        }
        KuudraChestLogic.Chest c = open;
        if (c == null) return null;
        KuudraProfitFeature profit = Features.KUUDRA_PROFIT;
        Panel p = new Panel(c.type() == KuudraChestLogic.Type.FREE ? "Free Chest" : "Paid Chest", GOLD, icon);
        if (!c.tier().equals("?")) p.tag(c.tier(), null);
        double total = 0;
        for (KuudraChestLogic.Item i : c.items()) {
            KuudraChestLogic.Value v = profit.worth(List.of(i));
            total += v.coins();
            p.line(i.name() + (i.count() > 1 ? " x" + Text.count(i.count()) : ""), LABEL,
                    v.unpriced() > 0 ? "no price" : Text.coins(v.coins()), v.unpriced() > 0 ? GRAY : GOLD, "", GRAY);
        }
        if (c.items().isEmpty()) return p.note("Loading...", GRAY).build();
        p.divider();
        KuudraChestLogic.Value key = profit.key(c);
        if (key != null) {
            p.line("Key (est.)", LABEL, key.unpriced() > 0 ? "no price" : Text.coins(-key.coins()), RED, "", GRAY);
            total -= key.coins();
        }
        else if (c.type() == KuudraChestLogic.Type.PAID) p.note("Key cost not known", GRAY);
        p.line(key == null ? "Worth" : "Profit", LABEL, Text.coins(total), total < 0 ? RED : GREEN, "", GRAY);
        if (!ItemPricer.pricesLoaded()) p.note(ItemPricer.priceStatus(), GRAY);
        return p.build();
    }
}

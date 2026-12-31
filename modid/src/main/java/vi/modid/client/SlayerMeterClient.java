package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import vi.modid.alerts.Alerts;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.hud.Panel;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.Sidebar;
import vi.modid.skyblock.Text;
import vi.modid.slayer.SlayerMeterFeature;
import vi.modid.slayer.SlayerMeterFeature.Meter;
import vi.modid.slayer.SlayerType;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static vi.modid.hud.Panel.*;

/** Which slayer you are doing, the chat and menu reading, and the panel for {@link SlayerMeterFeature}. */
public final class SlayerMeterClient {
    private static final Pattern OF = Pattern.compile("([\\d,]+(?:\\.\\d+)?[kKmM]?)\\s*/\\s*([\\d,]+(?:\\.\\d+)?[kKmM]?)");
    private static final long SHOW_AFTER_MS = 120_000;

    private static SlayerMeterFeature feature;
    private static SlayerType doing, shown;
    private static long shownAt;
    private static int ticks;

    private SlayerMeterClient() {}

    public static void register(SlayerMeterFeature f) {
        feature = f;
        ClientTickEvents.END_CLIENT_TICK.register(SlayerMeterClient::tick);
        ChatFeed.register((message, overlay) -> {
            if (overlay || !feature.isEnabled()) return;
            String line = Text.strip(message.getString());
            if (!line.contains("RNG Meter") && !line.contains("Slayer LVL")) return;
            SlayerType t = feature.onChat(line, doing != null ? doing : shown);
            if (feature.debug.get()) SkyHubClient.LOGGER.info("[slayer meter] chat '{}' -> {}", line, t);
            if (t == null) return;
            show(t);
            Meter m = feature.meter(t);
            if (feature.fullAlert.get() && line.contains("Stored XP") && m.required > 0 && m.stored + Math.max(1, m.lastGain) >= m.required)
                Alerts.show("Next boss fills the RNG meter!", GOLD, true);
        });
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!feature.isEnabled() || !(screen instanceof AbstractContainerScreen<?> menu)) return;
            String title = Text.strip(menu.getTitle().getString());
            if (!title.contains("RNG Meter") || title.contains("Catacombs")) return;
            int[] n = {0};
            ScreenEvents.afterTick(screen).register(s -> { if (++n[0] % 5 == 0) read(menu, title); }); // its items come later
        });
        HudManager.register(new HudWidget("Slayer RNG Meter", f.x, f.y, f.scale,
                () -> f.isEnabled() && f.showPanel.get() && (doing != null || shown != null && System.currentTimeMillis() - shownAt < SHOW_AFTER_MS),
                SlayerMeterClient::panel)
                .where(HudWidget.Where.SLAYER, HudWidget.Where.RIFT).when(HudWidget.When.SLAYER));
    }

    /** The slayer of the quest on your sidebar, or null. */
    public static SlayerType doing() { return doing; }

    private static void show(SlayerType t) {
        shown = t;
        shownAt = System.currentTimeMillis();
    }

    /** Runs with the feature off too: Mini-Boss Alerts asks which slayer you are doing. */
    private static void tick(Minecraft mc) {
        if (++ticks % 10 != 0) return;
        doing = null;
        if (mc.player == null || mc.level == null) return;
        List<String> lines = Sidebar.lines(mc);
        for (int i = 0; i + 1 < lines.size(); i++)
            if (lines.get(i).equalsIgnoreCase("Slayer Quest")) doing = SlayerType.of(lines.get(i + 1));
        if (doing != null) show(doing);
    }

    /** The menu item with "Selected Drop", the drop's name on the line under it, and "stored/needed". */
    private static void read(AbstractContainerScreen<?> menu, String title) {
        for (Slot slot : menu.getMenu().slots) {
            ItemStack stack = slot.getItem();
            List<String> lore = Text.lore(stack);
            int at = -1;
            for (int i = 0; i < lore.size() && at < 0; i++) if (lore.get(i).startsWith("Selected Drop")) at = i;
            if (at < 0) continue;
            String item = "";
            long stored = -1, required = -1;
            for (int i = at + 1; i < lore.size(); i++) {
                String l = lore.get(i);
                if (item.isEmpty()) { item = l; continue; }
                Matcher m = OF.matcher(l);
                if (m.find()) { stored = Text.amount(m.group(1)); required = Text.amount(m.group(2)); break; }
            }
            SlayerType t = SlayerType.named(title);
            if (t == null) t = SlayerType.named(Text.name(stack) + " " + String.join(" ", lore.subList(0, at)));
            if (feature.debug.get() && ticks % 20 < 5) SkyHubClient.LOGGER.info("[slayer meter] menu '{}' item '{}' lore {}", title, Text.name(stack), lore);
            if (t == null || item.isEmpty() || required <= 0) continue;
            feature.onMenu(t, item, stored, required);
            show(t);
            return;
        }
    }

    private static HudWidget.Content panel(boolean preview) {
        Meter m;
        String name;
        if (preview) {
            m = new Meter();
            m.item = "Judgement Core"; m.stored = 612_000; m.required = 885_000; m.lastGain = m.lastLevelGain = 1_500; m.level = 8; m.nextLevelXp = 240_000;
            name = "Voidgloom";
        } else {
            SlayerType t = doing != null ? doing : shown;
            if (t == null) return null;
            m = feature.meter(t);
            name = t.label;
        }
        Panel p = new Panel(name + " RNG Meter", PURPLE, new ItemStack(Items.EXPERIENCE_BOTTLE));
        if (!m.item.isEmpty()) p.note(m.item, GOLD);
        double full = m.fraction();
        if (full >= 0) {
            p.bar(full, String.format(java.util.Locale.ROOT, "%.1f%%", full * 100), PURPLE);
            long left = Math.max(0, m.required - m.stored);
            p.line("XP left", LABEL, "", WHITE, Text.count(left), WHITE);
            if (m.bosses(left) > 0) p.line("Bosses left", LABEL, "", WHITE, "about " + Text.count(m.bosses(left)), AQUA);
        } else {
            if (m.stored > 0) p.line("Stored XP", LABEL, "", WHITE, Text.count(m.stored), WHITE);
            p.note("Open the RNG meter menu once", GRAY);
        }
        if (feature.showLevel.get() && m.level > 0) {
            p.divider();
            p.line("Slayer level", LABEL, "", WHITE, m.maxed ? m.level + " (max)" : String.valueOf(m.level), WHITE);
            if (m.nextLevelXp > 0) {
                p.line("XP to " + (m.level + 1), LABEL, "", WHITE, Text.count(m.nextLevelXp), WHITE);
                if (m.bossesToLevel() > 0) p.line("Bosses to " + (m.level + 1), LABEL, "", WHITE, "about " + Text.count(m.bossesToLevel()), AQUA);
            }
        }
        return p.build();
    }
}

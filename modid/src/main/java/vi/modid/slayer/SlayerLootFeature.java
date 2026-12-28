package vi.modid.slayer;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import vi.modid.core.Category;
import vi.modid.core.ConfigManager;
import vi.modid.core.Feature;
import vi.modid.core.Setting;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.hud.Panel;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.ItemPricer;
import vi.modid.skyblock.Sidebar;
import vi.modid.skyblock.Text;
import vi.modid.tracker.PeriodLog;
import vi.modid.tracker.ResetArm;
import vi.modid.tracker.TrackerFiles;
import vi.modid.tracker.TrackerUi;
import vi.modid.tracker.Views;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static vi.modid.hud.Panel.*;

/**
 * Slayer Loot Tracker: drops from Hypixel's "RARE DROP!" style chat lines right around a slayer boss kill
 * (see {@link SlayerDrops}), priced from the Bazaar, with bosses per hour and coins per hour.
 *
 * Loot, bosses and time are kept apart for each slayer. The panel follows the slayer on the sidebar, or shows the one
 * picked by clicking its name.
 *
 * Only chat drop lines count, never inventory changes, so moving items or swapping armour can't add loot.
 * Drop line wording (e.g. "RARE DROP! Foul Flesh (+120% ✯ Magic Find)") is from memory; the debug toggle logs them.
 */
public class SlayerLootFeature extends Feature {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    private static final Pattern KILL = Pattern.compile("^(?:NICE! )?SLAYER BOSS SLAIN!?$");

    /** Off hides the panel only; counting depends on isEnabled(), so it keeps going. */
    public final Setting.Bool showPanel = add(new Setting.Bool("show_panel", "Show Panel (off = hidden, still counts)", true));
    public final Setting.Bool showCoins = add(new Setting.Bool("show_coins", "Show Coin Values", true));
    public final Setting.Slider idle = add(TrackerUi.idleSlider());
    public final Setting.Choice view = add(TrackerUi.view("view", Views.SESSION));
    private static final String AUTO = "Auto", ALL = "All Slayers";
    /** Which slayer the panel shows, changed by clicking its name on the panel (so it isn't listed in the menu). */
    public final Setting.Choice shown = add(new Setting.Choice("shown_slayer", "Panel Slayer", slayerOptions(), AUTO));
    private final ResetArm resetArm = new ResetArm();
    public final Setting.Action reset = add(new Setting.Action("reset", "Session Loot (every slayer)", "Reset", this::resetSession));
    public final Setting.Group layout = add(new Setting.Group("layout", "Panel Position & Size"));
    public final Setting.Slider x = inLayout(new Setting.Slider("x", "Panel X (%)", 0, 0, 100, 1));
    public final Setting.Slider y = inLayout(new Setting.Slider("y", "Panel Y (%)", 40, 0, 100, 1));
    public final Setting.Slider scale = inLayout(new Setting.Slider("scale", "Panel Size", 1.0, 0.5, 3.0, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Slayer Drop Lines (debug)", false));

    private final ItemPricer pricer = new ItemPricer();
    private final SlayerDrops filter = new SlayerDrops();
    /** The loot of one slayer. */
    public static class Loot extends PeriodLog.Pile {
        public Map<String, Long> drops = new LinkedHashMap<>();
        public long bosses;

        @Override public void fixNulls() {
            if (drops == null) drops = new LinkedHashMap<>();
            drops.values().removeIf(java.util.Objects::isNull);
        }

        void addAll(Loot o) {
            o.drops.forEach((name, n) -> drops.merge(name, n, Long::sum));
            bosses += o.bosses;
            activeMs += o.activeMs;
        }
    }

    /** Its own loot is what no slayer is known for: everything from before slayers were kept apart. */
    public static final class Pile extends Loot {
        public Map<String, Loot> slayers = new LinkedHashMap<>(); // by SlayerType name

        @Override public void fixNulls() {
            super.fixNulls();
            if (slayers == null) slayers = new LinkedHashMap<>();
            slayers.values().removeIf(java.util.Objects::isNull);
            slayers.values().forEach(Loot::fixNulls);
        }

        /** Where to add for this slayer (null = not known). */
        Loot of(SlayerType t) { return t == null ? this : slayers.computeIfAbsent(t.name(), k -> new Loot()); }

        /** A copy for showing: one slayer, or everything together for null. */
        Loot view(SlayerType t) {
            Loot out = new Loot();
            if (t == null) {
                out.addAll(this);
                slayers.values().forEach(out::addAll);
            } else if (slayers.containsKey(t.name())) out.addAll(slayers.get(t.name()));
            return out;
        }
    }

    /** The slayer on the sidebar, or the last one that was there. */
    private SlayerType current;
    /** The slayer of the last boss that died: its drops can arrive when the next quest is already on the sidebar. */
    private SlayerType killed;
    private final PeriodLog<Pile> log = new PeriodLog<>(Pile::new).timeInto(p -> p.of(current));
    private long lastKill;
    private boolean questOnSidebar;
    private String progress = ""; // the quest's progress line on the sidebar
    private int ticks;
    private ItemStack icon;

    public SlayerLootFeature() {
        super("slayer_loot", "Slayer Loot Tracker",
                "Slayer drops from the RARE DROP! chat lines, with coin value, bosses/hour and coins/hour.",
                Category.COMBAT, "Slayers");
        shown.hide();
    }

    private static List<String> slayerOptions() {
        List<String> out = new ArrayList<>(List.of(AUTO));
        out.addAll(SlayerType.labels());
        out.add(ALL);
        return out;
    }

    /** The slayer the panel shows, null = all together. */
    private SlayerType shownType() { return shown.get().equals(AUTO) ? current : SlayerType.byLabel(shown.get()); }

    private <S extends Setting<?>> S inLayout(S s) { s.setGroup(layout); return add(s); }

    public void install(Path configDir) {
        pricer.init(configDir, "skyhub_slayer_prices.json", new LinkedHashMap<>());
        TrackerFiles.bind(log, "skyhub_slayer_periods.json", Pile.class);
        ChatFeed.register((message, overlay) -> {
            if (overlay || !isEnabled()) return;
            onChat(Text.strip(message.getString()));
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!isEnabled() || mc.player == null) return;
            ItemPricer.tickShared();
            long now = System.currentTimeMillis();
            log.tick(now, TrackerUi.ms(idle), true);
            if (++ticks % 20 != 0) return;
            List<String> lines = Sidebar.lines(mc);
            int quest = -1;
            for (int i = 0; i < lines.size(); i++) if (lines.get(i).equalsIgnoreCase("Slayer Quest")) { quest = i; break; }
            if (quest >= 0 && quest + 1 < lines.size()) onQuest(SlayerType.of(lines.get(quest + 1)));
            questOnSidebar = Sidebar.contains(mc, "Slayer Quest");
            String status = quest >= 0 && quest + 2 < lines.size() ? lines.get(quest + 2) : "";
            // farming towards the boss counts too, or that time is dropped and the per hour numbers come out far too high
            boolean progressed = !status.isEmpty() && !progress.isEmpty() && !status.equals(progress);
            if (!status.isEmpty()) progress = status;
            if (questOnSidebar && (progressed || Sidebar.contains(mc, "Slay the boss"))) log.activity(now);
        });
        HudManager.register(new HudWidget("Slayer Loot", x, y, scale,
                () -> isEnabled() && showPanel.get() && (questOnSidebar || System.currentTimeMillis() - lastKill < 300_000),
                this::panel).interactive().where(HudWidget.Where.SLAYER).when(HudWidget.When.SLAYER));
    }

    private void onQuest(SlayerType type) {
        if (type == null || type == current) return;
        log.flush(); // the time so far belongs to the slayer before
        current = type;
        resetArm.clear();
    }

    void onChat(String s) {
        long now = System.currentTimeMillis();
        if (SlayerDrops.DIED.matcher(s).matches()) killed = current;
        if (KILL.matcher(s).matches()) {
            log.activity(now);
            if (now - lastKill > 5_000) {
                log.add(p -> p.of(killed).bosses++);
            }
            lastKill = now;
            addDrops(filter.accept(s, questOnSidebar, now), now);
            return;
        }
        if (debug.get() && s.contains("DROP!")) LOGGER.info("[slayer loot] '{}' (quest on sidebar: {})", s, questOnSidebar);
        addDrops(filter.accept(s, questOnSidebar, now), now);
    }

    private void addDrops(List<SlayerDrops.Drop> found, long now) {
        for (SlayerDrops.Drop d : found) {
            log.activity(now);
            log.add(p -> p.of(killed).drops.merge(d.name(), d.count(), Long::sum));
        }
    }

    private double value(String name, long n) {
        ItemPricer.Price p = pricer.price(name, true, vi.modid.core.Features.MOD_SETTINGS.taxFraction(), true);
        return p.known() ? p.each() * n : 0;
    }

    /** Coin value and time of one view, for the Profit Summary. */
    public double[] summary(String view) {
        double total = 0;
        Loot all = log.get(view).view(null);
        for (Map.Entry<String, Long> e : all.drops.entrySet()) total += value(e.getKey(), e.getValue());
        return new double[]{total, all.activeMs + log.pendingMs(System.currentTimeMillis())};
    }

    public void resetSession() { log.resetSession(); filter.clear(); lastKill = 0; }

    /** Reset Session on the panel: only the slayer it shows. */
    private void resetShown() {
        SlayerType t = shownType();
        if (t == null) resetSession();
        else log.changeSession(p -> p.slayers.remove(t.name()));
    }

    private void cycleShown() {
        shown.cycle();
        resetArm.clear();
        ConfigManager.save();
    }

    private HudWidget.Content panel(boolean preview) {
        if (icon == null) icon = new ItemStack(Items.GOLD_INGOT);
        SlayerType type = shownType();
        String name = type == null ? ALL : type.label;
        Panel p = new Panel("Slayer Loot", GOLD, icon).tag(shown.get().equals(AUTO) ? "Auto: " + name : name, AQUA, this::cycleShown);
        long now = System.currentTimeMillis();
        String v = view.get();
        Loot pile = log.get(v).view(type);
        // time held back belongs to the slayer you are doing now
        long active = pile.activeMs + (type == null || type == current ? log.pendingMs(now) : 0);
        boolean empty = pile.drops.isEmpty() && pile.bosses == 0 && active == 0;
        if (preview && empty) {
            p.line("Foul Flesh", WHITE, "x14", AQUA, "350k", GOLD);
            p.line("Revenant Catalyst", WHITE, "x1", AQUA, "1.2M", GOLD);
            p.divider();
            p.line("Bosses", LABEL, "9", WHITE, "36/h", AQUA);
            p.line("Total", LABEL, "1.5M", GREEN, "6M/h", AQUA);
            p.line("Time", LABEL, "15m 0s", WHITE, "", GRAY);
        } else if (empty) {
            p.note(type == null ? "No boss drops yet." : "No " + type.label + " drops yet.", GRAY);
        } else {
            double total = 0;
            for (Map.Entry<String, Long> e : pile.drops.entrySet()) {
                double value = value(e.getKey(), e.getValue());
                total += value;
                p.line(e.getKey(), WHITE, "x" + Text.count(e.getValue()), AQUA, showCoins.get() && value > 0 ? Text.coins(value) : "", GOLD);
            }
            p.divider();
            p.line("Bosses", LABEL, String.valueOf(pile.bosses), WHITE, Text.rate(pile.bosses, active, false), AQUA);
            if (showCoins.get() && total > 0) p.line("Total", LABEL, Text.coins(total), GREEN, Text.rate(total, active, true), AQUA);
            p.line("Time", LABEL, Text.duration(active), WHITE, log.paused(now) || type != null && type != current ? "Paused" : "", GRAY);
            if (showCoins.get() && !ItemPricer.pricesLoaded()) p.note(ItemPricer.priceStatus(), GRAY);
        }
        return TrackerUi.footer(p, view, resetArm, this::resetShown).build();
    }
}

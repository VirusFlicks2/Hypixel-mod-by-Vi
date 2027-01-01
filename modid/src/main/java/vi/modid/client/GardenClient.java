package vi.modid.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vi.modid.alerts.Alerts;
import vi.modid.core.Profiles;
import vi.modid.core.SafeFiles;
import vi.modid.core.Setting;
import vi.modid.farming.Composter;
import vi.modid.farming.ComposterFeature;
import vi.modid.farming.Crop;
import vi.modid.farming.CropMilestones;
import vi.modid.farming.CropMilestonesFeature;
import vi.modid.farming.JacobContestFeature;
import vi.modid.farming.JacobContests;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.hud.Panel;
import vi.modid.misc.BuffTimers;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.Sidebar;
import vi.modid.skyblock.SkyBlockLocation;
import vi.modid.skyblock.TabList;
import vi.modid.skyblock.Text;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static vi.modid.hud.Panel.*;

/**
 * Reads the Garden for Jacob's Contest, Crop Milestones and Composter (tab list, sidebar, chat, their menus and the crop
 * counter on your tool) and draws the three panels. The logic is in {@code farming/}.
 */
public final class GardenClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE = "skyhub_garden.json";
    /** Seconds on a new server before its tab list is believed: by then Hypixel has said which profile you are on. */
    private static final int SETTLE_SECONDS = 5;
    private static final long HARVEST_MS = 3_000;

    /** Kept per SkyBlock profile. */
    private static final class Saved {
        CropMilestones.Saved milestones = new CropMilestones.Saved();
        JacobContests.Results contests = new JacobContests.Results();
        Composter.Saved composter = new Composter.Saved();
    }

    /** The contest schedule is the same for everyone, so it is shared. */
    private static final class Schedule { TreeMap<Long, JacobContests.Crops> contests = new TreeMap<>(); }

    private static JacobContestFeature contestF;
    private static CropMilestonesFeature milestoneF;
    private static ComposterFeature composterF;

    private static Path scheduleFile;
    private static Schedule schedule = new Schedule();
    private static String writtenSchedule = "", written = "";
    private static Saved saved = new Saved();
    private static CropMilestones milestones = new CropMilestones(saved.milestones);
    private static JacobContests contests = new JacobContests(schedule.contests, saved.contests);
    private static Composter composter = new Composter(saved.composter);

    private static int ticks, settled;
    private static Object world;
    private static boolean inGarden, composterShown, contestShown;
    private static Crop broken;
    private static long brokenAt, warnedContest;
    private static final Map<String, String> LAST_LOG = new HashMap<>();

    private GardenClient() {}

    public static void register(JacobContestFeature contest, CropMilestonesFeature milestone, ComposterFeature compost, Path configDir) {
        contestF = contest;
        milestoneF = milestone;
        composterF = compost;
        scheduleFile = configDir.resolve("skyhub_contests.json");
        Schedule read = SafeFiles.readJson(scheduleFile, GSON, Schedule.class, LOGGER);
        if (read != null && read.contests != null) {
            schedule = read;
            schedule.contests.values().removeIf(c -> c == null || c.crops == null || c.crops.size() != 3 || c.crops.contains(null));
        }
        Profiles.store(GardenClient::save, GardenClient::load);
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> save());
        ClientTickEvents.END_CLIENT_TICK.register(GardenClient::tick);
        ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
            if (!inGarden || !milestoneF.isEnabled()) return;
            Crop c = crop(state.getBlock(), level.getDefaultClockTime());
            if (c == null) return;
            broken = c;
            brokenAt = System.currentTimeMillis();
        });
        ChatFeed.register((message, overlay) -> { if (!overlay) chat(Text.strip(message.getString())); });

        HudManager.register(new HudWidget("Jacob's Contest", contest.x, contest.y, contest.scale,
                () -> contest.isEnabled() && shows(contest.everywhere), GardenClient::contestPanel)
                .where(HudWidget.Where.ANYWHERE).when(HudWidget.When.ALWAYS));
        HudManager.register(new HudWidget("Crop Milestones", milestone.x, milestone.y, milestone.scale,
                () -> milestone.isEnabled() && inGarden
                        && (!milestone.onlyFarming.get() || milestones.farming(System.currentTimeMillis())), GardenClient::milestonePanel)
                .where(HudWidget.Where.GARDEN).when(HudWidget.When.ALWAYS));
        HudManager.register(new HudWidget("Composter", compost.x, compost.y, compost.scale,
                () -> compost.isEnabled() && shows(compost.everywhere) && (inGarden || composter.seen()), GardenClient::composterPanel)
                .where(HudWidget.Where.ANYWHERE).when(HudWidget.When.ALWAYS));
    }

    private static boolean shows(Setting.Bool everywhere) {
        return inGarden || everywhere.get() && !SkyBlockLocation.island().isEmpty();
    }

    // ------------------------------------------------------------------ files

    private static void load() {
        Saved read = SafeFiles.readJson(Profiles.file(FILE), GSON, Saved.class, LOGGER);
        saved = read == null ? new Saved() : read;
        if (saved.milestones == null) saved.milestones = new CropMilestones.Saved();
        if (saved.contests == null) saved.contests = new JacobContests.Results();
        if (saved.composter == null) saved.composter = new Composter.Saved();
        // a name Gson does not know becomes null, and the maps have to be able to take every crop
        saved.milestones.crops = clean(saved.milestones.crops);
        saved.milestones.rough = clean(saved.milestones.rough);
        saved.contests.best = clean(saved.contests.best);
        if (saved.composter.upgrades == null) saved.composter.upgrades = new HashMap<>();
        milestones = new CropMilestones(saved.milestones);
        contests = new JacobContests(schedule.contests, saved.contests);
        composter = new Composter(saved.composter);
        written = GSON.toJson(saved);
        settled = 0;
    }

    private static <V> Map<Crop, V> clean(Map<Crop, V> read) {
        Map<Crop, V> out = new EnumMap<>(Crop.class);
        if (read != null) read.forEach((c, v) -> { if (c != null && v != null) out.put(c, v); });
        return out;
    }

    private static void save() {
        written = write(Profiles.file(FILE), GSON.toJson(saved), written);
        writtenSchedule = write(scheduleFile, GSON.toJson(schedule), writtenSchedule);
    }

    private static String write(Path file, String json, String before) {
        if (json.equals(before)) return before;
        try {
            SafeFiles.write(file, json);
            return json;
        } catch (IOException e) {
            LOGGER.warn("Could not save {}", file, e);
            return before;
        }
    }

    // ------------------------------------------------------------------ reading

    private static boolean anyOn() { return contestF.isEnabled() || milestoneF.isEnabled() || composterF.isEnabled(); }

    private static void tick(Minecraft mc) {
        ticks++;
        if (!anyOn() || mc.player == null || mc.level == null || onAlpha()) {
            inGarden = false;
            settled = 0;
            return;
        }
        if (mc.level != world) {
            world = mc.level;
            settled = 0;
            inGarden = composterShown = contestShown = false;
            broken = null;
            milestones.forgetTools();
        }
        long now = System.currentTimeMillis();
        if (inGarden && settled >= SETTLE_SECONDS && milestoneF.isEnabled()) readTool(mc, now);
        if (ticks % 10 == 0 && mc.gui.screen() instanceof AbstractContainerScreen<?> menu) readMenu(menu);
        if (ticks % 20 != 0) return;

        inGarden = SkyBlockLocation.islandNow().equalsIgnoreCase("Garden") && !visiting(mc);
        if (settled < SETTLE_SECONDS) settled++;
        else if (inGarden) readTab(mc, now);
        if (contestF.isEnabled() && !SkyBlockLocation.island().isEmpty()) {
            List<String> side = Sidebar.lines(mc);
            contests.sidebar(side, now);
            int at = side.indexOf("Jacob's Contest");
            if (at >= 0) log(contestF.debug, "jacob", "sidebar", String.join(" | ", side.subList(at, Math.min(side.size(), at + 5))));
            contestAlert(now);
        }
        if (composterF.isEnabled() && !SkyBlockLocation.island().isEmpty()) composterAlert(now);
        if (ticks % 600 == 0) {
            contests.forgetOld(now);
            save();
        }
    }

    /** The Alpha server's profiles are copies with the same ID. */
    private static boolean onAlpha() {
        var server = Minecraft.getInstance().getCurrentServer();
        return server != null && server.ip.toLowerCase(Locale.ROOT).contains("alpha");
    }

    /** On someone else's Garden the sidebar's title says GUEST. */
    private static boolean visiting(Minecraft mc) {
        Objective o = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
        return o != null && Text.strip(o.getDisplayName().getString()).contains("GUEST");
    }

    private static void readTab(Minecraft mc, long now) {
        List<String> lines = TabList.lines(mc);
        if (contestF.isEnabled()) {
            String header = lines.stream().filter(l -> l.trim().startsWith("Jacob's Contest:")).findFirst().orElse(null);
            contestShown = header != null;
            if (header != null) {
                List<String> under = TabList.section(lines, "Jacob's Contest", 6);
                contests.tab(header, under, now);
                log(contestF.debug, "jacob", "tab", header + " | " + String.join(" | ", under));
            }
        }
        if (milestoneF.isEnabled()) {
            List<String> under = TabList.section(lines, "Crop Milestones", 13);
            under.forEach(milestones::tabLine);
            if (!under.isEmpty()) log(milestoneF.debug, "crop milestones", "tab", String.join(" | ", under));
        }
        if (composterF.isEnabled()) {
            List<String> under = TabList.section(lines, "Composter", 6);
            composterShown = composter.tab(under, now);
            if (!under.isEmpty()) log(composterF.debug, "composter", "tab", String.join(" | ", under));
        }
    }

    private static void readTool(Minecraft mc, long now) {
        ItemStack stack = mc.player.getMainHandItem();
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return;
        var tag = data.copyTag();
        long counter = tag.getLongOr("mined_crops", tag.getLongOr("farmed_cultivating", -1));
        if (counter < 0) return;
        String id = tag.getStringOr("uuid", tag.getStringOr("id", ""));
        Crop crop = broken != null && now - brokenAt <= HARVEST_MS ? broken : null;
        int tier = milestones.counter(id, counter, crop, now);
        if (tier > 0 && milestoneF.pastMax.get() && milestoneF.alert.get()) Alerts.show(crop.label + " milestone " + tier + "!", LIME, true);
    }

    private static Crop crop(Block b, long time) {
        if (b == Blocks.WHEAT) return Crop.WHEAT;
        if (b == Blocks.CARROTS) return Crop.CARROT;
        if (b == Blocks.POTATOES) return Crop.POTATO;
        if (b == Blocks.PUMPKIN || b == Blocks.CARVED_PUMPKIN) return Crop.PUMPKIN;
        if (b == Blocks.MELON) return Crop.MELON;
        if (b == Blocks.SUGAR_CANE) return Crop.SUGAR_CANE;
        if (b == Blocks.COCOA) return Crop.COCOA_BEANS;
        if (b == Blocks.CACTUS) return Crop.CACTUS;
        if (b == Blocks.RED_MUSHROOM || b == Blocks.BROWN_MUSHROOM) return Crop.MUSHROOM;
        if (b == Blocks.NETHER_WART) return Crop.NETHER_WART;
        if (b == Blocks.ROSE_BUSH) return Crop.WILD_ROSE;
        // the same plant gives Sunflowers by day and Moonflowers by night
        if (b == Blocks.SUNFLOWER) return Math.floorMod(time, 24_000L) < 12_000 ? Crop.SUNFLOWER : Crop.MOONFLOWER;
        return null;
    }

    private static void readMenu(AbstractContainerScreen<?> menu) {
        String title = Text.strip(menu.getTitle().getString());
        boolean crops = title.equals("Crop Milestones") && milestoneF.isEnabled();
        boolean upgrades = title.equals("Composter Upgrades") && composterF.isEnabled();
        long month = contestF.isEnabled() ? JacobContests.calendarMonth(title) : -1;
        if (!crops && !upgrades && month < 0) return;
        // a menu names no profile, so wait for it like for the tab list
        if ((crops || upgrades) && (settled < SETTLE_SECONDS || visiting(Minecraft.getInstance()))) return;
        int found = 0;
        String sample = "";
        for (Slot slot : menu.getMenu().slots) {
            if (slot.container instanceof Inventory || slot.getItem().isEmpty()) continue;
            String name = Text.name(slot.getItem());
            List<String> lore = Text.lore(slot.getItem());
            boolean hit = crops ? milestones.menuItem(lore) : upgrades ? composter.menuItem(name, lore) : contests.calendarDay(month, name, lore);
            if (!hit && !(month >= 0 && lore.stream().anyMatch(l -> l.contains("Jacob")))) continue;
            if (hit) found++;
            if (sample.isEmpty()) sample = name + " " + lore;
        }
        if (crops) log(milestoneF.debug, "crop milestones", "menu", found + " crops, like " + sample);
        else if (upgrades) { if (found > 0) log(composterF.debug, "composter", "menu", saved.composter.upgrades + ", like " + sample); }
        else if (found > 0 || !sample.isEmpty()) log(contestF.debug, "jacob", "calendar " + title, sample);
    }

    private static void chat(String line) {
        if (line.length() > 200 || onAlpha()) return;
        if (milestoneF.isEnabled() && milestones.chat(line)) log(milestoneF.debug, "crop milestones", "chat", line);
        if (composterF.isEnabled() && composter.chat(line)) log(composterF.debug, "composter", "chat", line);
        if (contestF.isEnabled() && line.startsWith("[NPC] Jacob:")) {
            contests.chat(line);
            log(contestF.debug, "jacob", "chat", line);
        }
    }

    /** Only when the words change, ignoring the ticking numbers. */
    private static void log(Setting.Bool on, String tag, String where, String lines) {
        if (!on.get()) return;
        String key = lines.replaceAll("\\d", "");
        if (key.equals(LAST_LOG.put(tag + where, key))) return;
        LOGGER.info("[{}] {}: {}", tag, where, lines);
    }

    // ------------------------------------------------------------------ alerts

    private static void contestAlert(long now) {
        long start = JacobContests.next(now);
        if (!contestF.alert.get() || start == warnedContest || start - now > contestF.lead.get() * 60_000) return;
        if (!inGarden && !contestF.alertEverywhere.get()) return;
        JacobContests.Crops crops = contests.crops(start);
        warnedContest = start;
        if (!contestF.wants(crops)) return;
        Alerts.show("Jacob's Contest in " + BuffTimers.format(start - now) + (crops == null ? "" : ": " + names(crops)), GOLD, contestF.sound.get());
    }

    private static void composterAlert(long now) {
        if (!composterF.alert.get() || !inGarden && !composterF.alertEverywhere.get()) return;
        // just arrived: the end we worked out may be old news, the tab list says so in a moment
        if (inGarden && settled < SETTLE_SECONDS) return;
        Composter.Alert due = composter.due(now, Math.round(composterF.lead.get() * 60_000));
        if (due == Composter.Alert.NONE) return;
        if (due == Composter.Alert.EMPTY) Alerts.show("Your composter is empty!", RED, composterF.sound.get());
        else Alerts.show("Composter out of " + (composter.fuelFirst() ? "fuel" : "organic matter") + " in "
                + BuffTimers.format(saved.composter.emptyAt - now), ORANGE, composterF.sound.get());
        save();
    }

    // ------------------------------------------------------------------ panels

    private static String names(JacobContests.Crops c) {
        return c.crops.stream().map(x -> x.label + (x == c.boosted ? " ★" : "")).collect(Collectors.joining(", "));
    }

    private static HudWidget.Content contestPanel(boolean preview) {
        Panel p = new Panel("Jacob's Contest", GOLD, new ItemStack(Items.GOLDEN_HOE));
        if (preview) {
            p.line("Ends in", LABEL, "", WHITE, "12m 40s", WHITE);
            p.line("Melon Slice ★", LIME, "", WHITE, "Silver", WHITE);
            p.line("Collected", LABEL, "", WHITE, "150,200", WHITE);
            p.line("At this pace", LABEL, "", WHITE, "409,000", GREEN);
            p.line("Your best", LABEL, "", WHITE, "383,676", AQUA);
            p.divider();
            p.line("Wheat, Cactus, Carrot", LABEL, "", WHITE, "52m 40s", GRAY);
            return p.build();
        }
        long now = System.currentTimeMillis(), on = JacobContests.current(now), next = JacobContests.next(now);
        long first = on != 0 ? on : next;
        JacobContests.Crops crops = contests.crops(first);
        if (on != 0) p.line("Ends in", LABEL, "", WHITE, BuffTimers.format(on + JacobContests.LENGTH - now), WHITE);
        else p.line("Starts in", LABEL, "", WHITE, BuffTimers.format(next - now), next - now < 300_000 ? GOLD : WHITE);

        Crop mine = on != 0 ? contests.mine() : null;
        if (mine != null) {
            String place = (JacobContests.medalName(contests.medal()) + " " + contests.top()).trim();
            p.line(mine.label + (crops != null && crops.boosted == mine ? " ★" : ""), LIME, "", WHITE, place, WHITE);
            if (contests.collected() >= 0) p.line("Collected", LABEL, "", WHITE, Text.count(contests.collected()), WHITE);
            long pace = contests.atThisPace(now), best = contests.best(mine);
            if (pace >= 0) p.line("At this pace", LABEL, "", WHITE, Text.count(pace), best > 0 && pace > best ? GREEN : WHITE);
            if (best > 0) p.line("Your best", LABEL, "", WHITE, Text.count(best), AQUA);
        } else if (crops != null) {
            for (Crop c : crops.crops) {
                long best = contests.best(c);
                p.line(c.label + (c == crops.boosted ? " ★" : ""), contestF.wants(c) ? LIME : GRAY, "", WHITE,
                        best > 0 ? "best " + Text.count(best) : "", AQUA);
            }
        } else {
            p.note(inGarden && settled >= SETTLE_SECONDS && !contestShown ? "Turn on Jacob's Contest in /widget" : "Open the Calendar to see the crops", GRAY);
        }

        int later = (int) Math.round(contestF.later.get());
        List<Runnable> rows = new ArrayList<>();
        for (int i = 0; i < later; i++) {
            long at = first + (i + 1) * JacobContests.EVERY;
            JacobContests.Crops c = contests.crops(at);
            if (c != null) rows.add(() -> p.line(names(c), contestF.wants(c) ? LABEL : GRAY, "", WHITE, BuffTimers.format(at - now), GRAY));
        }
        if (!rows.isEmpty()) {
            p.divider();
            rows.forEach(Runnable::run);
        }
        return p.build();
    }

    private static final Map<Crop, Item> ICONS = new EnumMap<>(Map.ofEntries(
            Map.entry(Crop.WHEAT, Items.WHEAT), Map.entry(Crop.CARROT, Items.CARROT), Map.entry(Crop.POTATO, Items.POTATO),
            Map.entry(Crop.PUMPKIN, Items.PUMPKIN), Map.entry(Crop.MELON, Items.MELON_SLICE), Map.entry(Crop.SUGAR_CANE, Items.SUGAR_CANE),
            Map.entry(Crop.COCOA_BEANS, Items.COCOA_BEANS), Map.entry(Crop.CACTUS, Items.CACTUS), Map.entry(Crop.MUSHROOM, Items.RED_MUSHROOM),
            Map.entry(Crop.NETHER_WART, Items.NETHER_WART), Map.entry(Crop.SUNFLOWER, Items.SUNFLOWER),
            Map.entry(Crop.MOONFLOWER, Items.BLUE_ORCHID), Map.entry(Crop.WILD_ROSE, Items.ROSE_BUSH)));

    private static HudWidget.Content milestonePanel(boolean preview) {
        Crop c = preview ? Crop.CARROT : milestones.last();
        Panel p = new Panel("Crop Milestones", LIME, new ItemStack(c == null ? Items.WHEAT : ICONS.get(c)));
        if (preview) {
            p.line("Carrot", WHITE, "", WHITE, "46 to 47", GOLD);
            p.bar(0.47, "47.0%", LIME);
            p.line("To go", LABEL, "", WHITE, "1,378,000", WHITE);
            p.line("Per hour", LABEL, "", WHITE, "3.10M", AQUA);
            p.line("Next in", LABEL, "", WHITE, "26m 40s", GREEN);
            return p.build();
        }
        long now = System.currentTimeMillis();
        boolean past = milestoneF.pastMax.get();
        if (c != null) {
            long have = milestones.count(c);
            double speed = milestones.perSecond(c, now);
            if (have < 0) p.line(c.label, WHITE, "", WHITE, "?", GRAY);
            else {
                int tier = c.tier(have);
                if (tier >= Crop.MAX_TIER && !past) {
                    p.line(c.label, WHITE, "", WHITE, "Maxed", GOLD);
                    p.line("Harvested", LABEL, "", WHITE, Text.count(have), WHITE);
                } else {
                    long into = have - c.total(tier), need = c.toNext(tier);
                    p.line(c.label, WHITE, "", WHITE, tier + " to " + (tier + 1), GOLD);
                    p.bar((double) into / need, String.format(Locale.ROOT, "%.1f%%", 100.0 * into / need), LIME);
                    p.line("To go", LABEL, "", WHITE, Text.count(need - into), WHITE);
                    if (speed > 0) p.line("Next in", LABEL, "", WHITE, BuffTimers.format(Math.round((need - into) / speed * 1000)), GREEN);
                }
            }
            if (speed > 0) p.line("Per hour", LABEL, "", WHITE, Text.coins(speed * 3600), AQUA);
        }
        List<Crop> others = new ArrayList<>();
        for (Crop o : Crop.values())
            if (o != c && milestones.count(o) >= 0 && (past || o.tier(milestones.count(o)) < Crop.MAX_TIER)) others.add(o);
        others.sort(Comparator.comparingLong(GardenClient::toGo));
        int show = Math.min(others.size(), (int) Math.round(milestoneF.nearest.get()));
        if (show > 0) p.divider();
        for (Crop o : others.subList(0, show))
            p.line(o.label + " " + (o.tier(milestones.count(o)) + 1), LABEL, "", WHITE, Text.count(toGo(o)) + " to go", GRAY);
        boolean unknown = milestones.last() != null ? milestones.count(c) < 0 || milestones.rough(c) : others.isEmpty();
        if (unknown) p.note("Open /cropmilestones for exact numbers", GRAY);
        else if (p.isEmpty()) p.note("Start farming", GRAY);
        return p.build();
    }

    private static long toGo(Crop c) {
        long have = milestones.count(c);
        int tier = c.tier(have);
        return c.total(tier + 1) - have;
    }

    private static HudWidget.Content composterPanel(boolean preview) {
        Panel p = new Panel("Composter", ORANGE, new ItemStack(Items.COMPOSTER));
        if (preview) {
            p.line("Organic matter", LABEL, "", WHITE, "41.3K / 280K", WHITE);
            p.line("Fuel", LABEL, "", WHITE, "30.0K / 340K", WHITE);
            p.line("Empty in", LABEL, "", WHITE, "48m 20s", GREEN);
            p.line("Still makes", LABEL, "", WHITE, "about 18", WHITE);
            p.line("Waiting for you", LABEL, "", WHITE, "1,204", GOLD);
            return p.build();
        }
        Composter.Saved s = saved.composter;
        if (!composter.seen() || inGarden && settled >= SETTLE_SECONDS && !composterShown) {
            p.note(settled < SETTLE_SECONDS ? "Reading..." : "Turn on Composter in /widget", GRAY);
            if (!composter.seen()) return p.build();
        }
        long now = System.currentTimeMillis();
        if (inGarden) { // elsewhere the amounts are old, only the end still holds
            boolean caps = composter.knowsUpgrades();
            p.line("Organic matter", LABEL, "", WHITE, Text.coins(s.matter) + (caps ? " / " + Text.coins(composter.matterCap()) : ""),
                    s.matter < composter.matterEach() ? RED : WHITE);
            p.line("Fuel", LABEL, "", WHITE, Text.coins(s.fuel) + (caps ? " / " + Text.coins(composter.fuelCap()) : ""),
                    s.fuel < composter.fuelEach() ? RED : WHITE);
        }
        if (!composter.knowsUpgrades()) p.note("Open Composter Upgrades once to see when it is empty", GRAY);
        else if (s.emptyAt > now) {
            long left = s.emptyAt - now;
            p.line("Empty in", LABEL, "", WHITE, BuffTimers.format(left), left < composterF.lead.get() * 60_000 ? RED : GREEN);
            if (inGarden) p.line("Still makes", LABEL, "", WHITE, "about " + composter.output(), WHITE);
        } else if (s.emptyAt > 0) p.line("Empty", RED, "", WHITE, "refill it", RED);
        else p.line("Not running", GRAY, "", WHITE, "", WHITE);
        if (inGarden && s.stored > 0) p.line("Waiting for you", LABEL, "", WHITE, Text.count(Math.round(s.stored)), GOLD);
        return p.build();
    }
}

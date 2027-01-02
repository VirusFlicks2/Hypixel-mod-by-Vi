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
import vi.modid.alerts.Alerts;
import vi.modid.core.SafeFiles;
import vi.modid.diana.HubWarp;
import vi.modid.diana.SkyBlockTime;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.Sidebar;
import vi.modid.skyblock.SkyBlockLocation;
import vi.modid.skyblock.Text;
import vi.modid.stonks.StonksPerk;
import vi.modid.stonks.StonksReminderFeature;
import vi.modid.stonks.StonksRound;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static vi.modid.hud.Panel.*;

/**
 * Reads your Stonk bids from chat and the Stonks Auction menu, keeps them per SkyBlock profile in
 * config/skyhub_stonks.json, and gives the reminders. Not having bid makes the alert flash and ring for several seconds.
 * In a dungeon, in Kuudra and while your slayer boss is alive nothing shows or rings; the reminder comes after that.
 */
public final class StonksReminderClient {
    private static final Pattern PROFILE = Pattern.compile("^Profile ID: ([0-9a-fA-F-]{32,36})$");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String MENU = "Stonks Auction";
    /** Let the join messages pass first, so a reminder is not lost among them. */
    private static final long SETTLE_MS = 10_000;
    /** How long the "not bid" alert flashes, for the first and second reminder, and ticks between flashes. */
    private static final int URGENT_TICKS = 120, LAST_URGENT_TICKS = 240, FLASH_TICKS = 10;

    private static StonksReminderFeature feature;
    private static Path file;
    private static StonksRound.Saved saved = new StonksRound.Saved();
    private static int ticks, urgentLeft, urgentTotal, urgentStage;
    private static String urgentText = "";
    private static boolean previewing;
    /** A run or boss fight only counts as over after this long, as the sidebar can blink. */
    private static final long FREE_MS = 5_000;
    private static long busyAt;
    /** The auction and reminder the quiet chat line was last given for. */
    private static long heldRound;
    private static int heldStage;
    private static long arrivedAt, chatBidAt;
    private static String lastLog = "";
    /** Added to the clock. Only the test build changes it. */
    private static long clockShift;

    private StonksReminderClient() {}

    public static void register(StonksReminderFeature f, Path configDir) {
        feature = f;
        file = configDir.resolve("skyhub_stonks.json");
        StonksRound.Saved read = SafeFiles.readJson(file, GSON, StonksRound.Saved.class, SkyHubClient.LOGGER);
        if (read != null) {
            saved = read;
            if (saved.lastProfile == null) saved.lastProfile = "";
            if (saved.bids == null) saved.bids = new HashMap<>();
            saved.bids.values().removeIf(b -> b == null);
        }
        ChatFeed.register((message, overlay) -> {
            if (!overlay) onChat(Text.strip(message.getString()));
        });
        ClientTickEvents.END_CLIENT_TICK.register(StonksReminderClient::tick);
    }

    private static long now() { return System.currentTimeMillis() + clockShift; }

    /** Bids are remembered even while the feature is off, so turning it on mid-auction starts out right. */
    private static void onChat(String line) {
        Matcher id = PROFILE.matcher(line);
        if (id.matches()) {
            if (!id.group(1).equals(saved.lastProfile)) {
                saved.lastProfile = id.group(1);
                save();
            }
            return;
        }
        if (!line.contains("Stonk")) return;
        long now = now();
        boolean counted = !onAlpha() && StonksRound.chat(saved, saved.lastProfile, line, now);
        if (feature.debug.get()) SkyHubClient.LOGGER.info("[stonks] chat '{}' -> {}", line, counted ? "bid counted" : "ignored");
        if (!counted) return;
        chatBidAt = now;
        if (!previewing) urgentLeft = 0;
        save();
    }

    /** The Alpha server's profiles are copies with the same ID; a bid there doesn't count on the real one. */
    static boolean onAlpha() {
        var server = Minecraft.getInstance().getCurrentServer();
        return server != null && server.ip.toLowerCase(Locale.ROOT).contains("alpha");
    }

    private static void tick(Minecraft mc) {
        flash(mc);
        if (++ticks % 10 != 0) return;
        String island = SkyBlockLocation.island();
        if (mc.player == null || island.isEmpty() || onAlpha()) { arrivedAt = 0; return; }
        long now = now();
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> menu
                && Text.strip(menu.getTitle().getString()).equals(MENU)) readMenu(menu, now);
        if (ticks % 20 != 0) return;
        if (arrivedAt == 0) arrivedAt = now;
        if (!feature.isEnabled()) return;

        StonksPerk.tick(now, active -> mc.execute(() -> perk(active)));
        if (busy(mc, island)) {
            busyAt = now;
            if (feature.holdInRuns.get()) interrupt(now);
        }
        boolean busy = feature.holdInRuns.get() && now - busyAt < FREE_MS;
        if (now - arrivedAt < SETTLE_MS || !StonksRound.running(saved, now)) return;
        StonksRound.Bid bid = StonksRound.bid(saved, saved.lastProfile, now);
        int stage = StonksRound.due(bid, now, (long) (feature.first.get() * 60_000), (long) (feature.second.get() * 60_000));
        if (stage == 0) return;
        boolean hasBid = bid.coins > 0;
        if (busy) {
            if (!hasBid) held(bid, stage, now);
            return;
        }
        bid.reminded = stage;
        save();
        if (!hasBid || feature.afterBid.get()) remind(bid, stage, now);
    }

    private static void perk(boolean active) {
        int term = SkyBlockTime.electionYear(now());
        if (feature.debug.get()) SkyHubClient.LOGGER.info("[stonks] Stock Exchange active: {} (term {})", active, term);
        if (saved.perk == active && saved.term == term) return;
        saved.perk = active;
        saved.term = term;
        save();
    }

    /** In a dungeon, in Kuudra or fighting your slayer boss: no loud alerts then. */
    static boolean busy(Minecraft mc, String island) { return inRun(island) || bossAlive(mc); }

    private static boolean inRun(String island) {
        String i = island.toLowerCase(Locale.ROOT);
        return i.contains("catacombs") || i.contains("kuudra");
    }

    /** Your own boss: the sidebar's slayer quest says so, also when the Slayer Boss Timer is off. */
    private static boolean bossAlive(Minecraft mc) {
        if (SlayerTimerClient.bossAlive()) return true;
        List<String> lines = Sidebar.lines(mc);
        for (int i = 0; i + 2 < lines.size(); i++) if (lines.get(i).equalsIgnoreCase("Slayer Quest"))
            return lines.get(i + 2).toLowerCase(Locale.ROOT).contains("slay the boss");
        return false;
    }

    /** A boss or run began while the alert was going: stop it, and give it again later if little of it was shown. */
    private static void interrupt(long now) {
        if (urgentLeft <= 0 || previewing) return;
        if (urgentLeft > urgentTotal / 2) {
            StonksRound.Bid bid = StonksRound.bid(saved, saved.lastProfile, now);
            bid.reminded = Math.min(bid.reminded, urgentStage - 1);
            save();
        }
        urgentLeft = 0;
        if (feature.debug.get()) SkyHubClient.LOGGER.info("[stonks] alert stopped: busy");
    }

    /** One silent chat line, as the auction could be over before you are free. */
    private static void held(StonksRound.Bid bid, int stage, long now) {
        if (heldStage == stage && Math.abs(heldRound - bid.round) < 300_000) return;
        heldRound = bid.round;
        heldStage = stage;
        if (feature.debug.get()) SkyHubClient.LOGGER.info("[stonks] reminder {} waits: busy", stage);
        if (feature.chat.get()) Chat.say("§7No Stonks bid yet. The auction ends in " + StonksRound.left(bid.round - now) + ".");
    }

    private static void readMenu(AbstractContainerScreen<?> menu, long now) {
        List<Slot> slots = menu.getMenu().slots;
        for (int i = 0; i < slots.size() - 36; i++) { // 36 = your own inventory
            List<String> lore = Text.lore(slots.get(i).getItem());
            StonksRound.Menu read = StonksRound.menu(lore);
            if (read == null) continue;
            if (feature.debug.get() && !lore.toString().equals(lastLog)) {
                lastLog = lore.toString();
                SkyHubClient.LOGGER.info("[stonks] menu '{}' {} -> {}", Text.name(slots.get(i).getItem()), lore, read);
            }
            if (StonksRound.see(saved, saved.lastProfile, read, now, chatBidAt)) save();
            if (read.coins() > 0 && !previewing) urgentLeft = 0;
            return;
        }
    }

    private static void remind(StonksRound.Bid bid, int stage, long now) {
        String left = StonksRound.left(bid.round - now);
        if (feature.debug.get()) SkyHubClient.LOGGER.info("[stonks] reminder {}: {} left, bid {}", stage, left, bid.coins);
        if (bid.coins <= 0) { urgent(left, stage, false); return; }
        if (feature.screen.get()) Alerts.show("Stonks Auction ends in " + left, GOLD, false);
        if (feature.sound.get()) Alerts.ding(1.2f);
        if (feature.chat.get()) Chat.say(Component.literal("§6The Stonks Auction ends in " + left + ". §7Your bid: §6"
                + Text.count(bid.coins) + " coins§7. ").append(warp()));
    }

    private static void urgent(String left, int stage, boolean preview) {
        previewing = preview;
        urgentText = "NO STONKS BID! Ends in " + left;
        urgentStage = stage;
        urgentTotal = urgentLeft = stage == 2 ? LAST_URGENT_TICKS : URGENT_TICKS;
        if (feature.chat.get()) Chat.say(Component.literal("§c§lYou have not bid in the Stonks Auction! §cIt ends in " + left + ". ").append(warp()));
    }

    /** Red and yellow in turn, with a sound each time, until the time is up or you bid. */
    private static void flash(Minecraft mc) {
        if (urgentLeft <= 0) return;
        if (mc.player == null) { urgentLeft = 0; return; }
        if (urgentLeft-- % FLASH_TICKS != 0) return;
        boolean odd = urgentLeft / FLASH_TICKS % 2 == 0;
        int color = odd ? 0xFFFFFF55 : RED;
        float pitch = odd ? 1.6f : 0.8f;
        if (previewing) { // the "Show" button works anywhere
            if (feature.screen.get()) Alerts.preview(urgentText, color, false);
            if (feature.sound.get()) Alerts.previewDing(pitch);
            return;
        }
        if (feature.screen.get()) Alerts.show(urgentText, color, false);
        if (feature.sound.get()) Alerts.ding(pitch);
    }

    private static Component warp() {
        String command = "/warp " + HubWarp.STONKS.command;
        return Component.literal("§e§l[Warp there]").withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to run " + command))));
    }

    /** Called by the "Show" button. */
    public static void preview() {
        urgent("30 minutes", 1, true);
    }

    private static void save() {
        try {
            SafeFiles.write(file, GSON.toJson(saved));
        } catch (IOException e) {
            SkyHubClient.LOGGER.warn("Could not save {}", file, e);
        }
    }
}

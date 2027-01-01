package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import vi.modid.alerts.Alerts;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.hud.Panel;
import vi.modid.skyblock.Sidebar;
import vi.modid.skyblock.Text;
import vi.modid.slayer.SlayerSigns;
import vi.modid.slayer.SlayerTimerFeature;
import vi.modid.slayer.SlayerType;
import vi.modid.slayer.SvenT5Tracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static vi.modid.hud.Panel.*;

/**
 * Slayer timing from Hypixel's own text:
 *  - quest start: "SLAYER QUEST STARTED!" in chat;
 *  - boss spawned, whichever comes first: "SLAYER BOSS! The Voidgloom Seraph IV spawned!" in chat, the sidebar's slayer
 *    section changing to "Slay the boss!", or, for a boss that comes right after the last one (cocooned bosses do that,
 *    without the chat line), its nametag with your name on it;
 *  - kill: "NICE! SLAYER BOSS SLAIN!" or "SLAYER QUEST COMPLETE!" (whichever comes first);
 *  - fail: "SLAYER QUEST FAILED!".
 * The boss name is the sidebar line under "Slayer Quest" (e.g. "Revenant Horror IV").
 * Wording is from memory of the game; the debug toggle logs the real lines.
 */
public final class SlayerTimerClient {
    private static final Pattern STARTED = Pattern.compile("^SLAYER QUEST STARTED!?$");
    private static final Pattern SLAIN = Pattern.compile("^(?:NICE! )?SLAYER BOSS SLAIN!?$|^SLAYER QUEST COMPLETE!?$");
    private static final Pattern SPAWNED = Pattern.compile("^SLAYER BOSS! .*\\bspawned!?$");
    private static final Pattern FAILED = Pattern.compile("^SLAYER QUEST FAILED!?$");
    private static final Pattern PROGRESS = Pattern.compile("\\d[kKmM]?\\)?\\s*/\\s*\\d");
    private static final long DUPLICATE_MS = 15_000, OLD_SIDEBAR_MS = 10_000, GONE_MS = 3_000;

    private static SlayerTimerFeature feature;
    private static int ticks;
    private static boolean questActive;
    private static boolean questEnded; // killed or failed: the sidebar may keep showing that quest
    private static long questStart, bossSpawn, lastEnd, goneSince;
    private static String boss = "", progress = "";
    private static String lastLoggedSidebar = "";
    private static ItemStack icon;

    private SlayerTimerClient() {}

    public static void register(SlayerTimerFeature f) {
        feature = f;
        vi.modid.skyblock.ChatFeed.register((message, overlay) -> {
            if (overlay || !feature.isEnabled()) return;
            onChat(Text.strip(message.getString()));
        });
        ClientTickEvents.END_CLIENT_TICK.register(SlayerTimerClient::tick);
        HudManager.register(new HudWidget("Slayer Boss Timer", f.x, f.y, f.scale,
                () -> f.isEnabled() && f.showPanel.get() && (questActive || System.currentTimeMillis() - lastEnd < 120_000), SlayerTimerClient::panel)
                .where(HudWidget.Where.SLAYER).when(HudWidget.When.SLAYER));
    }

    private static void onChat(String s) {
        if (!s.contains("SLAYER")) return;
        long now = System.currentTimeMillis();
        if (feature.debug.get()) SkyHubClient.LOGGER.info("[slayer timer] chat '{}'", s);
        if (STARTED.matcher(s).matches()) {
            questActive = true;
            questEnded = false;
            questStart = now;
            bossSpawn = 0;
            feature.noteActivity(boss, now);
        } else if (SLAIN.matcher(s).matches()) {
            if (now - lastEnd < DUPLICATE_MS && !questActive) return; // the second of the two kill lines
            if (bossSpawn > 0) {
                long took = now - bossSpawn;
                String name = boss.isEmpty() ? "Slayer Boss" : boss;
                boolean pb = feature.recordKill(name, took, now);
                if (feature.killChat.get()) Chat.say(name + " killed in §b" + secs(took) + "§r"
                        + (pb ? " §a(new best!)" : feature.best(name) > 0 ? " §7(best " + secs(feature.best(name)) + ")" : ""));
            }
            questActive = false;
            questEnded = true;
            bossSpawn = 0;
            lastEnd = now;
        } else if (SPAWNED.matcher(s).matches()) {
            spawned(now, "chat");
        } else if (FAILED.matcher(s).matches()) {
            feature.recordFail(boss, now);
            questActive = false;
            questEnded = true;
            bossSpawn = 0;
            lastEnd = now;
        }
    }

    private static void tick(Minecraft mc) {
        if (feature == null || !feature.isEnabled() || mc.player == null) return;
        if (++ticks % 5 != 0) return;
        feature.tickClock(boss, System.currentTimeMillis());
        List<String> lines = Sidebar.lines(mc);
        int idx = -1;
        for (int i = 0; i < lines.size(); i++) if (lines.get(i).equalsIgnoreCase("Slayer Quest")) { idx = i; break; }
        long now = System.currentTimeMillis();
        if (idx < 0) {
            // quest gone from the sidebar (cancelled, or claimed) - stop showing it as running. Not at once: the sidebar can
            // blink, and the same boss would then be announced again.
            if (goneSince == 0) goneSince = now;
            if (now - goneSince < GONE_MS) return;
            if (questActive && now - questStart > 10_000) { questActive = false; bossSpawn = 0; }
            questEnded = false;
            return;
        }
        goneSince = 0;
        String name = idx + 1 < lines.size() ? lines.get(idx + 1) : "";
        String status = idx + 2 < lines.size() ? lines.get(idx + 2) : "";
        SlayerType type = SlayerType.of(name), before = SlayerType.of(boss);
        boolean swapped = type != null && before != null && type != before; // another slayer is surely a new quest
        if (swapped) {
            questEnded = false;
            bossSpawn = 0;
            questStart = now;
            lastEnd = 0; // or the new quest would not be read until ten seconds after the last boss
        } else if (now - lastEnd < OLD_SIDEBAR_MS) { // sidebar still shows the finished quest for a moment
            if (questActive && bossSpawn == 0 && newBossNear(mc, now)) spawned(now, "nametag");
            return;
        }
        if (questEnded) {
            if (!PROGRESS.matcher(status).find()) return; // still the finished quest
            questEnded = false; // a fresh kill or XP counter: a new quest whose start line we missed
        }
        if (feature.debug.get()) {
            String joined = name + " | " + status;
            if (!joined.equals(lastLoggedSidebar)) { lastLoggedSidebar = joined; SkyHubClient.LOGGER.info("[slayer timer] sidebar {}", joined); }
        }
        if (!name.isEmpty()) boss = name;
        if (!status.equals(progress) || bossSpawn > 0) feature.noteActivity(boss, now);
        progress = status;
        if (!questActive) { questActive = true; questStart = now; } // joined mid-quest
        if (status.toLowerCase(Locale.ROOT).contains("slay the boss")) spawned(now, "sidebar");
    }

    /** Your boss is there. Only the first sign of it counts. */
    private static void spawned(long now, String sign) {
        if (bossSpawn > 0) return;
        questActive = true;
        questEnded = false;
        bossSpawn = now;
        if (feature.debug.get()) SkyHubClient.LOGGER.info("[slayer timer] boss spawned, seen by {}", sign);
        if (feature.spawnAlert.get()) Alerts.show((boss.isEmpty() ? "Boss" : boss) + " spawned!", RED, true);
    }

    /** A living boss of this quest with your name on it that turned up around the last kill or later, so not the dead one. */
    private static boolean newBossNear(Minecraft mc, long now) {
        List<Entity> tags = new ArrayList<>(), owners = new ArrayList<>();
        String me = mc.player.getName().getString();
        long maxAge = (now - lastEnd) / 50 + 40;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == mc.player || e.distanceToSqr(mc.player) > 48 * 48) continue;
            String n = SlayerHighlightClient.name(e);
            if (n == null) continue;
            if (SlayerSigns.owner(n, me) != null) owners.add(e);
            else if (e.tickCount <= maxAge && SlayerHighlightClient.isBoss(n.toLowerCase(Locale.ROOT))
                    && SlayerType.of(n) == SlayerType.of(boss) && SvenT5Tracker.parseHp(n) != 0) tags.add(e);
        }
        for (Entity t : tags) if (Boolean.TRUE.equals(SlayerHighlightClient.mine(t, owners, me))) return true;
        return false;
    }

    /** Your slayer boss is out, as far as this timer has seen. Always false while the timer is off. */
    static boolean bossAlive() { return feature != null && feature.isEnabled() && bossSpawn > 0; }

    private static String secs(long ms) { return String.format(Locale.ROOT, "%.1fs", ms / 1000.0); }

    private static HudWidget.Content panel(boolean preview) {
        if (icon == null) icon = new ItemStack(Items.ROTTEN_FLESH);
        long now = System.currentTimeMillis();
        Panel p = new Panel("Slayer", RED, icon);
        if (preview) {
            p.line("Revenant Horror IV", WHITE, "", WHITE, "", WHITE);
            p.line("Boss alive", LABEL, "", WHITE, "23.4s", GOLD);
            p.line("Best", LABEL, "", WHITE, "19.8s", GREEN);
            p.line("Kills", LABEL, "12", WHITE, "40/h", AQUA);
            return p.build();
        }
        if (!boss.isEmpty()) p.line(boss, WHITE, "", WHITE, "", WHITE);
        if (bossSpawn > 0) p.line("Boss alive", LABEL, "", WHITE, secs(now - bossSpawn), GOLD);
        else if (questActive) p.line("Spawning", LABEL, "", WHITE, progress.isEmpty() ? Text.duration(now - questStart) : progress, WHITE);
        SlayerTimerFeature.Session s = feature.session(boss);
        if (s.lastKillMs > 0) p.line("Last kill", LABEL, "", WHITE, secs(s.lastKillMs), WHITE);
        long best = feature.best(boss);
        if (best > 0) p.line("Best", LABEL, "", WHITE, secs(best), GREEN);
        if (s.kills > 0) {
            p.line("Average", LABEL, "", WHITE, secs(s.killTimeSum / s.kills), WHITE);
            p.line("Kills", LABEL, String.valueOf(s.kills), WHITE, Text.rate(s.kills, s.activeMs, false), AQUA);
        }
        if (s.fails > 0) p.line("Failed", LABEL, "", WHITE, String.valueOf(s.fails), RED);
        if (p.isEmpty()) return null;
        return p.build();
    }
}

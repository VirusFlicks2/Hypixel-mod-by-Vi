package vi.modid.kuudra;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Giant;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vi.modid.client.puzzles.ServerTicks;
import vi.modid.core.Features;
import vi.modid.hud.HudWidget;
import vi.modid.render.WorldRender;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.Sidebar;
import vi.modid.skyblock.Text;
import vi.modid.skyblock.TitleFeed;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the in-fight helpers share: every tick in Kuudra's Hollow it looks at the crates, piles, floating texts and
 * Kuudra, and hands chat and titles to the plain logic classes. It only reads, and does nothing while the helpers are off.
 */
public final class KuudraFight {
    static final Logger LOGGER = LoggerFactory.getLogger("skyhub");

    record Pile(Vec3 at, int percent) {}

    static final SupplyLogic SUPPLIES = new SupplyLogic();
    static final FightLogic FIGHT = new FightLogic();
    static final PickupTimer PICKUP = new PickupTimer();

    static List<SupplyLogic.Crate> crates = List.of();
    static List<AABB> giants = List.of();
    static List<Pile> piles = List.of();
    /** The Ballista, -1 while not known. */
    static int build = -1, helping = -1;
    static MagmaCube kuudra;
    static FightLogic.Side side;
    static double lastRend;
    /** Where the run is: a KuudraLogic phase, or -1 when no run is going. */
    static int phase = -1;

    private static Map<Integer, Integer> glow = Map.of();
    private static final Set<String> logged = new HashSet<>();
    private static boolean clean = true, blind;
    private static int ticks;

    private KuudraFight() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(KuudraFight::tick);
        ChatFeed.register((message, overlay) -> {
            if (!on()) return;
            String line = KuudraRun.plain(message.getString());
            if (overlay) FIGHT.countdown(line, ServerTicks.now());
            else chat(line);
        });
        TitleFeed.register(KuudraFight::title);
        KuudraRun.onResult(r -> {
            // the pull that finishes Kuudra off: there is no health left to read after it
            if (on() && r.outcome() == KuudraLogic.Outcome.COMPLETED && phase == KuudraLogic.BOSS) rend(0, r.phaseMs()[KuudraLogic.BOSS]);
        });
    }

    static boolean debug() {
        return Features.KUUDRA_PEARLS.debug.get() || Features.KUUDRA_SUPPLIES.debug.get() || Features.KUUDRA_BUILD.debug.get()
                || Features.KUUDRA_STUN.debug.get() || Features.KUUDRA_BOSS.debug.get()
                || Features.KUUDRA_ETHERWARP.debug.get() || Features.KUUDRA_BACKBONE.debug.get();
    }

    static boolean anyOn() {
        return Features.KUUDRA_PEARLS.isEnabled() || Features.KUUDRA_SUPPLIES.isEnabled() || Features.KUUDRA_BUILD.isEnabled()
                || Features.KUUDRA_STUN.isEnabled() || Features.KUUDRA_BOSS.isEnabled()
                || Features.KUUDRA_ETHERWARP.isEnabled() || Features.KUUDRA_BACKBONE.isEnabled();
    }

    /** In Kuudra's Hollow with at least one helper on. */
    static boolean on() { return anyOn() && KuudraRun.logic().inHollow(System.currentTimeMillis()); }

    /** The crates part, and the wait for it. */
    static boolean supplies() { return on() && (phase == KuudraLogic.SUPPLIES || phase < 0 && !KuudraRun.logic().hasRun()); }

    private static void tick(Minecraft mc) {
        if (!on() || mc.level == null || mc.player == null) {
            if (!clean) reset();
            return;
        }
        clean = false;
        KuudraLogic run = KuudraRun.logic();
        long now = System.currentTimeMillis();
        phase = run.active() ? run.phase() : -1;

        boolean dark = mc.player.hasEffect(MobEffects.BLINDNESS);
        if (dark && !blind && phase <= KuudraLogic.EATEN) FIGHT.blinded(ServerTicks.now());
        blind = dark;

        look(mc);
        if (phase == KuudraLogic.SUPPLIES) {
            if (crates.isEmpty()) SUPPLIES.standing(mc.player.getX(), mc.player.getZ());
            if (SUPPLIES.crates(crates, now)) missingFound("no crate there");
        }
        if (kuudra != null) {
            if (phase >= KuudraLogic.SKIP) {
                FightLogic.Side s = FightLogic.Side.at(kuudra.getX(), kuudra.getZ());
                if (s != null && s != side) {
                    side = s;
                    log("side", "Kuudra is {} at {} {}", s, Math.round(kuudra.getX()), Math.round(kuudra.getZ()));
                    Features.KUUDRA_BOSS.sideFound(s);
                }
            }
            if (phase == KuudraLogic.BOSS) rend(kuudra.getHealth(), run.phaseMs(KuudraLogic.BOSS, now));
        }
        if (++ticks % 2 == 0) glow = teammates(mc, now);
    }

    private static void reset() {
        clean = true;
        SUPPLIES.reset();
        FIGHT.reset();
        PICKUP.reset();
        crates = List.of();
        giants = List.of();
        piles = List.of();
        glow = Map.of();
        build = helping = phase = -1;
        kuudra = null;
        side = null;
        lastRend = 0;
        logged.clear();
        Features.KUUDRA_PEARLS.reset();
    }

    private static void look(Minecraft mc) {
        List<SupplyLogic.Crate> c = new ArrayList<>();
        List<AABB> g = new ArrayList<>();
        List<Pile> p = new ArrayList<>();
        MagmaCube boss = null;
        int whole = -1, help = -1;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof Giant giant) {
                // a crate is a head in the hands of an invisible giant standing in the lava
                if (giant.getY() >= 67 || !isHead(giant)) continue;
                c.add(SupplyLogic.crate(giant.getX(), giant.getZ(), giant.getYRot(), giant.getId()));
                g.add(giant.getBoundingBox().inflate(0.3));
            } else if (e instanceof MagmaCube cube) {
                if (cube.getSize() >= 30 && cube.isAlive() && (boss == null || cube.getY() > boss.getY())) boss = cube;
            } else if (e instanceof ArmorStand && e.getCustomName() != null) {
                String name = Text.strip(e.getCustomName().getString());
                if (name.contains("SUPPLIES RECEIVED")) SUPPLIES.received(e.getX(), e.getY(), e.getZ());
                int n = FightLogic.pile(name);
                if (n >= 0) p.add(new Pile(e.position(), n));
                if (FightLogic.whole(name) >= 0) whole = FightLogic.whole(name);
                if (FightLogic.helping(name) >= 0) help = FightLogic.helping(name);
                if (n >= 0 || name.contains("Progress") || name.contains("SUPPLIES") || name.contains("Helping"))
                    log("text " + name.replaceAll("\\d+", "#"), "text '{}' at {} {} {}", name, Math.round(e.getX()), Math.round(e.getY()), Math.round(e.getZ()));
            }
        }
        if (c.size() != crates.size()) log("crates " + c.size(), "{} crates in view: {}", c.size(), c);
        if (boss != null && kuudra == null) log("kuudra", "Kuudra seen, health {} of {}, size {}", boss.getHealth(), boss.getMaxHealth(), boss.getSize());
        crates = c;
        giants = g;
        piles = p;
        kuudra = boss;
        helping = help;
        if (whole < 0 && phase == KuudraLogic.BUILD) {
            for (String line : Sidebar.lines(mc)) whole = Math.max(whole, FightLogic.whole(line));
            if (whole < 0 && p.size() == 6) whole = (int) Math.round(p.stream().mapToInt(Pile::percent).average().orElse(0));
        }
        build = whole;
    }

    private static boolean isHead(Giant giant) {
        var held = giant.getMainHandItem();
        return !held.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).getPath().matches(".*_(head|skull)");
    }

    private static void rend(double raw, long bossMs) {
        double damage = FIGHT.rend(raw, bossMs);
        if (damage <= 0) return;
        lastRend = damage;
        if (debug()) LOGGER.info("[kuudra boss] pull for {} at {} ms, health now {}", damage, bossMs, raw);
        Features.KUUDRA_BOSS.pulled(damage, bossMs);
    }

    private static void chat(String line) {
        if (SUPPLIES.partyChat(line)) {
            missingFound("party chat");
            return;
        }
        String who = FightLogic.freshIn(line);
        if (who != null && phase == KuudraLogic.BUILD) {
            long now = System.currentTimeMillis();
            Player me = Minecraft.getInstance().player;
            // your own "FRESH" in party chat, sent by another mod, is the same one as the perk's own line
            boolean mine = who.isEmpty() || me != null && who.equalsIgnoreCase(me.getName().getString());
            if (!mine || who.isEmpty()) FIGHT.fresh(mine ? "You" : who, now);
            if (debug()) LOGGER.info("[kuudra build] fresh: {}", mine ? "you" : "a teammate");
            return;
        }
        if (KuudraLogic.isPlayerChat(line)) return;
        if (line.contains("You purchased Human Cannonball!")) FIGHT.cannonball(true);
        else if (line.contains("has been eaten by Kuudra!") || line.contains("Kuudra is stunned!")) FIGHT.cannonball(false);
        else if (line.contains("Elle's supplies back into the lava") || line.contains("the Chest slipped out of your hands")
                || line.contains("You retrieved some of Elle's supplies")) PICKUP.reset();
    }

    private static void missingFound(String how) {
        if (debug()) LOGGER.info("[kuudra supplies] missing {} ({}), you started at {}, next {}", SUPPLIES.missing(), how, SUPPLIES.mine(), SUPPLIES.next());
        Features.KUUDRA_SUPPLIES.missingFound();
    }

    private static void title(String text) {
        if (!on()) return;
        int percent = PickupTimer.percent(text);
        log("title " + text.replaceAll("[\\d|]+", "#"), "title '{}'", text);
        if (percent < 0) {
            FIGHT.countdown(text, ServerTicks.now());
            return;
        }
        PICKUP.percent(percent, pickupTicks(), ServerTicks.millis());
    }

    static int pickupTicks() { return PickupTimer.ticks(KuudraRun.logic().tier(), Features.KUUDRA_PEARLS.talisman()); }

    /** Debug line, each kind once per run. */
    static void log(String key, String text, Object... values) {
        if (debug() && logged.add(key)) LOGGER.info("[kuudra fight] " + text, values);
    }

    // ---- teammates ----

    private static Map<Integer, Integer> teammates(Minecraft mc, long now) {
        KuudraBuildFeature f = Features.KUUDRA_BUILD;
        if (!f.isEnabled() || phase < 0 || !f.team.get() && !f.freshGlow.get()) return Map.of();
        Map<String, Long> fresh = FIGHT.fresh(now);
        Map<Integer, Integer> out = new HashMap<>();
        for (Player p : mc.level.players()) {
            // real accounts only, and only someone you can already see: never through walls
            if (p == mc.player || p.getUUID().version() != 4 || !mc.player.hasLineOfSight(p)) continue;
            boolean isFresh = f.freshGlow.get() && fresh.keySet().stream().anyMatch(n -> n.equalsIgnoreCase(p.getName().getString()));
            if (isFresh) out.put(p.getId(), 0x55FF55);
            else if (f.team.get()) out.put(p.getId(), 0x55FFFF);
        }
        return out;
    }

    /** The outline colour for this entity, or null. Used by the glow mixins. */
    public static Integer glowColour(Entity e) { return glow.isEmpty() ? null : glow.get(e.getId()); }

    // ---- drawing ----

    /** A label that stays readable from far away. */
    static void label(WorldRender.Frame f, String text, Vec3 at, int argb) {
        f.label(text, at, (float) Math.max(1, Math.min(6, f.cameraPos().distanceTo(at) / 12)), argb);
    }

    /** A flat circle on the ground. */
    static void circle(WorldRender.Frame f, Vec3 middle, double radius, int argb, float width) {
        List<Vec3> points = new ArrayList<>();
        for (int i = 0; i <= 40; i++) {
            double a = Math.PI * 2 * i / 40;
            points.add(middle.add(Math.cos(a) * radius, 0, Math.sin(a) * radius));
        }
        f.line(points, argb, width);
    }

    /** One line of big text, for a panel in the middle of the screen. */
    public static HudWidget.Content bigText(String text, int argb) {
        Font font = Minecraft.getInstance().font;
        int w = font.width(text) + 4;
        return new HudWidget.Content() {
            public int width() { return w; }
            public int height() { return 12; }
            public void draw(GuiGraphicsExtractor g) { g.text(font, text, 2, 2, argb); }
        };
    }
}

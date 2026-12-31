package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vi.modid.alerts.Alerts;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.hud.Panel;
import vi.modid.render.WorldRender;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.Sidebar;
import vi.modid.skyblock.Text;
import vi.modid.slayer.SlayerHelperFeature;
import vi.modid.slayer.SlayerSigns;
import vi.modid.slayer.SlayerSigns.Attunement;
import vi.modid.slayer.SlayerSigns.Shield;
import vi.modid.slayer.SlayerType;
import vi.modid.slayer.SvenT5Tracker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static vi.modid.hud.Panel.*;

/**
 * Follows your slayer boss once a tick for {@link SlayerHelperFeature}: reads the floating texts around it, its health
 * and the blocks it uses, and turns that into panel rows, alerts and markers. A fight belongs to one boss nametag;
 * when that tag goes away (the Blaze boss splitting, Hypixel swapping the tag) the fight goes on for a while from
 * where the boss was last seen.
 */
public final class SlayerHelperClient {
    private static final double RANGE = 48, SIGN_RANGE = 16;
    private static final int LOST_MS = 6_000, GLYPH_LOOK_MS = 8_000, GLYPH_R = 16, GLYPH_H = 8;
    private static final long BEAMS_MS = 8_000, GLYPH_MS = 5_000, BOOM_MS = 5_000, SPRING_MS = 15_000, ICHOR_MS = 25_000;
    private static final double BOOM_R = 7;

    private record Sign(Entity entity, String text) {}
    private record Row(String text, int color, String right, int rightColor) {}
    private record Mark(AABB box, String label, int color, boolean lineTo) {}

    private static SlayerHelperFeature feature;

    // the fight
    private static SlayerType type;               // null = no fight
    private static int tagId = -1, doneTag = -1, tier, ticks;
    private static Entity body;
    private static Vec3 at;                       // the boss's feet, last seen
    private static double hp, maxHp;
    private static boolean conjoined;
    private static long started, seenAt;
    private static final Map<String, Long> since = new HashMap<>(), lastOn = new HashMap<>();

    // Voidgloom
    private static long carriedAt, comingAt;
    private static int flyingId = -1;
    private static BlockPos beaconsAt;            // where we looked for beacons the last time
    private static List<Vec3> otherBosses = List.of();
    private static Set<BlockPos> oldBeacons = Set.of();
    private static final Map<BlockPos, Long> glyphs = new HashMap<>();
    private static final Set<Integer> knownHeads = new HashSet<>();

    // what to show, rebuilt every tick
    private static List<Row> rows = new ArrayList<>();
    private static List<Mark> marks = new ArrayList<>();
    private static boolean boomCircle;
    private static String lastLog = "";
    private static final Set<String> seenTags = new HashSet<>(); // only for the log

    private SlayerHelperClient() {}

    public static void register(SlayerHelperFeature f) {
        feature = f;
        ClientTickEvents.END_CLIENT_TICK.register(SlayerHelperClient::tick);
        ChatFeed.register((message, overlay) -> {
            if (overlay || type == null) return;
            String s = Text.strip(message.getString());
            if (s.contains("SLAYER QUEST COMPLETE") || s.contains("SLAYER QUEST FAILED") || s.contains("SLAYER BOSS SLAIN")) {
                doneTag = tagId; // the dead boss's tag stays for a moment: that isn't a new fight
                end();
            }
        });
        WorldRender.register(SlayerHelperClient::render);
        HudManager.register(new HudWidget("Slayer Boss Helper", f.x, f.y, f.scale,
                () -> f.isEnabled() && f.panel.get() && type != null, SlayerHelperClient::panel)
                .where(HudWidget.Where.SLAYER, HudWidget.Where.RIFT).when(HudWidget.When.SLAYER));
    }

    // ---------------- the fight ----------------

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || !feature.isEnabled()) { if (type != null) end(); return; }
        ticks++;
        Player me = mc.player;
        String myName = me.getName().getString();
        long now = System.currentTimeMillis();

        List<Sign> signs = new ArrayList<>();
        List<Entity> owners = new ArrayList<>();
        List<Sign> bosses = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == me || e.distanceToSqr(me) > RANGE * RANGE) continue;
            String n = SlayerHighlightClient.name(e);
            if (n == null || n.isEmpty()) continue;
            Sign s = new Sign(e, n);
            signs.add(s);
            String low = n.toLowerCase(Locale.ROOT);
            if (SlayerSigns.owner(n, myName) != null) owners.add(e);
            else if (SlayerHighlightClient.isBoss(low) && e.getId() != doneTag && SlayerType.of(low) != SlayerType.SVEN) bosses.add(s);
        }

        Sign boss = findBoss(bosses, owners, me, myName);
        if (boss != null) {
            SlayerType t = SlayerType.of(boss.text());
            if (t == null) return;
            if (type != t) start(t, now);
            follow(mc, boss, now);
        }
        if (type == null) return;
        if (boss == null) body = null;
        otherBosses = new ArrayList<>();
        for (Sign s : bosses) if (Boolean.FALSE.equals(SlayerHighlightClient.mine(s.entity(), owners, myName))) otherBosses.add(s.entity().position().add(0, -2, 0));

        List<Sign> demons = type == SlayerType.INFERNO ? demons(signs) : List.of();
        if (!demons.isEmpty()) {
            seenAt = now;
            if (boss == null) at = demons.getFirst().entity().position().add(0, -2, 0);
        }
        if (now - seenAt > LOST_MS) { end(); return; }

        rows = new ArrayList<>();
        marks = new ArrayList<>();
        boomCircle = false;
        List<String> over = boss == null ? List.of() : over(signs, boss.entity());
        switch (type) {
            case REVENANT -> zombie(mc, me, over, now);
            case TARANTULA -> spider(signs, now);
            case VOIDGLOOM -> enderman(mc, me, boss, now);
            case INFERNO -> blaze(me, signs, boss, over, demons, now);
            case BLOODFIEND -> vampire(mc, me, signs, boss, now);
            case SVEN -> { }
        }
        clock(over, now);
        if (feature.debug.get() && ticks % 10 == 0) log(mc, me, signs);
    }

    /** The boss of this fight, or a new one to follow. */
    private static Sign findBoss(List<Sign> bosses, List<Entity> owners, Player me, String myName) {
        Sign best = null;
        double bestD = Double.MAX_VALUE;
        for (Sign s : bosses) {
            Entity e = s.entity();
            Boolean owner = SlayerHighlightClient.mine(e, owners, myName);
            boolean isMine = Boolean.TRUE.equals(owner);
            if (type != null && e.getId() == tagId && (owner == null || isMine || !feature.onlyMine.get())) return s;
            // No owner line at all: ours if it is right where our boss just was (it got a new tag), or if it stays close
            // to us without one, so that other wording on Hypixel's side doesn't switch the whole helper off.
            boolean goesOn = owner == null && (type != null && SlayerType.of(s.text()) == type && e.position().distanceTo(at) < 12
                    || e.tickCount > 40 && e.distanceToSqr(me) < 10 * 10 && SlayerMeterClient.doing() == SlayerType.of(s.text()));
            boolean ours = !feature.onlyMine.get() || isMine || goesOn;
            if (feature.debug.get() && seenTags.add(e.getId() + " " + owner + ours))
                SkyHubClient.LOGGER.info("[slayer helper] boss '{}' ours={} owner line={}", s.text(), ours,
                        owners.stream().filter(o -> o.distanceToSqr(e) < 25).map(SlayerHighlightClient::name).toList());
            if (!ours) continue;
            double d = e.distanceToSqr(me) - (isMine ? 1e6 : 0);
            if (d < bestD) { bestD = d; best = s; }
        }
        return best;
    }

    private static void start(SlayerType t, long now) {
        end();
        type = t;
        started = now;
        if (feature.debug.get()) SkyHubClient.LOGGER.info("[slayer helper] fight started: {}", t);
    }

    private static void end() {
        if (type != null && feature.debug.get()) SkyHubClient.LOGGER.info("[slayer helper] fight ended");
        type = null; tagId = -1; tier = 0; body = null; hp = maxHp = 0; conjoined = false; carriedAt = comingAt = 0; flyingId = -1; beaconsAt = null; otherBosses = List.of();
        since.clear(); lastOn.clear(); glyphs.clear(); knownHeads.clear(); oldBeacons = Set.of();
        rows = new ArrayList<>(); marks = new ArrayList<>(); boomCircle = false; lastLog = "";
    }

    private static void follow(Minecraft mc, Sign boss, long now) {
        tagId = boss.entity().getId();
        seenAt = now;
        body = SlayerHighlightClient.bodyFor(mc, boss.entity(), type == SlayerType.BLOODFIEND);
        at = body != null ? body.position() : boss.entity().position().add(0, -2, 0);
        String low = boss.text().toLowerCase(Locale.ROOT);
        double h = SvenT5Tracker.parseHp(boss.text());
        if (low.contains("conjoined") && !conjoined) {
            conjoined = true;
            maxHp = 0;
            if (feature.conjoined.get()) alert("Second boss: Conjoined Brood!", RED);
        }
        if (h >= 0) { hp = h; maxHp = Math.max(maxHp, Math.max(h, SlayerSigns.fullHp(boss.text()))); }
        if (ticks % 20 == 0 || tier == 0) {
            tier = SlayerSigns.tierByHealth(type, maxHp);
            List<String> side = Sidebar.lines(mc);
            for (int i = 0; i + 1 < side.size(); i++) {
                if (!side.get(i).equalsIgnoreCase("Slayer Quest") || SlayerType.of(side.get(i + 1)) != type) continue;
                if (SlayerSigns.tier(side.get(i + 1)) > 0) tier = SlayerSigns.tier(side.get(i + 1));
            }
        }
        if (low.contains("atoned") || low.contains("primordial") || conjoined) tier = 5;
    }

    /** The boss's health as part of its maximum, or -1. */
    private static double health() { return maxHp > 0 ? hp / maxHp : -1; }

    /** The floating texts stacked on this nametag. */
    private static List<String> over(List<Sign> signs, Entity tag) {
        List<String> out = new ArrayList<>();
        for (Sign s : signs) {
            Entity e = s.entity();
            if (Math.hypot(e.getX() - tag.getX(), e.getZ() - tag.getZ()) < 1.5 && Math.abs(e.getY() - tag.getY()) < 5) out.add(s.text());
        }
        return out;
    }

    /** Signs close to the boss or to you whose text has one of these words. */
    private static List<Sign> signs(List<Sign> all, Player me, String... words) {
        List<Sign> out = new ArrayList<>();
        for (Sign s : all) {
            Vec3 p = s.entity().position();
            if (p.distanceTo(at) > SIGN_RANGE && (me == null || p.distanceTo(me.position()) > SIGN_RANGE)) continue;
            String up = s.text().toUpperCase(Locale.ROOT);
            for (String w : words) if (up.contains(w)) { out.add(s); break; }
        }
        return out;
    }

    /** True on the tick something starts. It has to be gone for over a second before it can start again. */
    private static boolean starts(String what, boolean on, long now) {
        if (!on) return false;
        Long last = lastOn.put(what, now);
        if (last != null && now - last < 1200) return false;
        since.put(what, now);
        return true;
    }

    /** Seconds left of something that lasts this long and started when {@link #starts} said so. */
    private static double left(String what, long lasts, long now) {
        return Math.max(0, (lasts - (now - since.getOrDefault(what, now))) / 1000.0);
    }

    /** True once, when the boss's health falls to this part of its maximum. */
    private static boolean falls(double to) {
        double h = health();
        return h >= 0 && h <= to + 0.01 && since.putIfAbsent("step " + to, 0L) == null;
    }

    private static void alert(String text, int color) {
        if (feature.alerts.get()) Alerts.show(text, color, feature.sound.get());
    }

    private static void row(String text, int color, String right, int rightColor) { rows.add(new Row(text, color, right, rightColor)); }
    private static void row(String text, int color) { row(text, color, "", WHITE); }
    private static String secs(double s) { return String.format(Locale.ROOT, "%.1fs", s); }

    private static void clock(List<String> over, long now) {
        int left = -1;
        for (String s : over) left = Math.max(left, SlayerSigns.clock(s));
        if (left < 0) return;
        if (left <= 60) row("Leaves in", LABEL, left + "s", left <= 30 ? RED : GOLD);
        if (feature.despawn.get() && left <= 30 && since.putIfAbsent("leaving", now) == null) alert("Boss leaves in " + left + "s!", RED);
    }

    // ---------------- each boss ----------------

    private static void zombie(Minecraft mc, Player me, List<String> over, long now) {
        if (tier >= 5) {
            boolean boom = over.stream().anyMatch(s -> s.toLowerCase(Locale.ROOT).contains("boom"));
            if (feature.boom.get()) {
                if (starts("boom", boom, now)) alert("Boom! Get 7 blocks away", RED);
                if (boom) {
                    boolean safe = Math.hypot(me.getX() - at.x, me.getZ() - at.z) > BOOM_R;
                    row(safe ? "Boom: you are safe" : "Boom: get away!", safe ? GREEN : RED, secs(left("boom", BOOM_MS, now)), GOLD);
                    boomCircle = true;
                }
            }
            if (feature.tnt.get()) {
                String under = blockUnder(mc, me);
                if (under.startsWith("red_") && !under.contains("sand") && !under.contains("nether")) row("TNT lands on you: move!", RED);
                if (falls(1 / 3.0)) alert("Faster TNT now: keep moving", ORANGE);
            }
        } else if (tier >= 3 && feature.enrage.get()) {
            int clock = -1;
            for (String s : over) clock = Math.max(clock, SlayerSigns.clock(s));
            // the boss stays 3 minutes, so its own clock is right even if we came in late
            double age = clock >= 0 ? 180 - clock : (now - started) / 1000.0;
            if (age < 45) {
                row("Enrages in", LABEL, Math.round(45 - age) + "s", age > 40 ? RED : WHITE);
                if (age >= 40 && since.putIfAbsent("enrage", now) == null) alert("Enrages in 5 seconds!", ORANGE);
            } else if (age < 57) row("Enraged: hits harder", RED, Math.round(57 - age) + "s", GOLD);
        }
    }

    private static void spider(List<Sign> all, long now) {
        if (!feature.eggs.get() || tier < 3 || conjoined) return;
        List<Sign> eggs = signs(all, null, "EGG");
        int sacs = tier - 1, each = (tier - 2) * 3;
        boolean step = falls(2 / 3.0) | falls(1 / 3.0);
        // one alert for both signs: the health step and the sacs showing up
        if (starts("eggs", step || !eggs.isEmpty(), now) && (step || now - since.getOrDefault("eggs told", 0L) > 20_000)) {
            since.put("eggs told", now);
            alert("Break the " + sacs + " egg sacs!", RED);
        }
        if (!eggs.isEmpty()) {
            row("Egg sacs left", RED, String.valueOf(eggs.size()), WHITE);
            for (Sign s : eggs) marks.add(new Mark(around(s.entity(), 0.5), "Egg sac", ORANGE, true));
        } else if (now - since.getOrDefault("eggs told", 0L) < 10_000) {
            row("Break " + sacs + " egg sacs", RED, each + " hits each", WHITE);
        }
    }

    private static void enderman(Minecraft mc, Player me, Sign boss, long now) {
        int hits = boss == null ? -1 : SlayerSigns.hits(boss.text());
        if (feature.hits.get()) {
            if (starts("shield", hits > 0, now)) alert("Hit shield up: " + hits + " hits", PURPLE);
            if (hits > 0) row("Hit shield", PURPLE, hits + " hits", WHITE);
        }
        if (feature.beams.get() && tier >= 4) {
            boolean sits = body != null && body.isPassenger(); // it only sits still for the beams
            if (starts("beams", sits, now)) alert("Beams! Jump over them, don't run off", RED);
            if (sits) row("Beams", RED, secs(left("beams", BEAMS_MS, now)), GOLD);
        }
        if (feature.glyph.get() && tier >= 2) glyphs(mc, now);
        if (feature.heads.get() && tier >= 3) heads(mc, me);
    }

    /**
     * The beacon the boss holds, then throws somewhere near. You break it by standing on it within 5 seconds. Each of
     * the three signs (held, in the air, a beacon that wasn't there a moment ago) is enough by itself.
     */
    private static void glyphs(Minecraft mc, long now) {
        boolean carrying = body instanceof Enderman man && man.getCarriedBlock() != null && man.getCarriedBlock().is(Blocks.BEACON);
        if (starts("carry", carrying, now)) coming(now, "held");
        if (carrying) {
            carriedAt = now;
            row("Holding a glyph", AQUA, "throws in " + secs(left("carry", 2_000, now)), GOLD);
            marks.add(new Mark(body.getBoundingBox().inflate(0.1), "Glyph", AQUA, false));
        } else if (glyphs.isEmpty()) flying(mc, now);
        if (ticks % 2 == 0) landed(mc, now);
        glyphs.entrySet().removeIf(g -> !mc.level.getBlockState(g.getKey()).is(Blocks.BEACON) || now - g.getValue() > GLYPH_MS + 1000);
        for (var g : glyphs.entrySet()) {
            String left = secs(Math.max(0, (GLYPH_MS - (now - g.getValue())) / 1000.0));
            row("Stand on the glyph", RED, left, GOLD);
            marks.add(new Mark(new AABB(g.getKey()), left, AQUA, true));
        }
    }

    private static void coming(long now, String how) {
        if (now - comingAt > 4_000) alert("Glyph coming: watch where it lands", AQUA);
        comingAt = now;
        if (feature.debug.get()) SkyHubClient.LOGGER.info("[slayer helper] glyph {}", how);
    }

    /** Beacons that are there now but weren't at the last look, inside the part we looked at then. */
    private static void landed(Minecraft mc, long now) {
        BlockPos c = BlockPos.containing(at);
        Set<BlockPos> all = beacons(mc);
        if (beaconsAt != null) for (BlockPos p : all) {
            if (oldBeacons.contains(p) || Math.abs(p.getX() - beaconsAt.getX()) > GLYPH_R || Math.abs(p.getZ() - beaconsAt.getZ()) > GLYPH_R
                    || Math.abs(p.getY() - beaconsAt.getY()) > GLYPH_H) continue;
            boolean mine = now - carriedAt < GLYPH_LOOK_MS || !theirs(Vec3.atCenterOf(p));
            if (feature.debug.get()) SkyHubClient.LOGGER.info("[slayer helper] glyph landed at {} mine={}", p, mine);
            if (mine && glyphs.putIfAbsent(p, now) == null) alert("Glyph landed: stand on it!", RED);
        }
        oldBeacons = all;
        beaconsAt = c;
    }

    /** True if another player's boss is closer to this place than ours, so what is there is likely not for us. */
    private static boolean theirs(Vec3 p) {
        for (Vec3 o : otherBosses) if (o.distanceTo(p) < at.distanceTo(p)) return true;
        return false;
    }

    /** The thrown beacon on its way down: a stand wearing it, or a falling block. */
    private static void flying(Minecraft mc, long now) {
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e.position().distanceTo(at) > GLYPH_R * 1.5) continue;
            Vec3 p;
            if (e instanceof ArmorStand stand && stand.getItemBySlot(EquipmentSlot.HEAD).is(Items.BEACON)) p = e.getEyePosition();
            else if (e instanceof FallingBlockEntity falling && falling.getBlockState().is(Blocks.BEACON)) p = e.getBoundingBox().getCenter();
            else continue;
            if (flyingId != e.getId()) { // where it was first seen says whose boss threw it
                if (now - carriedAt > GLYPH_LOOK_MS && theirs(p)) continue;
                flyingId = e.getId();
                coming(now, "in the air");
            }
            carriedAt = now;
            row("Glyph in the air", AQUA);
            marks.add(new Mark(new AABB(p, p).inflate(0.5), "Glyph", AQUA, true));
            return;
        }
    }

    private static Set<BlockPos> beacons(Minecraft mc) {
        Set<BlockPos> out = new HashSet<>();
        BlockPos c = BlockPos.containing(at);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-GLYPH_R, -GLYPH_H, -GLYPH_R), c.offset(GLYPH_R, GLYPH_H, GLYPH_R)))
            if (mc.level.getBlockState(p).is(Blocks.BEACON)) out.add(p.immutable());
        return out;
    }

    /** Nukekubi heads: heads on armour stands that turn up near you in the last third. Pets are stands with a head too. */
    private static void heads(Minecraft mc, Player me) {
        double h = health();
        boolean last = h >= 0 && h <= 1 / 3.0 + 0.01;
        int count = 0;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof ArmorStand stand) || e.distanceToSqr(me) > 32 * 32) continue;
            if (!stand.getItemBySlot(EquipmentSlot.HEAD).is(Items.PLAYER_HEAD)) continue;
            if (!last) { knownHeads.add(e.getId()); continue; } // was here before the boss could make any
            if (knownHeads.contains(e.getId())) continue;
            if (e.distanceToSqr(me) > 14 * 14 || petTagNear(mc, e)) { if (e.tickCount < 5) knownHeads.add(e.getId()); continue; }
            count++;
            Vec3 eye = e.getEyePosition();
            marks.add(new Mark(new AABB(eye, eye).inflate(0.35), "", PURPLE, false));
        }
        if (count > 0) row("Look at the heads", PURPLE, String.valueOf(count), WHITE);
        if (count > 0 && since.putIfAbsent("heads", 0L) == null) alert("Heads! Look at each one", PURPLE);
    }

    private static boolean petTagNear(Minecraft mc, Entity head) {
        return !mc.level.getEntities(head, head.getBoundingBox().inflate(1, 1.5, 1), e -> {
            String n = SlayerHighlightClient.name(e);
            return n != null && n.contains("[Lv");
        }).isEmpty();
    }

    /** Quazii and Typhoeus, the two demons the Blaze boss splits into; the closest one of each to where the boss was. */
    private static List<Sign> demons(List<Sign> all) {
        List<Sign> out = new ArrayList<>();
        for (String name : new String[]{"quazii", "typhoeus"}) {
            Sign best = null;
            double bestD = 24;
            for (Sign s : all) {
                double d = s.entity().position().distanceTo(at);
                if (s.text().toLowerCase(Locale.ROOT).contains(name) && d < bestD) { bestD = d; best = s; }
            }
            if (best != null) out.add(best);
        }
        return out;
    }

    private static void blaze(Player me, List<Sign> all, Sign boss, List<String> over, List<Sign> demons, long now) {
        if (feature.attunement.get()) {
            List<Shield> open = new ArrayList<>();
            if (boss != null) shieldRow("Boss", boss.entity(), over, open);
            if (open.isEmpty()) for (Sign d : demons)
                shieldRow(d.text().toLowerCase(Locale.ROOT).contains("quazii") ? "Quazii" : "Typhoeus", d.entity(), over(all, d.entity()), open);
            if (open.size() == 1) daggerRow(me, open.getFirst().attunement());
        }
        if (feature.pillar.get()) {
            Sign nearest = null;
            SlayerSigns.Pillar found = null;
            for (Sign s : signs(all, me, "HIT")) {
                SlayerSigns.Pillar p = SlayerSigns.pillar(s.text());
                if (p != null && (nearest == null || s.entity().position().distanceTo(at) < nearest.entity().position().distanceTo(at))) { nearest = s; found = p; }
            }
            if (starts("pillar", found != null, now)) alert("Fire pillar! Hit it 8 times", RED);
            if (found != null) {
                row("Fire pillar: " + found.hits() + " hits", RED, found.seconds() + "s", GOLD);
                Vec3 p = nearest.entity().position();
                marks.add(new Mark(new AABB(p.x - 0.5, p.y - 2, p.z - 0.5, p.x + 0.5, p.y, p.z + 0.5), found.hits() + " hits, " + found.seconds() + "s", RED, true));
            }
        }
        if (feature.pits.get() && tier >= 3 && falls(1 / 3.0)) alert("Fire pits now: keep moving", ORANGE);
    }

    private static void shieldRow(String who, Entity tag, List<String> over, List<Shield> open) {
        Shield shield = null;
        boolean immune = false;
        for (String s : over) {
            if (s.toLowerCase(Locale.ROOT).contains("immune")) immune = true;
            else if (shield == null) shield = SlayerSigns.shield(s);
        }
        if (immune) { row(who, LABEL, "immune", GRAY); return; }
        if (shield == null) return;
        open.add(shield);
        Attunement a = shield.attunement();
        String text = a + (shield.hits() > 0 ? " " + shield.hits() : "");
        row(who, LABEL, text, a.color);
        Vec3 p = tag.position();
        marks.add(new Mark(new AABB(p.x, p.y + 1.4, p.z, p.x, p.y + 1.4, p.z), text, a.color, false)); // no size: only the text
    }

    /** What to do with your daggers for this attunement. The mode is only known if the dagger's description has it. */
    private static void daggerRow(Player me, Attunement want) {
        ItemStack held = me.getMainHandItem();
        Boolean firedust = SlayerSigns.firedustDagger(Text.name(held));
        if (firedust == null) { row("Use the " + want.dagger() + " dagger", want.color); return; }
        if (firedust != want.firedust) { row("Swap to the " + want.dagger() + " dagger", RED); return; }
        Attunement mode = null;
        for (String l : Text.lore(held)) if (mode == null) mode = SlayerSigns.attuned(l);
        if (mode == null) row("Right dagger, needs " + want, want.color);
        else if (mode == want) row("Dagger is right", GREEN);
        else row("Right-click: dagger is on " + mode, RED);
    }

    private static void vampire(Minecraft mc, Player me, List<Sign> all, Sign boss, long now) {
        if (feature.stake.get() && boss != null) {
            double h = health();
            boolean ready = h >= 0 && h <= 0.2 || boss.text().indexOf('҉') >= 0; // Hypixel's own mark for it
            if (ready) row("Use the Steak Stake!", RED);
            if (ready && since.putIfAbsent("stake", now) == null) alert("Steak Stake now!", RED);
        }
        if (feature.claws.get()) {
            boolean claws = !signs(all, null, "TWINCLAWS").isEmpty();
            if (starts("claws", claws, now)) alert("Twinclaws! Holy Ice", RED);
            if (claws) row("Twinclaws: Holy Ice", RED);
        }
        if (feature.mania.get()) {
            boolean mania = !signs(all, null, "MANIA").isEmpty();
            if (starts("mania", mania, now)) alert("Mania! Stand on green", ORANGE);
            if (mania) {
                String under = blockUnder(mc, me);
                boolean green = under.contains("green") || under.contains("lime");
                row(green ? "Mania: you are on green" : "Mania: get on green!", green ? GREEN : RED);
            }
        }
        if (feature.impel.get()) {
            String order = null;
            for (Sign s : signs(all, me, "IMPEL", "CLICK UP", "CLICK DOWN", "JUMP", "SNEAK")) if (order == null) order = SlayerSigns.impel(s.text());
            if (order != null) {
                if (starts("impel " + order, true, now)) alert(order + "!", GOLD);
                row("Impel", GOLD, order, WHITE);
            }
        }
        if (feature.spring.get()) {
            thing(all, me, "KILLER SPRING", "Killer Spring", "left, right, left", SPRING_MS, now);
            thing(all, me, "ICHOR", "Blood Ichor", "lure Twinclaws in", ICHOR_MS, now);
        }
    }

    /** Something the vampire puts down that kills you when its time is up. */
    private static void thing(List<Sign> all, Player me, String word, String name, String how, long lasts, long now) {
        List<Sign> found = signs(all, me, word);
        if (starts(word, !found.isEmpty(), now)) alert(name + ": " + how, RED);
        if (found.isEmpty()) return;
        String left = secs(left(word, lasts, now));
        row(name, RED, left, GOLD);
        marks.add(new Mark(around(found.getFirst().entity(), 0.6), name + " " + left, RED, true));
    }

    /** The id of the first block below your feet, "" when you are high up. */
    private static String blockUnder(Minecraft mc, Player me) {
        BlockPos p = BlockPos.containing(me.getX(), me.getY() + 0.1, me.getZ());
        for (int i = 0; i < 4; i++, p = p.below()) {
            var state = mc.level.getBlockState(p);
            if (!state.isAir()) return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        }
        return "";
    }

    private static AABB around(Entity e, double r) {
        Vec3 p = e.position();
        return new AABB(p.x - r, p.y - r, p.z - r, p.x + r, p.y + r, p.z + r);
    }

    // ---------------- drawing ----------------

    private static void render(WorldRender.Frame frame) {
        if (type == null || marks.isEmpty() && !boomCircle) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        WorldRender.Frame f = frame.occluded(); // never through walls
        for (Mark m : marks) {
            AABB b = m.box();
            boolean textOnly = b.getXsize() == 0;
            if (!textOnly) f.box(b, m.color(), 4f);
            Vec3 top = new Vec3((b.minX + b.maxX) / 2, b.maxY + (textOnly ? 0 : 0.5), (b.minZ + b.maxZ) / 2);
            if (!m.label().isEmpty()) f.label(m.label(), top, 1.5f, m.color());
            if (m.lineTo()) f.line(mc.player.getEyePosition().add(mc.player.getLookAngle().scale(0.6)), b.getCenter(), m.color(), 2f);
        }
        if (boomCircle) {
            List<Vec3> ring = new ArrayList<>();
            for (int i = 0; i <= 48; i++) {
                double a = Math.PI * 2 * i / 48;
                ring.add(new Vec3(at.x + Math.cos(a) * BOOM_R, at.y + 0.15, at.z + Math.sin(a) * BOOM_R));
            }
            f.line(ring, RED, 4f);
        }
    }

    private static HudWidget.Content panel(boolean preview) {
        if (preview) {
            Panel p = new Panel("Inferno 4", RED, new ItemStack(Items.BLAZE_ROD));
            p.line("Health", LABEL, "", WHITE, "58%", WHITE);
            p.line("Boss", LABEL, "", WHITE, "AURIC 5", GOLD);
            p.note("Swap to the Firedust dagger", RED);
            p.line("Next: Demons, pits", LABEL, "", WHITE, "33%", WHITE);
            return p.build();
        }
        if (type == null) return null;
        Panel p = new Panel(conjoined ? "Conjoined Brood" : type.label + " " + tier, RED, icon());
        double h = health();
        if (h >= 0) p.line("Health", LABEL, "", WHITE, Math.round(h * 100) + "%", WHITE);
        for (Row r : rows) {
            if (r.right().isEmpty()) p.note(r.text(), r.color());
            else p.line(r.text(), r.color(), "", WHITE, r.right(), r.rightColor());
        }
        SlayerSigns.Step next = h < 0 || conjoined ? null : SlayerSigns.next(type, tier, h);
        if (next != null) p.line("Next: " + next.what(), LABEL, "", WHITE, Math.round(next.at() * 100) + "%", WHITE);
        return p.isEmpty() ? null : p.build();
    }

    private static ItemStack icon() {
        return new ItemStack(switch (type) {
            case REVENANT -> Items.ROTTEN_FLESH;
            case TARANTULA -> Items.SPIDER_EYE;
            case VOIDGLOOM -> Items.ENDER_PEARL;
            case INFERNO -> Items.BLAZE_ROD;
            default -> Items.REDSTONE;
        });
    }

    // ---------------- debug ----------------

    /** Every text within 16 blocks of the boss, whenever it changes (numbers left out, or it would never stop). */
    private static void log(Minecraft mc, Player me, List<Sign> all) {
        StringBuilder b = new StringBuilder();
        for (Sign s : all) if (s.entity().position().distanceTo(at) < SIGN_RANGE) b.append(" | ").append(s.text());
        boolean sits = body != null && body.isPassenger();
        String under = blockUnder(mc, me);
        String held = (body == null ? "no body" : body.getType().toShortString()) + "/" + (body instanceof Enderman man ? man.getCarriedBlock() : "-");
        String same = (b + " " + sits + held + under).replaceAll("\\d", "");
        if (same.equals(lastLog)) return;
        lastLog = same;
        SkyHubClient.LOGGER.info("[slayer helper] {} tier {} hp {}/{} sits={} holds={} under you={} dagger={} texts:{}", type, tier, hp, maxHp,
                sits, held, under, SlayerSigns.firedustDagger(Text.name(me.getMainHandItem())) == null ? "-" : Text.lore(me.getMainHandItem()), b);
    }
}

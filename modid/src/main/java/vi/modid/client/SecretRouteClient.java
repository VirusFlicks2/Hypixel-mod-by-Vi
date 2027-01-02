package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import vi.modid.dungeons.DungeonMapScanner;
import vi.modid.dungeons.DungeonRooms;
import vi.modid.dungeons.DungeonRun;
import vi.modid.dungeons.DungeonWaypointsFeature;
import vi.modid.dungeons.OdinWaypoint;
import vi.modid.dungeons.SecretRoute;
import vi.modid.render.WorldRender;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.Text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;

/**
 * Keeps the best route through the secrets left in the room you are in up to date, from wherever you stand. This class
 * reads the game (what can be seen from where, what is taken, whether the room is cleared), {@link SecretRoute} does the
 * thinking. Display only: it never moves you or clicks.
 */
public final class SecretRouteClient {
    private SecretRouteClient() {}

    /** Your eyes while you sneak, which you do to Etherwarp. */
    private static final double SNEAK_EYE = 1.27;
    /** Checks from node to node per tick: many at first, then a few, to notice walls that were broken. */
    private static final int FIRST_CHECKS = 120, CHECKS = 20;
    /** Points of a block that are looked at, to know if any of it is in view. */
    private static final double[][] LOOK_AT = {{0.5, 0.98, 0.5}, {0.5, 0.5, 0.5}, {0.02, 0.8, 0.5}, {0.98, 0.8, 0.5}, {0.5, 0.8, 0.02}, {0.5, 0.8, 0.98}};
    /** Other waypoints, such as blocks to break, are still shown this close to the way to the next secret. */
    private static final double NEAR_ROUTE = 5;
    /** Standing this close to the next secret for this many ticks without it being taken: a teammate has it already. */
    private static final double WAIT_REACH = 4;
    private static final int WAIT_TICKS = 100;
    /** Rooms where Hypixel blocks Etherwarp, as seen by players. Not written down by Hypixel. */
    private static final Set<String> NO_WARP = Set.of("Three Weirdos", "Old Trap", "New Trap");
    private static final int COLOR = 0xFF55FFFF, BREAK_COLOR = 0xFFFFAA00, BREAK_FILL = 0x66FFAA00, SECRET_COLOR = 0xFF55FF55, SECRET_FILL = 0x4055FF55;

    private static DungeonWaypointsFeature feature;
    private static DungeonRooms.Current room;
    private static List<OdinWaypoint> source = List.of();
    private static SecretRoute route;
    private static double[][] at;
    private static boolean[][] sees;
    private static int checked; // pairs looked at since the room was entered
    private static int ticks, inRoom, waited, waitedFor = -1;
    private static final Set<Integer> skipped = new HashSet<>();
    private static DungeonMapScanner.State state;
    private static SecretRoute.Plan plan;
    private static boolean nextSeen;
    private static Set<OdinWaypoint> shown = Set.of();

    /** Rooms whose secrets are all found, by the action bar's "3/3 Secrets". */
    private static final Set<DungeonRooms.Current> finished = new HashSet<>();
    private static Object lastLevel;
    private static String lastLog = "";

    public static void register(DungeonWaypointsFeature f) {
        feature = f;
        ClientTickEvents.END_CLIENT_TICK.register(SecretRouteClient::tick);
        ChatFeed.register((message, overlay) -> { if (overlay) actionBar(Text.strip(message.getString())); });
    }

    private static void actionBar(String s) {
        // the line can still be about the room before for a moment
        if (room == null || inRoom < 40) return;
        Matcher m = DungeonMapClient.ACTION_SECRETS.matcher(s);
        if (!m.find()) return;
        int found = Integer.parseInt(m.group(1)), total = Integer.parseInt(m.group(2));
        if (total > 0 && found >= total && finished.add(room)) log("all " + total + " secrets found in " + room.name());
    }

    private static void tick(Minecraft mc) {
        if (mc.level != lastLevel) { lastLevel = mc.level; finished.clear(); room = null; plan = null; }
        DungeonRooms.Current now = feature.isEnabled() && feature.route.get() && mc.player != null ? DungeonRooms.current() : null;
        if (now == null) { room = null; plan = null; return; }
        List<OdinWaypoint> list = feature.in(now.name());
        if (!now.equals(room) || list != source) enter(now, list);
        inRoom++;
        if (++ticks % 20 == 0 || inRoom == 1) {
            DungeonMapScanner.State s = DungeonMapClient.stateHere(mc);
            if (s != null) state = s; // the map can be gone for a moment
        }
        if (!wanted()) { plan = null; return; }
        look(mc);
        if (plan != null) {
            int next = plan.stops().get(0);
            SecretPathClient.tick(mc, BlockPos.containing(at[next][0], route.node(next).y(), at[next][2]), at[next], route.isSpot(next), warp());
        }
        int n = route.size();
        if (checked < n * n || ticks % 5 != 0) return;

        Vec3 p = mc.player.position();
        double[] me = {p.x, p.y, p.z};
        boolean[] iSee = new boolean[n], taken = new boolean[n];
        Vec3 eye = p.add(0, SNEAK_EYE, 0);
        for (int i = 0; i < n; i++) {
            taken[i] = route.isSpot(i) || skipped.contains(i) || SecretsTaken.taken(now.name(), route.node(i));
            iSee[i] = visible(mc, eye, i);
        }
        plan = route.plan(me, at, iSee, sees, taken, warp(), plan);
        if (plan == null) { shown = Set.of(); log("nothing left in " + now.name()); return; }
        nextSeen = iSee[plan.stops().get(0)];
        shown = needed(p);
        skipIfGone(p);
        logPlan();
    }

    /** How far you can Etherwarp in this room, 0 if not at all. */
    private static double warp() { return feature.canWarp.get() && !NO_WARP.contains(room.name()) ? feature.warpRange.get() : 0; }

    private static boolean wanted() {
        if (route.size() == 0 || finished.contains(room) || state == DungeonMapScanner.State.ALL_SECRETS) return false;
        // without a readable map nobody knows if the room is cleared, so the route shows then
        return !feature.routeCleared.get() || state == null || state == DungeonMapScanner.State.CLEARED;
    }

    private static void enter(DungeonRooms.Current now, List<OdinWaypoint> list) {
        room = now;
        source = list;
        route = new SecretRoute(list);
        int n = route.size();
        at = new double[n][];
        for (int i = 0; i < n; i++) {
            OdinWaypoint w = route.node(i);
            at[i] = new double[]{now.placement().blockX(w) + 0.5, w.y() + (route.isSpot(i) ? 1 : 0.5), now.placement().blockZ(w) + 0.5};
        }
        sees = new boolean[n][n];
        SecretPathClient.enter(now.placement(), list, Minecraft.getInstance());
        checked = 0;
        inRoom = 0;
        plan = null;
        state = null;
        skipped.clear();
        waited = 0;
        waitedFor = -1;
    }

    /** Checks the next few pairs of places: can one be seen from the other? */
    private static void look(Minecraft mc) {
        int n = route.size(), all = n * n;
        for (int k = checked < all ? FIRST_CHECKS : CHECKS; k > 0; k--) {
            int i = checked / n % n, j = checked % n;
            checked++;
            if (checked == all * 2) checked = all; // go round again, and stay past the first round
            if (i != j) sees[i][j] = visible(mc, new Vec3(at[i][0], at[i][1] + (route.isSpot(i) ? SNEAK_EYE : 1), at[i][2]), j)
                    || !route.isSpot(i) && route.isSpot(j) && sees[j][i];
        }
    }

    private static boolean visible(Minecraft mc, Vec3 from, int node) {
        BlockPos b = BlockPos.containing(at[node][0], route.node(node).y(), at[node][2]);
        for (double[] o : LOOK_AT) {
            BlockHitResult hit = mc.level.clip(new ClipContext(from, new Vec3(b.getX() + o[0], b.getY() + o[1], b.getZ() + o[2]),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(b)) return true;
        }
        return false;
    }

    /** A teammate may have taken a secret without this game seeing it. Don't keep sending you there. */
    private static void skipIfGone(Vec3 me) {
        int goal = plan.secrets().get(0);
        if (goal != waitedFor) { waitedFor = goal; waited = 0; }
        if (me.add(0, 1, 0).distanceTo(point(goal)) > WAIT_REACH) return;
        if ((waited += 5) < WAIT_TICKS) return;
        skipped.add(goal);
        log("skipped '" + route.node(goal).title() + "', you were next to it and it was not taken");
    }

    private static Vec3 point(int node) { return new Vec3(at[node][0], at[node][1], at[node][2]); }

    /** The waypoints that matter right now: the way to the next secret, and what is near it. */
    private static Set<OdinWaypoint> needed(Vec3 me) {
        Set<OdinWaypoint> out = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<OdinWaypoint> nodes = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int i = 0; i < route.size(); i++) nodes.add(route.node(i));
        for (int i : plan.stops()) out.add(route.node(i));
        out.add(route.node(plan.secrets().get(0)));
        for (OdinWaypoint w : source) {
            if (nodes.contains(w)) continue;
            Vec3 c = new Vec3(room.placement().blockX(w) + 0.5, w.y() + 0.5, room.placement().blockZ(w) + 0.5), a = me.add(0, 1, 0);
            for (int i : plan.stops()) {
                Vec3 b = point(i), ab = b.subtract(a);
                double t = ab.lengthSqr() < 1e-6 ? 0 : Math.clamp(c.subtract(a).dot(ab) / ab.lengthSqr(), 0, 1);
                if (a.add(ab.scale(t)).distanceTo(c) <= NEAR_ROUTE) { out.add(w); break; }
                a = b;
            }
        }
        return out;
    }

    /** True if this waypoint should be left out because the route doesn't need it now. */
    static boolean hides(OdinWaypoint w) {
        if (plan == null) return false;
        // drawn by the route itself, as an outline and as blocks to break
        return feature.routeOnly.get() && !shown.contains(w) || feature.outline.get() && w == route.node(plan.secrets().get(0))
                || broken(w);
    }

    /** A block to break that is gone already. */
    private static boolean broken(OdinWaypoint w) {
        Minecraft mc = Minecraft.getInstance();
        return SecretPathClient.isBreak(w) && mc.level != null
                && mc.level.getBlockState(new BlockPos(room.placement().blockX(w), w.y(), room.placement().blockZ(w))).isAir();
    }

    /** The line to the next stop, what to do there, the blocks to break first, and the next secret's outline. */
    static void draw(DungeonWaypointsFeature f, WorldRender.Frame frame) {
        Minecraft mc = Minecraft.getInstance();
        if (plan == null || mc.player == null || mc.level == null) return;
        float width = f.width.get().floatValue() + 1;
        int next = plan.stops().get(0);
        Vec3 cam = frame.cameraPos(), to = point(next).add(0, route.isSpot(next) ? 0.05 : 0, 0);
        Vec3 start = cam.add(Vec3.directionFromRotation(mc.player.getXRot(), mc.player.getYRot()).scale(1.5)).add(0, -0.4, 0);
        if (SecretPathClient.direct()) {
            frame.line(start, to, COLOR, width);
        } else {
            // start a few blocks ahead, so the line doesn't run through your feet
            List<Vec3> way = SecretPathClient.line(mc.player.position());
            int i = 0;
            while (i < way.size() - 1 && way.get(i).distanceTo(mc.player.position()) < 3) i++;
            if (!way.isEmpty()) {
                List<Vec3> line = new ArrayList<>(way.subList(i, way.size()));
                line.add(0, start);
                frame.line(line, COLOR, width);
                if (SecretPathClient.arrives() && route.isSpot(next) && way.get(way.size() - 1).distanceTo(to) > 3)
                    label(f, frame, "Etherwarp from here", way.get(way.size() - 1).add(0, 1, 0), COLOR);
            }
        }
        // the jumps after that, where one stop can be seen from the other
        for (int k = 0; k + 1 < plan.stops().size(); k++) {
            int a = plan.stops().get(k), b = plan.stops().get(k + 1);
            if (sees[a][b]) frame.line(point(a).add(0, 0.05, 0), point(b), (COLOR & 0xFFFFFF) | 0x90000000, width - 1);
        }
        if (route.isSpot(next)) {
            frame.box(new AABB(BlockPos.containing(at[next][0], route.node(next).y(), at[next][2])).inflate(0.03), COLOR, width);
            label(f, frame, nextSeen && cam.distanceTo(to) <= warp() ? "Etherwarp here" : "Go here", to.add(0, 0.9, 0), COLOR);
        }
        drawBreaks(mc, f, frame, width);
        drawSecret(mc, f, frame, width);
    }

    private static void drawBreaks(Minecraft mc, DungeonWaypointsFeature f, WorldRender.Frame frame, float width) {
        Vec3 cam = frame.cameraPos(), nearest = null;
        for (BlockPos b : SecretPathClient.breaks(mc)) {
            AABB box = new AABB(b).inflate(0.01);
            frame.filledBox(box, BREAK_FILL);
            frame.box(box, BREAK_COLOR, width);
            Vec3 c = Vec3.atCenterOf(b);
            if (nearest == null || cam.distanceTo(c) < cam.distanceTo(nearest)) nearest = c;
        }
        if (nearest == null) return;
        Vec3 out = cam.subtract(nearest);
        label(f, frame, "Break", nearest.add(out.normalize().scale(Math.clamp(out.length() - 0.5, 0, 1))), BREAK_COLOR);
    }

    /** Only the secret the line leads to: the chest, lever or skull itself, the item lying there, or the bat. */
    private static void drawSecret(Minecraft mc, DungeonWaypointsFeature f, WorldRender.Frame frame, float width) {
        int goal = plan.secrets().get(0);
        OdinWaypoint w = route.node(goal);
        if (f.outline.get()) {
            AABB box = secretBox(mc, w, BlockPos.containing(at[goal][0], w.y(), at[goal][2])).inflate(0.02);
            frame.filledBox(box, SECRET_FILL);
            frame.box(box, SECRET_COLOR, width + 1);
        }
        int more = plan.secrets().size() - 1;
        label(f, frame, (w.title() == null ? "Next secret" : "Next secret: " + w.title()) + (more > 0 ? " (" + more + " more)" : ""),
                point(goal).add(0, 1.2, 0), SECRET_COLOR);
    }

    private static AABB secretBox(Minecraft mc, OdinWaypoint w, BlockPos b) {
        var shape = mc.level.getBlockState(b).getShape(mc.level, b);
        if (!shape.isEmpty()) return shape.bounds().move(b);
        Vec3 c = Vec3.atCenterOf(b);
        boolean bat = w.title() != null && w.title().toLowerCase(java.util.Locale.ROOT).contains("bat");
        net.minecraft.world.entity.Entity best = null;
        double near = bat ? 10 : 2;
        for (var e : mc.level.entitiesForRendering()) {
            if (!(bat ? e instanceof net.minecraft.world.entity.ambient.Bat : e instanceof net.minecraft.world.entity.item.ItemEntity)) continue;
            double d = e.position().distanceTo(c);
            if (d < near) { near = d; best = e; }
        }
        return best == null ? new AABB(b) : best.getBoundingBox().inflate(0.1);
    }

    private static void label(DungeonWaypointsFeature f, WorldRender.Frame frame, String text, Vec3 at, int color) {
        if (f.titles.get()) frame.label(text, at, (float) (f.titleSize.get() * 1.8 * Math.max(1, frame.cameraPos().distanceTo(at) / 14)), color);
    }

    /** For checks: blocks to break now, and whether the line goes straight there. */
    public static String describeWay() {
        return plan == null ? "none" : "direct=" + SecretPathClient.direct() + " arrives=" + SecretPathClient.arrives() + " break="
                + SecretPathClient.breaks(Minecraft.getInstance()).size();
    }

    /** For the log and for checks: the stops to the next secret and the order of the secrets left. */
    public static String describe() {
        if (plan == null) return "none";
        StringBuilder s = new StringBuilder("stops=");
        for (int i : plan.stops()) s.append(route.node(i).title()).append(", ");
        s.append("order=");
        for (int i : plan.secrets()) s.append(route.node(i).title()).append(", ");
        return s.toString();
    }

    private static void logPlan() {
        if (DungeonRun.debug()) log(room.name() + " map=" + state + " seen=" + nextSeen + " warp=" + warp() + " way=" + (SecretPathClient.direct() ? "straight" : SecretPathClient.arrives() ? "around" : "unknown") + " " + describe());
    }

    private static void log(String s) {
        if (!DungeonRun.debug() || s.equals(lastLog)) return;
        lastLog = s;
        SkyHubClient.LOGGER.info("[dungeon] route: {}", s);
    }
}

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
    private static final int COLOR = 0xFF55FFFF;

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

    /** The waypoints that matter right now: the way to the next secret, what is near it, and the secrets after it. */
    private static Set<OdinWaypoint> needed(Vec3 me) {
        Set<OdinWaypoint> out = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<OdinWaypoint> nodes = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int i = 0; i < route.size(); i++) nodes.add(route.node(i));
        for (int i : plan.stops()) out.add(route.node(i));
        for (int i : plan.secrets()) out.add(route.node(i));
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
    static boolean hides(OdinWaypoint w) { return plan != null && feature.routeOnly.get() && !shown.contains(w); }

    /** A waypoint's name, with its place in the order in front if it is one of the secrets left. */
    static String name(OdinWaypoint w) {
        if (plan != null && w.secret()) for (int i = 0; i < plan.secrets().size(); i++)
            if (route.node(plan.secrets().get(i)) == w) return (i + 1) + ". " + (w.title() == null ? "secret" : w.title());
        return w.title();
    }

    /** The line to the next secret, and what to do first. */
    static void draw(DungeonWaypointsFeature f, WorldRender.Frame frame) {
        Minecraft mc = Minecraft.getInstance();
        if (plan == null || mc.player == null) return;
        float width = f.width.get().floatValue() + 1;
        int next = plan.stops().get(0);
        Vec3 cam = frame.cameraPos(), to = point(next).add(0, route.isSpot(next) ? 0.05 : 0, 0);
        Vec3 look = Vec3.directionFromRotation(mc.player.getXRot(), mc.player.getYRot());
        frame.line(cam.add(look.scale(1.5)).add(0, -0.4, 0), to, COLOR, width);
        List<Vec3> after = new ArrayList<>();
        for (int i : plan.stops()) after.add(point(i).add(0, route.isSpot(i) ? 0.05 : 0, 0));
        frame.line(after, (COLOR & 0xFFFFFF) | 0x90000000, width - 1);
        BlockPos b = BlockPos.containing(at[next][0], route.node(next).y(), at[next][2]);
        frame.box(new AABB(b).inflate(0.03), COLOR, width);
        if (!f.titles.get()) return;
        double far = cam.distanceTo(to);
        String what = route.isSpot(next) ? nextSeen && cam.distanceTo(to) <= warp() ? "Etherwarp here" : "Go here" : "Next secret";
        frame.label(what, to.add(0, route.isSpot(next) ? 0.9 : 1.2, 0), (float) (f.titleSize.get() * 1.8 * Math.max(1, far / 14)), COLOR);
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
        if (DungeonRun.debug()) log(room.name() + " map=" + state + " seen=" + nextSeen + " warp=" + warp() + " " + describe());
    }

    private static void log(String s) {
        if (!DungeonRun.debug() || s.equals(lastLog)) return;
        lastLog = s;
        SkyHubClient.LOGGER.info("[dungeon] route: {}", s);
    }
}

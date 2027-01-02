package vi.modid.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import vi.modid.dungeons.OdinWaypoint;
import vi.modid.dungeons.RoutePath;
import vi.modid.dungeons.RoutePath.Cell;
import vi.modid.dungeons.RoutePath.Pos;
import vi.modid.dungeons.RoomShape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The way to the next stop of the secret route: straight if the stop is in view, otherwise around what is in the way.
 * Reads the blocks for {@link RoutePath}, a few at a time, and knows which blocks the route says to break.
 */
final class SecretPathClient {
    private SecretPathClient() {}

    private static final double SNEAK_EYE = 1.27;
    private static final int PLACES_PER_TICK = 500, AGAIN_TICKS = 10;
    /** A "boom" waypoint is where Superboom goes: the cracked bricks this close to it are what it breaks. */
    private static final int BOOM_REACH = 2;

    private static final Set<Pos> breakable = new HashSet<>();
    private static BlockPos target;
    private static double warp;
    private static RoutePath search;
    private static RoutePath.Way way;
    private static int age;
    private static final Map<Pos, Cell> seen = new HashMap<>();
    /** Blocks between you and the stop, when it can be seen once they are gone. */
    private static List<Pos> inTheWay;

    static void enter(RoomShape.Placement p, List<OdinWaypoint> waypoints, Minecraft mc) {
        clear();
        breakable.clear();
        for (OdinWaypoint w : waypoints) {
            BlockPos b = new BlockPos(p.blockX(w), w.y(), p.blockZ(w));
            if (isBreak(w)) breakable.add(pos(b));
            else if (w.title() != null && w.title().toLowerCase(Locale.ROOT).startsWith("boom"))
                for (BlockPos c : BlockPos.betweenClosed(b.offset(-BOOM_REACH, -BOOM_REACH, -BOOM_REACH), b.offset(BOOM_REACH, BOOM_REACH, BOOM_REACH)))
                    if (mc.level.getBlockState(c).is(Blocks.CRACKED_STONE_BRICKS)) breakable.add(pos(c));
        }
    }

    static void clear() { target = null; search = null; way = null; inTheWay = null; }

    /** True if this waypoint is a block to break: the red ones, without a name or called "break". */
    static boolean isBreak(OdinWaypoint w) {
        int r = w.argb() >> 16 & 255, g = w.argb() >> 8 & 255, b = w.argb() & 255;
        return !w.secret() && w.argb() >>> 24 != 0 && r > 200 && g < 100 && b < 100
                && (w.title() == null || w.title().isBlank() || w.title().toLowerCase(Locale.ROOT).contains("break"));
    }

    /** Called every tick while a route shows. */
    static void tick(Minecraft mc, BlockPos to, double[] at, boolean isSpot, double range) {
        if (!to.equals(target) || range != warp) {
            clear();
            target = to;
            warp = range;
            age = AGAIN_TICKS;
        }
        age++;
        Vec3 me = mc.player.position();
        if (age % 5 == 0 || inTheWay == null && way == null) {
            double far = me.distanceTo(new Vec3(at[0], at[1], at[2]));
            List<Pos> l = look(mc, me.x, me.y, me.z);
            // in view counts if you can warp there, or if it is next to you
            inTheWay = l != null && (far <= warp || far < 5) ? l : null;
        }
        if (inTheWay != null) { search = null; way = null; return; }
        if (search == null && age >= AGAIN_TICKS) {
            age = 0;
            seen.clear();
            search = new RoutePath(new RoutePath.World() {
                @Override public Cell at(int x, int y, int z) { return seen.computeIfAbsent(new Pos(x, y, z), p -> cell(mc, p)); }
                @Override public List<Pos> look(double x, double y, double z) { return SecretPathClient.look(mc, x, y, z); }
            }, pos(mc.player.blockPosition()), at, isSpot, range);
        }
        if (search == null) return;
        RoutePath.Way w = search.search(PLACES_PER_TICK);
        if (w != null) { way = w; search = null; }
    }

    private static Cell cell(Minecraft mc, Pos p) {
        BlockPos b = new BlockPos(p.x(), p.y(), p.z());
        if (!mc.level.hasChunkAt(b)) return Cell.SOLID;
        BlockState s = mc.level.getBlockState(b);
        if (s.isAir()) return Cell.FREE;
        if (s.getFluidState().is(FluidTags.LAVA)) return Cell.AVOID;
        if (s.is(BlockTags.CLIMBABLE) || s.getFluidState().is(FluidTags.WATER) && s.getCollisionShape(mc.level, b).isEmpty()) return Cell.CLIMB;
        var shape = s.getCollisionShape(mc.level, b);
        if (shape.isEmpty() || shape.max(net.minecraft.core.Direction.Axis.Y) < 0.3) return Cell.FREE;
        return breakable.contains(p) ? Cell.BREAK : Cell.SOLID;
    }

    /** The blocks to break to see the stop from above these feet, empty if it is in view, null if a wall is in the way. */
    private static List<Pos> look(Minecraft mc, double x, double y, double z) {
        Vec3 from = new Vec3(x, y + SNEAK_EYE, z);
        List<Pos> best = null;
        for (double h : new double[]{0.98, 0.5}) {
            List<Pos> l = ray(mc, from, new Vec3(target.getX() + 0.5, target.getY() + h, target.getZ() + 0.5));
            if (l != null && (best == null || l.size() < best.size())) best = l;
            if (best != null && best.isEmpty()) break;
        }
        return best;
    }

    private static List<Pos> ray(Minecraft mc, Vec3 from, Vec3 to) {
        List<Pos> out = new ArrayList<>();
        Vec3 step = to.subtract(from).normalize().scale(0.1);
        for (int i = 0; i < 12; i++) {
            BlockHitResult hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target)) return out;
            BlockPos b = hit.getBlockPos();
            if (!breakable.contains(pos(b))) return null;
            out.add(pos(b));
            // go on behind it
            from = hit.getLocation().add(step);
            for (int k = 0; k < 20 && BlockPos.containing(from).equals(b); k++) from = from.add(step);
        }
        return null;
    }

    /** The blocks to break now: those on the way, with the rest of the same wall, if they are still there. */
    static Set<BlockPos> breaks(Minecraft mc) {
        List<Pos> todo = new ArrayList<>(inTheWay != null ? inTheWay : way != null ? way.breaks() : List.of());
        Set<Pos> all = new HashSet<>(todo);
        while (!todo.isEmpty()) {
            Pos p = todo.remove(todo.size() - 1);
            for (int[] d : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                Pos q = new Pos(p.x() + d[0], p.y() + d[1], p.z() + d[2]);
                if (breakable.contains(q) && all.add(q)) todo.add(q);
            }
        }
        Set<BlockPos> out = new HashSet<>();
        for (Pos p : all) {
            BlockPos b = new BlockPos(p.x(), p.y(), p.z());
            if (!mc.level.getBlockState(b).getCollisionShape(mc.level, b).isEmpty()) out.add(b);
        }
        return out;
    }

    /** True if the stop is in view, or will be once the marked blocks are broken. */
    static boolean direct() { return inTheWay != null; }

    /** True if you can warp from the end of the line. */
    static boolean arrives() { return way != null && way.arrives(); }

    /** The way on foot as points above the floor, from you on. Empty while it is being worked out. */
    static List<Vec3> line(Vec3 me) {
        if (way == null) return List.of();
        List<double[]> pts = new ArrayList<>();
        for (Pos p : way.points()) pts.add(new double[]{p.x() + 0.5, p.y() + 0.4, p.z() + 0.5});
        int near = 0;
        double best = Double.MAX_VALUE;
        for (int i = 0; i < pts.size(); i++) {
            double[] p = pts.get(i);
            double d = me.distanceToSqr(p[0], p[1] - 0.4, p[2]);
            if (d <= best) { best = d; near = i; }
        }
        List<Vec3> out = new ArrayList<>();
        for (double[] p : RoutePath.curve(pts.subList(near, pts.size()))) out.add(new Vec3(p[0], p[1], p[2]));
        return out;
    }

    private static Pos pos(BlockPos b) { return new Pos(b.getX(), b.getY(), b.getZ()); }
}

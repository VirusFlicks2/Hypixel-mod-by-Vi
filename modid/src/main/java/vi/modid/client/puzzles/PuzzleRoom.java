package vi.modid.client.puzzles;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vi.modid.dungeons.RoomShape;
import vi.modid.render.WorldRender;

/** The puzzle room you are in. Places are measured from the room's own corner, so they are the same however it is turned. */
record PuzzleRoom(String name, RoomShape.Placement placement, ClientLevel level) {
    BlockPos at(int x, int y, int z) { return new BlockPos(placement.worldX(x, z), y, placement.worldZ(x, z)); }

    Vec3 middle(int x, double y, int z) { return new Vec3(placement.worldX(x, z) + 0.5, y, placement.worldZ(x, z) + 0.5); }

    BlockState block(int x, int y, int z) { return level.getBlockState(at(x, y, z)); }

    boolean loaded(int x, int z) {
        return level.getChunkSource().getChunkNow(placement.worldX(x, z) >> 4, placement.worldZ(x, z) >> 4) != null;
    }

    int roomX(BlockPos p) { return placement.roomX(p.getX(), p.getZ()); }
    int roomZ(BlockPos p) { return placement.roomZ(p.getX(), p.getZ()); }

    /** The whole room, for finding its mobs, signs and frames. */
    AABB bounds() { return new AABB(at(0, 0, 0)).minmax(new AABB(at(30, 0, 30))).setMinY(0).setMaxY(200); }

    /** A filled box with an outline around a block. */
    static void mark(WorldRender.Frame f, BlockPos p, int color, float width) { mark(f, new AABB(p).inflate(0.004), color, width); }

    static void mark(WorldRender.Frame f, AABB box, int color, float width) {
        f.filledBox(box, color & 0xFFFFFF | 0x60000000);
        f.box(box, color, width);
    }

    /** Text that stays readable from across the room. */
    static void text(WorldRender.Frame f, String s, Vec3 at, int color) {
        f.label(s, at, (float) textScale(f, at), color);
    }

    static double textScale(WorldRender.Frame f, Vec3 at) { return Math.max(1.5, at.distanceTo(f.cameraPos()) / 6); }
}

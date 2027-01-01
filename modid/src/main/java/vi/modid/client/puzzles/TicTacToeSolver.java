package vi.modid.client.puzzles;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import vi.modid.dungeons.RoomShape;
import vi.modid.dungeons.puzzles.TicTacToe;
import vi.modid.render.WorldRender;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Tic Tac Toe: marks the square to click. The taken squares are item frames holding a map with an X or an O drawn on it.
 * Where the board hangs and the two map colours were looked up in Skyblocker; none of its code is used.
 */
final class TicTacToeSolver extends PuzzleSolver {
    private static final int WALL_X = 8, LEFT_Z = 17, TOP_Y = 72;
    private static final int MIDDLE_PIXEL = 64 * 128 + 64, X_COLOR = 114, O_COLOR = 33;

    private record Square(BlockPos pos, int color) {}

    private BlockPos best;

    @Override void tick(Minecraft mc, PuzzleRoom room) {
        best = null;
        List<Square> taken = new ArrayList<>();
        for (ItemFrame frame : room.level().getEntitiesOfClass(ItemFrame.class, room.bounds())) {
            ItemStack item = frame.getItem();
            if (item.get(DataComponents.MAP_ID) == null) continue;
            MapItemSavedData map = MapItem.getSavedData(item, room.level());
            if (map == null) return; // its picture hasn't arrived yet
            taken.add(new Square(frame.blockPosition(), map.colors[MIDDLE_PIXEL] & 0xFF));
        }
        if (taken.isEmpty()) return;
        PuzzleRoom turned = facing(room, taken);
        if (turned == null) { log("frames are not where the board should be: " + taken); return; }
        char[] board = new char[9];
        Arrays.fill(board, '.');
        for (Square s : taken) board[square(turned, s.pos)] = s.color == X_COLOR ? 'X' : s.color == O_COLOR ? 'O' : '?';
        String text = new String(board);
        if (text.contains("?")) { log("unknown map colours: " + taken); return; }
        int move = TicTacToe.bestMove(board);
        log(text + " -> " + move);
        if (move >= 0) best = turned.at(WALL_X, TOP_Y - move / 3, LEFT_Z - move % 3);
    }

    /** The turn of the room in which every frame is on the board. */
    private static PuzzleRoom facing(PuzzleRoom room, List<Square> taken) {
        if (fits(room, taken)) return room;
        for (RoomShape.Turn t : RoomShape.Turn.values()) {
            PuzzleRoom r = new PuzzleRoom(room.name(), room.placement().turned(t), room.level());
            if (fits(r, taken)) return r;
        }
        return null;
    }

    private static boolean fits(PuzzleRoom room, List<Square> taken) {
        return taken.stream().allMatch(s -> square(room, s.pos) >= 0);
    }

    /** 0 is top left, 8 is bottom right, -1 is not on the board. */
    private static int square(PuzzleRoom room, BlockPos p) {
        int row = TOP_Y - p.getY(), col = LEFT_Z - room.roomZ(p);
        return Math.abs(room.roomX(p) - WALL_X) > 1 || row < 0 || row > 2 || col < 0 || col > 2 ? -1 : row * 3 + col;
    }

    @Override void draw(WorldRender.Frame f, PuzzleRoom room, float width) {
        if (best != null) PuzzleRoom.mark(f, best, GREEN, width);
    }

    @Override void reset() { best = null; }
}

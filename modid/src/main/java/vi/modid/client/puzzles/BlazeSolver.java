package vi.modid.client.puzzles;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import vi.modid.render.WorldRender;
import vi.modid.skyblock.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Higher or Lower: the blaze to shoot now is green, the one after it yellow, with a line between them. */
final class BlazeSolver extends PuzzleSolver {
    /** "[Lv15] Blaze 12,000/12,000❤": its full health is what counts. */
    private static final Pattern TAG = Pattern.compile("Blaze\\s.*?/([\\d,]+)❤");

    private record Target(ArmorStand tag, int health) {}

    private List<Target> order = List.of();

    @Override void tick(Minecraft mc, PuzzleRoom room) {
        List<Target> found = new ArrayList<>();
        for (ArmorStand s : room.level().getEntitiesOfClass(ArmorStand.class, room.bounds())) {
            Matcher m = TAG.matcher(Text.strip(s.getName().getString()));
            if (m.find() && s.isAlive()) found.add(new Target(s, (int) Text.amount(m.group(1))));
        }
        found.sort(Comparator.comparingInt(Target::health));
        if (room.name().equals("Lower Blaze")) found = found.reversed(); // blazes below the way in: most health first
        order = found;
        log(room.name() + " " + found.stream().map(Target::health).toList());
    }

    @Override void draw(WorldRender.Frame f, PuzzleRoom room, float width) {
        for (int i = Math.min(2, order.size()) - 1; i >= 0; i--) {
            AABB box = box(order.get(i).tag);
            PuzzleRoom.mark(f, box, i == 0 ? GREEN : YELLOW, width);
            if (i == 1) f.line(box(order.get(0).tag).getCenter(), box.getCenter(), YELLOW, width);
        }
    }

    /** The blaze hangs just below its name. */
    private static AABB box(ArmorStand tag) { return new AABB(tag.getX() - 0.5, tag.getY() - 2, tag.getZ() - 0.5, tag.getX() + 0.5, tag.getY(), tag.getZ() + 0.5); }

    @Override void reset() { order = List.of(); }
}

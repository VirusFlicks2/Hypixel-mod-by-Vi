package vi.modid.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import vi.modid.client.PartyFinderClient.Group;
import vi.modid.client.PartyFinderClient.Member;
import vi.modid.client.gui.Rounded;
import vi.modid.client.gui.Ui;
import vi.modid.dungeons.PartyFinderFeature;
import vi.modid.skyblock.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The fancy Party Finder: groups edged by whether your class is free, and a card beside them for the one you point at. */
final class PartyFinderMenu extends FancyMenu {
    private static final int FREE = Ui.GREEN, OTHER = Ui.ACCENT, TAKEN = 0xFFE0A030, LOCKED = 0xFF606070, AVOID = 0xFFFF4040;
    private static final int MIN_CARD = 100, BIG_CARD = 160, GAP = 8;
    private static final Pattern FLOOR = Pattern.compile("^Floor: (?:Floor )?(Entrance|[IVX]+|\\d+)$");

    private final PartyFinderFeature feature;

    PartyFinderMenu(PartyFinderFeature feature) { this.feature = feature; }

    @Override
    protected boolean handles(AbstractContainerScreen<?> menu) {
        return feature.isEnabled() && feature.fancy.get() && PartyFinderClient.isPartyFinder(menu);
    }

    @Override
    protected int accent() { return Ui.ACCENT; }

    @Override
    protected void layout(Screen screen, int bottom) {
        px = left - 4;
        pw = menuW + 8;
        py = top - 4;
        ph = bottom + (feature.others().isEmpty() ? 18 : 29) - py;
    }

    @Override
    protected float size() { return feature.size.get().floatValue(); }

    @Override
    protected int beside() { return GAP + BIG_CARD; }

    /** Room for the card at the right of the menu. */
    private int cardWidth(Screen screen) { return Math.min(190, (int) ((screen.width - 4 - shiftX) / scale) - (px + pw) - GAP); }

    @Override
    protected boolean explained(Screen screen, ItemStack stack) {
        return cardWidth(screen) >= MIN_CARD && PartyFinderClient.group(stack) != null;
    }

    @Override
    protected int edge(ItemStack stack) {
        Group group = PartyFinderClient.group(stack);
        return group == null ? 0 : color(group);
    }

    private int color(Group group) {
        if (group.members().stream().anyMatch(m -> feature.avoidNote(m.name()) != null)) return AVOID;
        if (group.locked()) return LOCKED;
        return fitColor(group);
    }

    private int fitColor(Group group) {
        return switch (feature.fit(group.classes())) {
            case MINE -> FREE;
            case OTHER -> OTHER;
            case NONE -> TAKEN;
        };
    }

    /** The floor in the corner and how many are in the group. */
    @Override
    protected void badge(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        Group group = PartyFinderClient.group(stack);
        if (group == null) return;
        var font = Minecraft.getInstance().font;
        g.nextStratum();
        String n = String.valueOf(group.members().size()), floor = floor(group);
        g.text(font, n, x + 17 - font.width(n), y + 9, Ui.WHITE);
        if (floor.isEmpty()) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        // on a larger menu there is room for a label a little over half size, in whole screen pixels
        float pixel = scale * (float) Minecraft.getInstance().getWindow().getGuiScale(), small = scale == 1 ? 0.5f : Math.round(pixel * 0.6f) / pixel;
        g.pose().scale(small, small);
        g.fill(0, 0, font.width(floor) + 3, 11, 0xC0101018);
        g.text(font, floor, 2, 2, accent());
        g.pose().popMatrix();
    }

    private static String floor(Group group) {
        boolean master = false;
        String floor = "";
        for (String l : group.info()) {
            if (l.startsWith("Dungeon: ")) master = l.contains("Master");
            Matcher m = FLOOR.matcher(l);
            if (m.matches()) floor = m.group(1);
        }
        if (floor.isEmpty()) return "";
        if (floor.equals("Entrance")) return "E";
        return (master ? "M" : "F") + (Character.isDigit(floor.charAt(0)) ? floor : vi.modid.dungeons.DungeonRun.roman(floor));
    }

    @Override
    protected void extras(GuiGraphicsExtractor g, Screen screen, List<Slot> shown, Slot hovered, int mx, int my) {
        String mine = feature.mine();
        boolean others = !feature.others().isEmpty();
        int y = py + ph - 12, x = px + 8;
        if (others) {
            int after = mine.isEmpty() ? x : key(g, x, y - 11, mine + " free", FREE);
            key(g, after, y - 11, mine.isEmpty() ? "A class you'd play is free" : "Other class free", OTHER);
        } else {
            x = key(g, x, y, mine.isEmpty() ? "Open" : mine + " free", FREE);
        }
        if (others || !mine.isEmpty()) x = key(g, x, y, "Taken", TAKEN);
        key(g, x, y, "Can't join", LOCKED);

        int w = cardWidth(screen);
        if (w < MIN_CARD) return;
        Group group = hovered == null ? null : PartyFinderClient.group(hovered.getItem());
        if (group != null) card(g, screen, hovered.getItem(), group, px + pw + GAP, w);
    }

    private int key(GuiGraphicsExtractor g, int x, int y, String label, int color) {
        Rounded.fill(g, x, y + 1, 5, 5, 2, color);
        ui.text(g, label, x + 8, y, Ui.GRAY);
        return x + 16 + ui.width(label);
    }

    private record Row(Object text, int color, String right, int rightColor) {}

    private void card(GuiGraphicsExtractor g, Screen screen, ItemStack stack, Group group, int x, int w) {
        int inner = w - 16, color = color(group);
        List<Row> rows = new ArrayList<>();
        for (Member m : group.members()) {
            String note = feature.avoidNote(m.name());
            rows.add(new Row(m.name(), note == null ? Ui.WHITE : AVOID, m.cls() + " " + m.level(), DungeonInfoClient.classColor(m.cls())));
            if (note != null) wrap(rows, "On your avoid list" + (note.isEmpty() ? "" : ": " + note), AVOID, inner);
        }
        rows.add(null);
        List<String> missing = group.missing();
        wrap(rows, missing.isEmpty() ? "All classes taken" : "Missing: " + String.join(", ", missing), missing.isEmpty() ? Ui.GRAY : Ui.LIGHT, inner);
        String fits = feature.fitText(group.classes());
        if (!fits.isEmpty()) wrap(rows, fits, fitColor(group), inner);
        rows.add(null);
        // every other line of Hypixel's own text, so nothing is lost
        for (String l : group.info()) {
            boolean bad = l.startsWith("Requires"), go = l.startsWith("Click");
            wrap(rows, l, bad ? Ui.RED : go ? accent() : Ui.LIGHT, inner);
        }

        int lineH = ui.lineH(), h = 36;
        for (Row r : rows) h += r == null ? 5 : lineH;
        // a card too tall for the screen is drawn smaller
        float top = (4 - shiftY) / scale, bottom = (screen.height - 4 - shiftY) / scale, fit = Math.min(1, (bottom - top) / h);
        g.pose().pushMatrix();
        g.pose().translate(x, Math.max(top, Math.min(py, bottom - h * fit)));
        g.pose().scale(fit, fit);
        x = 0;
        int y = 0;
        Rounded.fill(g, x - 1, y - 1, w + 2, h + 2, 9, color);
        Rounded.fill(g, x, y, w, h, 8, Ui.BG);
        g.pose().pushMatrix();
        g.pose().translate(x + 7, y + 5);
        g.pose().scale(1.25f, 1.25f);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
        ui.whole(g, Text.name(stack), x + 31, y + 6, w - 38, Ui.WHITE);
        String floor = floor(group);
        ui.text(g, (floor.isEmpty() ? "" : floor + "  ") + group.members().size() + "/5", x + 31, y + 17, color);
        int ry = y + 31;
        for (Row r : rows) {
            if (r == null) {
                g.fill(x + 8, ry + 1, x + w - 8, ry + 2, Ui.DIVIDER);
                ry += 5;
                continue;
            }
            if (r.text() instanceof net.minecraft.util.FormattedCharSequence s) ui.text(g, s, x + 8, ry, r.color());
            else ui.whole(g, (String) r.text(), x + 8, ry, inner - ui.width(r.right()) - 6, r.color());
            if (r.right() != null) ui.textRight(g, r.right(), x + w - 8, ry, r.rightColor());
            ry += lineH;
        }
        g.pose().popMatrix();
    }

    private void wrap(List<Row> rows, String s, int color, int w) {
        for (var line : ui.wrap(s, w)) rows.add(new Row(line, color, null, 0));
    }
}

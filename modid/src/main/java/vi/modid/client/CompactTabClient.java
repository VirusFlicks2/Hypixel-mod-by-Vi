package vi.modid.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;
import vi.modid.core.Features;
import vi.modid.misc.CompactTabFeature;
import vi.modid.misc.TabSections;
import vi.modid.misc.TabSections.Piece;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Draws SkyBlock's tab list in short, packed columns instead of Hypixel's four wide ones. Only the drawing is ours: the
 * entries themselves are not touched, so everything that reads the tab list still finds the same lines.
 */
public final class CompactTabClient {
    private static final int LINE_H = 9, GAP = 5, COLUMN_GAP = 12, PAD = 5, TOP = 20, INDENT = 4, HEAD = 10, WIDEST = 190;
    private static final int BACK = 0xC0101014, DIVIDER = 0x30FFFFFF;
    private static long lastDrawn;

    private CompactTabClient() {}

    private record Row(FormattedCharSequence text, int x, int width, PlayerInfo head) {}
    private record Section(List<Row> rows, boolean people) {}
    private record Layout(List<List<Piece>> columns, int[] widths, int width, int height, float scale) {}

    /** Draws it and returns true, or returns false to leave the game's own tab list. */
    public static boolean draw(GuiGraphicsExtractor g, List<PlayerInfo> infos, Function<PlayerInfo, Component> name, Component footer) {
        CompactTabFeature feature = Features.COMPACT_TAB;
        if (feature == null || !feature.isEnabled()) return false;
        Font font = Minecraft.getInstance().font;

        List<List<Styled>> shown = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        for (PlayerInfo info : infos) {
            List<Styled> line = split(name.apply(info)).get(0);
            shown.add(line);
            lines.add(text(line));
        }
        if (!TabSections.isSkyBlock(lines)) return false;
        log(feature, lines, footer);

        List<Section> sections = new ArrayList<>();
        for (TabSections.Block b : TabSections.blocks(lines)) {
            if (!feature.players.get() && TabSections.isPlayerList(lines, b)) continue;
            List<Row> rows = new ArrayList<>();
            for (int i : b.lines) {
                PlayerInfo head = b.people && TabSections.isPlayer(lines.get(i)) ? infos.get(i) : null;
                boolean title = i % TabSections.ROWS == 0;
                add(font, rows, component(shown.get(i)), head != null ? HEAD : !title && lines.get(i).startsWith(" ") ? INDENT : 0, head);
            }
            if (b.cutOff) add(font, rows, Component.literal("No room left, see /widget").withStyle(ChatFormatting.GRAY), INDENT, null);
            sections.add(new Section(rows, b.people));
        }
        if (feature.buffs.get() && footer != null) footer(font, sections, footer);
        if (sections.isEmpty()) return false;

        render(g, font, sections, layout(g, sections, feature.size.get().floatValue()));
        return true;
    }

    /** The text under the tab list: blocks with a blank line between them, the first line of each being its title. */
    private static void footer(Font font, List<Section> sections, Component footer) {
        List<Row> rows = new ArrayList<>();
        for (List<Styled> line : split(footer)) {
            String text = text(line).trim();
            if (text.isEmpty()) {
                if (!rows.isEmpty()) sections.add(new Section(rows, false));
                rows = new ArrayList<>();
                continue;
            }
            String shorter = TabSections.shorten(text);
            if (shorter != null && shorter.isEmpty()) continue;
            add(font, rows, shorter == null ? component(line) : labelled(shorter), rows.isEmpty() ? 0 : INDENT, null);
        }
        if (!rows.isEmpty()) sections.add(new Section(rows, false));
    }

    private static Component labelled(String s) {
        int colon = s.indexOf(": ");
        if (colon < 0) return Component.literal(s).withStyle(ChatFormatting.GRAY);
        boolean god = s.startsWith("God Potion");
        return Component.literal(s.substring(0, colon + 2)).withStyle(god ? ChatFormatting.RED : ChatFormatting.WHITE)
                .append(Component.literal(s.substring(colon + 2)).withStyle(god ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.YELLOW));
    }

    private static void add(Font font, List<Row> rows, Component text, int x, PlayerInfo head) {
        for (FormattedCharSequence part : font.split(text, WIDEST)) {
            rows.add(new Row(part, x, x + font.width(part), head));
            head = null;
        }
    }

    /** Half the screen high if that fits beside each other, then taller, and only then smaller. */
    private static Layout layout(GuiGraphicsExtractor g, List<Section> sections, float size) {
        int[] rows = new int[sections.size()];
        boolean[] people = new boolean[rows.length];
        for (int i = 0; i < rows.length; i++) { rows[i] = sections.get(i).rows().size(); people[i] = sections.get(i).people(); }
        Layout last = null;
        for (float scale = size; scale > 0.3f; scale -= 0.05f) {
            float roomW = (g.guiWidth() - 10) / scale, roomH = (g.guiHeight() - TOP - 5) / scale - PAD * 2;
            for (float part : new float[]{0.55f, 0.75f, 1f}) {
                List<List<Piece>> columns = TabSections.packEven(rows, people, LINE_H, GAP, (int) (roomH * part));
                int[] widths = new int[columns.size()];
                int w = PAD * 2 + COLUMN_GAP * (columns.size() - 1), h = 0;
                for (int c = 0; c < widths.length; c++) {
                    for (Piece p : columns.get(c)) {
                        for (Row r : sections.get(p.block()).rows().subList(p.from(), p.to())) widths[c] = Math.max(widths[c], r.width());
                        h = Math.max(h, p.y() + (p.to() - p.from()) * LINE_H);
                    }
                    w += widths[c];
                }
                last = new Layout(columns, widths, w, h + PAD * 2 - 1, scale);
                if (w <= roomW) return last;
            }
        }
        return last;
    }

    private static void render(GuiGraphicsExtractor g, Font font, List<Section> sections, Layout l) {
        g.pose().pushMatrix();
        g.pose().translate(Math.round((g.guiWidth() - l.width() * l.scale()) / 2), TOP);
        g.pose().scale(l.scale(), l.scale());
        g.fill(0, 0, l.width(), l.height(), BACK);
        int x = PAD;
        for (int c = 0; c < l.columns().size(); c++) {
            if (c > 0) g.fill(x - COLUMN_GAP / 2, PAD, x - COLUMN_GAP / 2 + 1, l.height() - PAD, DIVIDER);
            for (Piece p : l.columns().get(c)) {
                int y = PAD + p.y();
                for (Row r : sections.get(p.block()).rows().subList(p.from(), p.to())) {
                    if (r.head() != null) PlayerFaceExtractor.extractRenderState(g, r.head().getSkin(), x, y, 8);
                    g.text(font, r.text(), x + r.x(), y, -1);
                    y += LINE_H;
                }
            }
            x += l.widths()[c] + COLUMN_GAP;
        }
        g.pose().popMatrix();
    }

    private static void log(CompactTabFeature feature, List<String> lines, Component footer) {
        long now = System.currentTimeMillis();
        boolean opened = now - lastDrawn > 1000;
        lastDrawn = now;
        if (!opened || !feature.debug.get()) return;
        for (int i = 0; i < lines.size(); i++) SkyHubClient.LOGGER.info("[compact tab] {} \"{}\"", i, lines.get(i));
        if (footer != null) for (List<Styled> l : split(footer)) SkyHubClient.LOGGER.info("[compact tab] footer \"{}\"", text(l));
    }

    // ---- text with its colours, one character at a time, so colour codes inside the text work too ----

    private record Styled(int codePoint, Style style) {}

    private static List<List<Styled>> split(Component c) {
        List<List<Styled>> out = new ArrayList<>();
        out.add(new ArrayList<>());
        StringDecomposer.iterateFormatted(c, Style.EMPTY, (i, style, cp) -> {
            if (cp == '\n') out.add(new ArrayList<>());
            else out.get(out.size() - 1).add(new Styled(cp, style));
            return true;
        });
        return out;
    }

    private static String text(List<Styled> line) {
        StringBuilder b = new StringBuilder();
        for (Styled s : line) b.appendCodePoint(s.codePoint());
        return b.toString().stripTrailing();
    }

    /** The line without the spaces around it. */
    private static Component component(List<Styled> line) {
        int from = 0, to = line.size();
        while (from < to && Character.isWhitespace(line.get(from).codePoint())) from++;
        while (to > from && Character.isWhitespace(line.get(to - 1).codePoint())) to--;
        MutableComponent out = Component.empty();
        while (from < to) {
            Style style = line.get(from).style();
            StringBuilder run = new StringBuilder();
            while (from < to && line.get(from).style().equals(style)) run.appendCodePoint(line.get(from++).codePoint());
            out.append(Component.literal(run.toString()).setStyle(style));
        }
        return out;
    }
}

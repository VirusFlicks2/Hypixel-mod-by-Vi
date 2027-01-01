package vi.modid.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import vi.modid.client.gui.Rounded;
import vi.modid.client.gui.Ui;
import vi.modid.dungeons.DungeonRun;
import vi.modid.dungeons.LeapHelperFeature;
import vi.modid.skyblock.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * The fancy Spirit Leap menu: a big card per teammate. With Click The Big Cards on, the cards stand in for the real
 * heads; with it off the real heads are drawn above them and only those can be clicked.
 */
final class LeapMenu extends FancyMenu {
    private static final int GAP = 6, FOOT = 14;
    private static final long CLICK_WAIT_MS = 500;

    private record Card(Slot slot, int x, int y, int w, int h) {
        boolean has(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private final LeapHelperFeature feature;
    private List<Card> cards = new ArrayList<>();
    private int cardsTop;
    private long lastClick;

    LeapMenu(LeapHelperFeature feature) { this.feature = feature; }

    @Override
    protected boolean handles(AbstractContainerScreen<?> menu) {
        return feature.isEnabled() && feature.fancy.get() && LeapHelperClient.isLeapMenu(menu);
    }

    @Override
    protected int accent() { return 0xFFC77DFF; }

    @Override
    protected void layout(Screen screen, int bottom) {
        List<Slot> heads = new ArrayList<>();
        for (Slot s : ((AbstractContainerScreen<?>) screen).getMenu().slots) if (LeapHelperClient.isHead(s)) heads.add(s);
        pw = Math.min(screen.width - 12, Math.max(menuW + 12, 290));
        px = (screen.width - pw) / 2;
        py = top - 4;
        cardsTop = bottom + 6;
        int rows = (heads.size() + 1) / 2;
        int room = screen.height - 6 - FOOT - cardsTop;
        int h = rows == 0 ? 0 : Math.max(22, Math.min(46, room / rows - GAP));
        ph = cardsTop + rows * (h + GAP) + FOOT - py;
        int w = (pw - GAP * 3) / 2;
        cards = new ArrayList<>();
        for (int i = 0; i < heads.size(); i++) {
            boolean alone = i == heads.size() - 1 && i % 2 == 0;
            int x = alone ? px + (pw - w) / 2 : px + GAP + i % 2 * (w + GAP);
            cards.add(new Card(heads.get(i), x, cardsTop + i / 2 * (h + GAP), w, h));
        }
    }

    @Override
    protected int edge(ItemStack stack) {
        if (!stack.is(Items.PLAYER_HEAD)) return 0;
        DungeonRun.Member m = LeapHelperClient.member(Text.name(stack));
        return LeapHelperClient.dead(stack, m) ? 0xFF803030 : color(m);
    }

    @Override
    protected boolean replaced(ItemStack stack) { return feature.clickCards.get() && stack.is(Items.PLAYER_HEAD); }

    private int color(DungeonRun.Member m) {
        return m == null || m.cls.isEmpty() ? accent() : DungeonInfoClient.classColor(m.cls);
    }

    @Override
    protected void extras(GuiGraphicsExtractor g, Screen screen, List<Slot> shown, Slot hovered, int mx, int my) {
        boolean clickable = feature.clickCards.get();
        for (Card c : cards) {
            ItemStack head = c.slot.getItem();
            String raw = Text.name(head);
            DungeonRun.Member m = LeapHelperClient.member(raw);
            LeapHelperClient.log(raw, m);
            boolean offline = LeapHelperClient.offline(head), dead = offline || LeapHelperClient.dead(head, m);
            int color = dead ? 0xFF803030 : color(m);
            boolean on = c.slot == hovered || clickable && !dead && c.has(mx, my);
            float lit = glow(100 + cards.indexOf(c), on);

            if (lit > 0) Rounded.fill(g, c.x - 2, c.y - 2, c.w + 4, c.h + 4, 8, color & 0xFFFFFF | (int) (lit * 90) << 24);
            Rounded.fill(g, c.x, c.y, c.w, c.h, 6, mix(mix(Ui.BG, color, 0.55f), color, lit));
            Rounded.fill(g, c.x + 1, c.y + 1, c.w - 2, c.h - 2, 5, mix(Ui.CARD, color, 0.07f + lit * 0.16f));
            Rounded.fill(g, c.x + 3, c.y + 5, 2, c.h - 10, 1, color);

            float size = Math.min(2f, (c.h - 6) / 16f);
            int side = Math.round(size * 16);
            big(g, head, c.x + 8, c.y + (c.h - side) / 2, size);
            int tx = c.x + 14 + side, icon = c.h >= 30 ? 20 : 0, room = c.x + c.w - 6 - icon - tx;
            int ty = c.y + (c.h - 20) / 2;
            ui.whole(g, m == null ? raw : m.name, tx, ty, room, dead ? Ui.GRAY : Ui.WHITE);
            String cls = offline ? "OFFLINE" : dead ? "DEAD" : m == null || m.cls.isEmpty() ? "Class unknown" : m.level.isEmpty() ? m.cls : m.cls + " " + m.level;
            ui.whole(g, cls, tx, ty + 12, room, dead ? Ui.RED : m == null || m.cls.isEmpty() ? Ui.GRAY : color);
            if (icon > 0 && m != null && !m.cls.isEmpty()) g.item(classIcon(m.cls), c.x + c.w - 22, c.y + (c.h - 16) / 2);
            if (dead) {
                g.nextStratum();
                Rounded.fill(g, c.x + 1, c.y + 1, c.w - 2, c.h - 2, 5, 0x66101018);
            }
        }
        String foot = cards.isEmpty() ? "No teammates here yet"
                : clickable ? "Click a card to leap" : "Click a head at the top to leap";
        ui.text(g, foot, px + (pw - ui.width(foot)) / 2, py + ph - FOOT + 2, Ui.GRAY);
    }

    private static void big(GuiGraphicsExtractor g, ItemStack stack, int x, int y, float size) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size, size);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
    }

    private static ItemStack classIcon(String cls) {
        return new ItemStack(switch (cls) {
            case "Archer" -> Items.BOW;
            case "Berserk" -> Items.IRON_SWORD;
            case "Healer" -> Items.GOLDEN_APPLE;
            case "Mage" -> Items.BLAZE_ROD;
            case "Tank" -> Items.IRON_CHESTPLATE;
            default -> Items.ENDER_PEARL;
        });
    }

    @Override
    protected boolean explained(Screen screen, ItemStack stack) { return stack.is(Items.PLAYER_HEAD); }

    /** One click of yours on a card is one left click on that teammate's head, sent the way Odin and Skyblocker do. */
    @Override
    protected void clicked(AbstractContainerScreen<?> menu, MouseButtonEvent event) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (!feature.clickCards.get() || event.button() != InputConstants.MOUSE_BUTTON_LEFT || mc.player == null
                || mc.gameMode == null || now - lastClick < CLICK_WAIT_MS || !menu.getMenu().getCarried().isEmpty()) return;
        for (Card c : cards) {
            ItemStack head = c.slot.getItem();
            if (!c.has(event.x(), event.y()) || LeapHelperClient.offline(head)
                    || LeapHelperClient.dead(head, LeapHelperClient.member(Text.name(head)))) continue;
            lastClick = now;
            // 0 is the server's number for a left click, whatever the mouse's own number is
            mc.gameMode.handleContainerInput(menu.getMenu().containerId, c.slot.index, 0, ContainerInput.PICKUP, mc.player);
            return;
        }
    }
}

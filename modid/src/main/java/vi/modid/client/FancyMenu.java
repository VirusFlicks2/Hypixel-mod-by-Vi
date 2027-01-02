package vi.modid.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import vi.modid.client.gui.Rounded;
import vi.modid.client.gui.Ui;
import vi.modid.mixin.AbstractContainerScreenAccessor;
import vi.modid.skyblock.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * A new look for one of Hypixel's chest menus. The chest picture, the blank glass and your own inventory are not
 * drawn; every other item keeps its place, so clicking one is the game's own click. A skin can be drawn larger than
 * the real menu; the mouse is then moved back to the real spot before the game looks at it.
 * Clicks that would land on something hidden are dropped.
 */
public abstract class FancyMenu {
    private static final List<FancyMenu> ALL = new ArrayList<>();
    private static FancyMenu open;
    private static Screen openScreen;
    /** Whether the last press landed on an item, so it, its drag and its release are for the real menu. */
    private static boolean onItem;

    protected final Ui ui = new Ui();
    /** The menu's own corner and size, and the panel drawn round it. */
    protected int left, top, menuW, px, py, pw, ph;
    /** How many times larger than the real menu we draw, and where the real menu's 0, 0 then lands on the screen. */
    protected float scale = 1, shiftX, shiftY;
    private final float[] glow = new float[128];
    private long lastFrame;
    private float step;

    protected abstract boolean handles(AbstractContainerScreen<?> menu);
    protected abstract int accent();
    /** Sets px, py, pw and ph. bottom is where the lowest row with an item in it ends. */
    protected abstract void layout(Screen screen, int bottom);
    /** How many times larger than the real menu to draw, if the screen has room for it. */
    protected float size() { return 1; }
    /** Room to keep free at the right of the panel when drawn larger. */
    protected int beside() { return 0; }
    /** Edge colour for an item's box, or 0 for a plain one. */
    protected abstract int edge(ItemStack stack);
    /** Everything besides the panel, title and items. hovered may be null. */
    protected abstract void extras(GuiGraphicsExtractor g, Screen screen, List<Slot> shown, Slot hovered, int mx, int my);
    /** True for an item we draw in another way, so it is left out of its usual place. */
    protected boolean replaced(ItemStack stack) { return false; }
    /** Drawn over one item. */
    protected void badge(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {}
    /** True if this item's details are already on screen, so it needs no tooltip. */
    protected abstract boolean explained(Screen screen, ItemStack stack);
    /** A click on the panel that is not on an item. */
    protected void clicked(AbstractContainerScreen<?> menu, MouseButtonEvent event) {}

    static void register(FancyMenu skin) {
        if (ALL.isEmpty()) ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> attach(screen));
        ALL.add(skin);
    }

    /** True while this screen is drawn by us, so the normal menu is not. */
    public static boolean hides(Object screen) { return open != null && screen == openScreen; }

    /** Draws our version of this menu. False if it is not one of ours, so the normal one should be drawn. */
    public static boolean drawInstead(Object screen, GuiGraphicsExtractor g, int mx, int my) {
        if (!hides(screen)) return false;
        open.draw(g, (AbstractContainerScreen<?>) screen, mx, my);
        return true;
    }

    private static void attach(Screen screen) {
        open = null;
        openScreen = null;
        onItem = false;
        if (!(screen instanceof ContainerScreen menu)) return;
        for (FancyMenu f : ALL) {
            if (!f.handles(menu)) continue;
            open = f;
            openScreen = screen;
            boolean[] passed = {true}; // whether the last press reached the menu; its release has to go the same way
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> passed[0] = !hides(s) || f.click(menu, event));
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> passed[0]);
            ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dx, dy) -> passed[0]);
            return;
        }
    }

    private boolean shown(Slot s) {
        // the blank glass has no name
        return !(s.container instanceof Inventory) && !s.getItem().isEmpty() && !Text.name(s.getItem()).isBlank()
                && !replaced(s.getItem());
    }

    /** The same area the game itself counts as being on a slot. */
    private boolean over(Slot s, double mx, double my) {
        double x = mx - left - s.x, y = my - top - s.y;
        return x >= -1 && x < 17 && y >= -1 && y < 17;
    }

    private void measure(AbstractContainerScreen<?> menu) {
        var box = (AbstractContainerScreenAccessor) menu;
        left = box.modbyvi$getLeftPos();
        top = box.modbyvi$getTopPos();
        menuW = box.modbyvi$getImageWidth();
        int bottom = top + 18;
        for (Slot s : menu.getMenu().slots) if (shown(s)) bottom = Math.max(bottom, top + s.y + 18);
        layout(menu, bottom);

        // whole screen pixels per font pixel, so the letters stay sharp
        float gui = (float) Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
        float most = Math.min((menu.width - 8f) / (pw + beside()), (menu.height - 12f) / ph);
        scale = Math.max(1, (float) Math.floor(Math.min(size(), most) * gui + 0.001f) / gui);
        shiftX = shiftY = 0;
        if (scale == 1) return;
        float x = Math.min((menu.width - pw * scale) / 2, menu.width - 4 - (pw + beside()) * scale);
        shiftX = Math.round(x - px * scale);
        shiftY = Math.round((menu.height - ph * scale) / 2 - py * scale);
    }

    private double menuX(double x) { return (x - shiftX) / scale; }
    private double menuY(double y) { return (y - shiftY) / scale; }

    /** Called before the real menu looks at a mouse event: moves it from our larger item to the real one. */
    public static MouseButtonEvent toMenu(Object screen, MouseButtonEvent event) {
        if (!hides(screen) || !onItem || open.scale == 1) return event;
        return new MouseButtonEvent(open.menuX(event.x()), open.menuY(event.y()), event.buttonInfo());
    }

    private void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, int mouseX, int mouseY) {
        long now = System.currentTimeMillis();
        step = Math.min(1f, (now - lastFrame) / 120f);
        lastFrame = now;
        measure(menu);
        ui.begin(scale);
        g.nextStratum();
        g.fill(0, 0, menu.width, menu.height, 0x70000008);
        int mx = Mth.floor(menuX(mouseX)), my = Mth.floor(menuY(mouseY));
        g.pose().pushMatrix();
        g.pose().translate(shiftX, shiftY);
        g.pose().scale(scale, scale);

        // the edge breathes slowly between the accent colour and a darker one
        float pulse = 0.5f + 0.5f * Mth.sin((now % 4000) / 4000f * Mth.TWO_PI);
        int rim = mix(mix(Ui.BG, accent(), 0.45f), accent(), pulse * 0.6f);
        Rounded.fill(g, px - 3, py - 3, pw + 6, ph + 6, 11, rim & 0xFFFFFF | 0x38000000);
        Rounded.fill(g, px - 1, py - 1, pw + 2, ph + 2, 9, rim);
        Rounded.fill(g, px, py, pw, ph, 8, Ui.BG);
        Font font = Minecraft.getInstance().font;
        String title = Text.strip(menu.getTitle().getString());
        int titleY = top + 4;
        g.text(font, title, px + (pw - font.width(title)) / 2, titleY, accent());
        int line = Math.min(pw - 24, font.width(title) + 50);
        g.fillGradient(px + (pw - line) / 2, titleY + 10, px + (pw + line) / 2, titleY + 11, accent(), mix(Ui.BG, accent(), 0.4f));

        List<Slot> shown = new ArrayList<>();
        Slot hovered = null;
        for (Slot s : menu.getMenu().slots) {
            if (!shown(s)) continue;
            shown.add(s);
            if (over(s, mx, my)) hovered = s;
        }
        for (Slot s : shown) {
            int x = left + s.x, y = top + s.y, edge = edge(s.getItem());
            float lit = glow(s.index, s == hovered);
            int c = edge == 0 ? Ui.DIVIDER : edge;
            Rounded.fill(g, x - 1, y - 1, 18, 18, 4, mix(mix(Ui.BG, c, edge == 0 ? 1f : 0.65f), Ui.WHITE, lit * 0.6f));
            Rounded.fill(g, x, y, 16, 16, 3, mix(Ui.CARD, c, 0.12f + lit * 0.25f));
            g.item(s.getItem(), x, y);
            g.itemDecorations(font, s.getItem(), x, y);
            badge(g, s.getItem(), x, y);
        }
        extras(g, menu, shown, hovered, mx, my);
        g.pose().popMatrix();
        if (hovered != null && !explained(menu, hovered.getItem())) g.setTooltipForNextFrame(font, hovered.getItem(), mouseX, mouseY);
    }

    /** How lit something is, from 0 to 1, easing in and out as the mouse comes and goes. */
    protected float glow(int i, boolean on) {
        if (i < 0 || i >= glow.length) return on ? 1 : 0;
        return glow[i] = Mth.clamp(glow[i] + (on ? step : -step), 0, 1);
    }

    /** False stops the click from reaching the menu. */
    private boolean click(AbstractContainerScreen<?> menu, MouseButtonEvent event) {
        measure(menu);
        onItem = false;
        double mx = menuX(event.x()), my = menuY(event.y());
        boolean hidden = mx >= px && mx < px + pw && my >= py && my < py + ph;
        for (Slot s : menu.getMenu().slots) {
            if (shown(s) && over(s, mx, my)) return onItem = true;
            // where the game would find this slot if the click went through as it is
            if (over(s, event.x(), event.y())) hidden = true;
        }
        if (!hidden) return true;
        clicked(menu, event);
        return false;
    }

    protected static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int x = a >>> shift & 255, y = b >>> shift & 255;
            out |= Math.round(x + (y - x) * t) << shift;
        }
        return out;
    }
}

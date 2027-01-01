package vi.modid.combat;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vi.modid.alerts.Alerts;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.Text;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Quiver Warning: a big alert when Hypixel says your quiver is running low or empty
 * ("You only have 50 Arrows left in your Quiver!", wording from memory, logged by the debug toggle). Display only.
 */
public class QuiverWarningFeature extends Feature {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    private static final Pattern REMAINING = Pattern.compile("Arrows Remaining: ?([\\d,]+)");
    private static final Pattern LEFT = Pattern.compile("(?i)only have ([\\d,]+) .*?arrows? left");

    public final Setting.Bool sound = add(new Setting.Bool("sound", "Sound", true));
    public final Setting.Bool panel = add(new Setting.Bool("panel", "Show How Many Arrows You Have", true));
    private final Setting.Group layout = add(new Setting.Group("layout", "Arrow Count Position & Size"));
    public final Setting.Slider x = inLayout(new Setting.Slider("x", "Arrow Count X (%)", 62, 0, 100, 1));
    public final Setting.Slider y = inLayout(new Setting.Slider("y", "Arrow Count Y (%)", 92, 0, 100, 1));
    public final Setting.Slider scale = inLayout(new Setting.Slider("scale", "Arrow Count Size", 1.0, 0.5, 3.0, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Quiver Lines (debug)", false));

    public QuiverWarningFeature() {
        super("quiver_warning", "Quiver Warning",
                "Arrow count on screen, and a big alert when your quiver is low or empty.", Category.COMBAT);
    }

    private <S extends Setting<?>> S inLayout(S s) { s.setGroup(layout); return add(s); }

    private String arrows = "";
    private int left;
    private long seenAt;

    /** With a bow in hand Hypixel shows the quiver in your last hotbar slot, with "Arrows Remaining: N" in its text. */
    private void read(Minecraft mc) {
        if (mc.player == null || !isEnabled() || !panel.get()) return;
        ItemStack stack = mc.player.getInventory().getItem(8);
        if (stack.isEmpty()) return;
        for (String line : Text.lore(stack)) {
            Matcher m = REMAINING.matcher(line);
            if (!m.find()) continue;
            int n = (int) Math.min(1_000_000, Text.amount(m.group(1)));
            if (debug.get() && !Text.name(stack).equals(arrows)) LOGGER.info("[quiver] slot 9 '{}', '{}'", Text.name(stack), line);
            arrows = Text.name(stack);
            left = n;
            seenAt = System.currentTimeMillis();
            return;
        }
    }

    private HudWidget.Content count(boolean preview) {
        Font font = Minecraft.getInstance().font;
        String text = preview ? "Flint Arrow: 1,284" : arrows + ": " + Text.count(left);
        int w = font.width(text) + 4, color = preview || left > 200 ? 0xFFFFFFFF : left > 50 ? 0xFFFFAA00 : 0xFFFF5555;
        return new HudWidget.Content() {
            public int width() { return w; }
            public int height() { return 12; }
            public void draw(GuiGraphicsExtractor g) { g.text(font, text, 2, 2, color); }
        };
    }

    public void install() {
        int[] ticks = {0};
        ClientTickEvents.END_CLIENT_TICK.register(mc -> { if (++ticks[0] % 4 == 0) read(mc); });
        HudManager.register(new HudWidget("Arrow Count", x, y, scale,
                () -> isEnabled() && panel.get() && System.currentTimeMillis() - seenAt < 10_000, this::count));
        ChatFeed.register((message, overlay) -> {
            if (overlay || !isEnabled()) return;
            String s = Text.strip(message.getString());
            String l = s.toLowerCase(Locale.ROOT);
            if (!l.contains("quiver") || s.contains(":")) return;
            if (debug.get()) LOGGER.info("[quiver] '{}'", s);
            Matcher m = LEFT.matcher(s);
            if (m.find()) Alerts.show(m.group(1) + " arrows left!", 0xFFFFAA00, sound.get());
            else if (l.contains("empty") || l.contains("run out of") || l.contains("out of arrows") || l.contains("no arrows") || l.contains("any more arrows")) Alerts.show("Quiver empty!", 0xFFFF5555, sound.get());
        });
    }
}

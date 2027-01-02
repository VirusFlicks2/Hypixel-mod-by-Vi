package vi.modid.client;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringDecomposer;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vi.modid.items.EnchantColorsFeature;
import vi.modid.items.EnchantLevels;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recolours enchantments in item tooltips. The game asks for a tooltip's text again every frame, so giving each letter
 * a colour from the clock is enough to make the rainbow move.
 */
public final class EnchantColorsClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    /** One enchant: "Sharpness VII", or a stacking one with its counter, "Champion X 3,000,000". */
    private static final Pattern ENCHANT = Pattern.compile("([A-Z][A-Za-z' -]*?) ([IVX]+|\\d{1,2})(?: [\\d,.]+[kKmMbB]?)?");
    private static final int LINE_HEIGHT = 10;

    private static EnchantColorsFeature feature;
    private static final Set<String> logged = new HashSet<>();

    private EnchantColorsClient() {}

    private record Letter(int codePoint, Style style) {}

    private record Part(int from, int to, EnchantLevels.Tier tier) {}

    public static void register(EnchantColorsFeature f) {
        feature = f;
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> onTooltip(stack, lines));
    }

    private static void onTooltip(ItemStack stack, List<Component> lines) {
        if (!feature.isEnabled() || !hasEnchants(stack)) return;
        for (int i = 1; i < lines.size(); i++) { // line 0 is the item's name
            List<Part> parts = find(lines.get(i).getString().replaceAll("§.", ""));
            if (!parts.isEmpty()) lines.set(i, recolor(lines.get(i), parts, i));
        }
    }

    private static boolean hasEnchants(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.copyTag().getCompoundOrEmpty("enchantments").isEmpty();
    }

    /** The enchants in a line, or none when anything else is written on it (a description, a stat, an ability). */
    private static List<Part> find(String line) {
        List<Part> parts = new ArrayList<>();
        int from = 0;
        for (String piece : line.split(",(?= |$)", -1)) {
            String text = piece.strip();
            if (!text.isEmpty()) {
                Matcher m = ENCHANT.matcher(text);
                if (!m.matches()) return List.of();
                EnchantLevels.Tier tier = EnchantLevels.tier(m.group(1), EnchantLevels.level(m.group(2)));
                int start = from + piece.indexOf(text);
                if (tier != null) parts.add(new Part(start, start + m.end(2), tier));
                else if (feature.debug.get() && logged.add(text)) LOGGER.info("[enchant colors] not known: '{}' in '{}'", text, line);
            }
            from += piece.length() + 1;
        }
        return parts;
    }

    private static Component recolor(Component line, List<Part> parts, int row) {
        List<Letter> letters = new ArrayList<>();
        StringDecomposer.iterateFormatted(line, Style.EMPTY, (index, style, codePoint) -> letters.add(new Letter(codePoint, style)));

        Font font = Minecraft.getInstance().font;
        MutableComponent out = Component.empty();
        StringBuilder run = new StringBuilder();
        Style runStyle = Style.EMPTY;
        int x = 0;
        for (int i = 0; i < letters.size(); i++) {
            Letter l = letters.get(i);
            Style style = l.style;
            for (Part p : parts) if (i >= p.from && i < p.to) style = style.withColor(color(p.tier, x, row));
            if (!style.equals(runStyle)) {
                if (!run.isEmpty()) out.append(Component.literal(run.toString()).withStyle(runStyle));
                run.setLength(0);
                runStyle = style;
            }
            run.appendCodePoint(l.codePoint);
            x += font.width(Component.literal(Character.toString(l.codePoint)).withStyle(l.style));
        }
        if (!run.isEmpty()) out.append(Component.literal(run.toString()).withStyle(runStyle));
        return out;
    }

    private static int color(EnchantLevels.Tier tier, int x, int row) {
        String name = feature.color(tier).get();
        if (!name.equals(EnchantColorsFeature.CHROMA)) return EnchantColorsFeature.rgb(name);
        // one full rainbow is 6 x Chroma Width pixels wide, and moves to the right as time passes
        double place = (x + row * LINE_HEIGHT) / (feature.size.get() * 6);
        double time = Util.getMillis() / 1000.0 * feature.speed.get() / 20;
        double hue = place - time;
        return Color.HSBtoRGB((float) (hue - Math.floor(hue)), 0.75f, 1f) & 0xFFFFFF;
    }
}

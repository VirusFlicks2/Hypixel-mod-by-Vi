package vi.modid.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vi.modid.core.Features;
import vi.modid.items.ItemRarity;
import vi.modid.items.ItemRarityFeature;
import vi.modid.skyblock.Text;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** Draws {@link ItemRarityFeature}. The slot mixins call it just before the game draws the item, so it stays behind it. */
public final class ItemRarityClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");

    /** What a stack was read as, and the text it was read from, so it is only read again when that text changes. */
    private record Read(ItemLore lore, Component name, int color) {}

    /** Item stacks compare by identity, so this is one entry per stack object. Render thread only. */
    private static final Map<ItemStack, Read> SEEN = new WeakHashMap<>();

    private ItemRarityClient() {}

    public static void slot(GuiGraphicsExtractor g, ItemStack stack, int x, int y) { draw(g, stack, x, y, false); }

    public static void hotbar(GuiGraphicsExtractor g, ItemStack stack, int x, int y) { draw(g, stack, x, y, true); }

    private static void draw(GuiGraphicsExtractor g, ItemStack stack, int x, int y, boolean hotbar) {
        ItemRarityFeature f = Features.ITEM_RARITY;
        if (f == null || !f.isEnabled() || stack.isEmpty() || hotbar && !f.hotbar.get()) return;
        int rgb = color(stack, f.debug.get());
        if (rgb == 0) return;
        int c = (int) Math.round(f.opacity.get() * 255) << 24 | rgb & 0xFFFFFF;
        if (f.style.get().equals(ItemRarityFeature.OUTLINE)) {
            g.fill(x, y, x + 16, y + 1, c);
            g.fill(x, y + 15, x + 16, y + 16, c);
            g.fill(x, y + 1, x + 1, y + 15, c);
            g.fill(x + 15, y + 1, x + 16, y + 15, c);
        } else {
            g.fill(x, y, x + 16, y + 16, c);
        }
    }

    /** ARGB, or 0 when the item has no rarity (menu buttons, glass panes, vanilla items). */
    private static int color(ItemStack stack, boolean debug) {
        ItemLore lore = stack.get(DataComponents.LORE);
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        if (lore == null && name == null) return 0;
        Read r = SEEN.get(stack);
        if (r != null && r.lore() == lore && r.name() == name) return r.color();
        List<String> lines = Text.lore(stack);
        String tier = ItemRarity.fromLore(lines);
        if (tier == null && name != null) tier = ItemRarity.fromPetName(withCodes(name));
        if (tier == null && debug && !Text.skyblockId(stack).isEmpty())
            LOGGER.info("[item rarity] none found on '{}' ({}): {}", Text.name(stack), Text.skyblockId(stack), lines);
        int color = tier == null ? 0 : Text.rarityColor(tier);
        SEEN.put(stack, new Read(lore, name, color));
        return color;
    }

    /** The name with each part's colour written in front of it as a § code. */
    private static String withCodes(Component name) {
        StringBuilder out = new StringBuilder();
        name.visit((style, part) -> {
            TextColor c = style.getColor();
            if (c != null) out.append(code(c.getValue() & 0xFFFFFF));
            out.append(part);
            return Optional.empty();
        }, Style.EMPTY);
        return out.toString();
    }

    private static String code(int rgb) {
        return switch (rgb) {
            case 0xFFFFFF -> "§f";
            case 0x55FF55 -> "§a";
            case 0x5555FF -> "§9";
            case 0xAA00AA -> "§5";
            case 0xFFAA00 -> "§6";
            case 0xFF55FF -> "§d";
            case 0x55FFFF -> "§b";
            case 0xFF5555 -> "§c";
            default -> "§7";
        };
    }
}

package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import vi.modid.dungeons.ChestValueFeature;
import vi.modid.dungeons.CroesusLore;
import vi.modid.dungeons.DungeonProfitLogic;
import vi.modid.dungeons.DungeonRun;
import vi.modid.mixin.AbstractContainerScreenAccessor;
import vi.modid.skyblock.ItemPricer;
import vi.modid.skyblock.LowestBinPrices;
import vi.modid.skyblock.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Lights up the most profitable chest in a Croesus run menu ("Master Catacombs - Floor III"). Each chest there lists
 * its "Contents" and "Cost" in its lore, so no chest has to be opened first. Opened chests are skipped, and nothing is
 * lit while prices are loading or when every chest would lose coins.
 */
final class CroesusBestChest {
    private static final int GREEN = 0xFF55FF55, GREEN_TINT = 0x3355FF55;
    /** How long to wait for auction prices before judging without them (their site may be down). */
    private static final long BIN_WAIT_MS = 5_000;

    private record Chest(Slot slot, ItemStack stack, CroesusLore.Chest read, double profit, int unpriced) {}

    private static ChestValueFeature feature;
    private static Screen menu;
    private static long openedAt;
    private static int ticks;
    private static boolean ready;
    private static List<Chest> chests = List.of();
    private static Chest best;
    private static String lastLogged = "";

    private CroesusBestChest() {}

    static void register(ChestValueFeature f) {
        feature = f;
        ClientTickEvents.END_CLIENT_TICK.register(CroesusBestChest::tick);
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof AbstractContainerScreen<?> cs)
                // above the items, but below the tooltip of the chest you hover
                ScreenEvents.afterForeground(screen).register((s, g, mx, my, delta) -> draw(cs, g));
        });
    }

    private static void tick(Minecraft mc) {
        if (!feature.isEnabled() || !(mc.gui.screen() instanceof AbstractContainerScreen<?> cs)
                || DungeonProfitLogic.floorOfTitle(DungeonRun.clean(Text.strip(cs.getTitle().getString()))) == null) {
            menu = null;
            chests = List.of();
            best = null;
            return;
        }
        if (menu != cs) {
            menu = cs;
            openedAt = System.currentTimeMillis();
            ticks = 0;
        }
        ItemPricer.tickShared();
        if (feature.lowestBin.get()) LowestBinPrices.SHARED.tick();
        if (ticks++ % 5 == 0) read(cs);
    }

    private static void read(AbstractContainerScreen<?> cs) {
        ready = ItemPricer.pricesLoaded() && ItemPricer.items().loaded() && (!feature.lowestBin.get()
                || LowestBinPrices.SHARED.isLoaded() || System.currentTimeMillis() - openedAt > BIN_WAIT_MS);
        List<Chest> found = new ArrayList<>();
        StringBuilder log = feature.debug.get() ? new StringBuilder() : null;
        for (Slot slot : cs.getMenu().slots) {
            ItemStack stack = slot.getItem();
            if (slot.container instanceof Inventory || stack.isEmpty()
                    || !ChestValueClient.isChestTitle(DungeonRun.clean(Text.name(stack)))) continue;
            CroesusLore.Chest read = CroesusLore.read(lines(stack));
            if (read == null) continue;
            Chest chest = price(slot, stack, read, log);
            found.add(chest);
        }
        Chest top = null;
        if (ready) for (Chest c : found)
            if (!c.read.opened() && c.profit > 0 && (top == null || c.profit > top.profit)) top = c;
        chests = found;
        best = top;
        if (log != null && ready) {
            String l = log + "\n  best: " + (top == null ? "none" : Text.name(top.stack));
            if (!l.equals(lastLogged)) { lastLogged = l; SkyHubClient.LOGGER.info("[dungeon] croesus chests:{}", l); }
        }
    }

    private static Chest price(Slot slot, ItemStack stack, CroesusLore.Chest read, StringBuilder log) {
        double total = 0, cost = read.coins();
        int unpriced = 0;
        if (log != null) log.append("\n  ").append(Text.name(stack)).append(read.opened() ? " (opened)" : "")
                .append(" coins=").append(read.coins()).append(" key=").append(read.needsKey());
        for (CroesusLore.Item item : read.items()) {
            double v = ChestValueClient.value(item);
            total += v;
            if (v <= 0) unpriced++;
            if (log != null) log.append("\n    '").append(item.name()).append("' = ").append(Math.round(v));
        }
        if (read.needsKey()) {
            double key = ChestValueClient.keyPrice();
            if (key > 0) cost += key; else unpriced++;
        }
        return new Chest(slot, stack, read, total - cost, unpriced);
    }

    /** The lore as plain lines, each with the colour of its last coloured part: a pet's rarity only shows as a colour. */
    private static List<CroesusLore.Line> lines(ItemStack stack) {
        List<CroesusLore.Line> out = new ArrayList<>();
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return out;
        for (Component c : lore.lines()) {
            int[] color = {-1};
            c.visit((style, text) -> {
                if (style.getColor() != null && !text.isBlank()) color[0] = style.getColor().getValue();
                return Optional.empty();
            }, net.minecraft.network.chat.Style.EMPTY);
            String raw = c.getString();
            for (int i = 0; i + 1 < raw.length(); i++) {
                if (raw.charAt(i) != '§') continue;
                int code = CroesusLore.colorOfCode(raw.charAt(i + 1));
                if (code >= 0) color[0] = code;
            }
            out.add(new CroesusLore.Line(DungeonRun.clean(Text.strip(raw)), color[0]));
        }
        return out;
    }

    /** Adds the profit to a chest's tooltip. */
    static void onTooltip(ItemStack stack, List<Component> lines) {
        for (Chest c : chests) {
            if (c.stack != stack || c.read.opened()) continue;
            lines.add(Component.literal("Profit: ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(ready ? Text.coins(c.profit) : "loading prices...")
                            .withStyle(!ready ? ChatFormatting.DARK_GRAY : c.profit > 0 ? ChatFormatting.GREEN : ChatFormatting.RED)));
            if (ready && c.unpriced > 0)
                lines.add(Component.literal(c.unpriced + " not priced").withStyle(ChatFormatting.DARK_GRAY));
            if (c == best) lines.add(Component.literal("Most profitable chest").withStyle(ChatFormatting.GREEN));
            return;
        }
    }

    private static void draw(AbstractContainerScreen<?> cs, GuiGraphicsExtractor g) {
        if (best == null || cs != menu || !feature.bestChest.get() || !(cs instanceof AbstractContainerScreenAccessor box)) return;
        int x = box.modbyvi$getLeftPos() + best.slot.x, y = box.modbyvi$getTopPos() + best.slot.y;
        g.nextStratum();
        g.fill(x, y, x + 16, y + 16, GREEN_TINT);
        g.fill(x - 2, y - 2, x + 18, y, GREEN);
        g.fill(x - 2, y + 16, x + 18, y + 18, GREEN);
        g.fill(x - 2, y, x, y + 16, GREEN);
        g.fill(x + 16, y, x + 18, y + 16, GREEN);
    }
}

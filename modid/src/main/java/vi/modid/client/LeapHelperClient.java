package vi.modid.client;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import vi.modid.core.Features;
import vi.modid.dungeons.DungeonRun;
import vi.modid.dungeons.LeapHelperFeature;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.hud.Panel;
import vi.modid.skyblock.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static vi.modid.hud.Panel.*;

/**
 * Spirit Leap / Infinileap menu helper. The menu shows one player head per teammate, named after the player.
 * Classes come from the dungeon tab list (DungeonRun.party). Display only: it never clicks for you.
 */
public final class LeapHelperClient {
    private static LeapHelperFeature feature;
    private static ItemStack icon;
    private static final Set<String> logged = new HashSet<>();

    private LeapHelperClient() {}

    public static void register(LeapHelperFeature f) {
        feature = f;
        FancyMenu.register(new LeapMenu(f));
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> onTooltip(stack, lines));
        HudManager.register(new HudWidget("Spirit Leap Party List", f.x, f.y, f.scale,
                () -> f.isEnabled() && f.panel.get() && !f.fancy.get() && leapMenu() != null, LeapHelperClient::panel)
                .interactive().where(HudWidget.Where.DUNGEONS).when(HudWidget.When.DUNGEON));
    }

    /** The open leap menu, or null. */
    private static AbstractContainerScreen<?> leapMenu() {
        Screen s = Minecraft.getInstance().gui.screen();
        return s instanceof AbstractContainerScreen<?> cs && isLeapMenu(cs) ? cs : null;
    }

    static boolean isLeapMenu(AbstractContainerScreen<?> cs) {
        String t = Text.strip(cs.getTitle().getString()).toLowerCase(Locale.ROOT);
        return t.contains("spirit leap") || t.contains("infinileap") || t.contains("teleport to player");
    }

    /** A teammate's head in the menu, not one in your own inventory. */
    static boolean isHead(Slot s) { return !(s.container instanceof Inventory) && s.getItem().is(Items.PLAYER_HEAD); }

    /** Dead if the tab list says so or the head's own lore does. */
    static boolean dead(ItemStack head, DungeonRun.Member m) {
        if (m != null && m.dead) return true;
        for (String l : Text.lore(head)) if (l.toLowerCase(Locale.ROOT).matches(".*\\bdead\\b.*")) return true;
        return false;
    }

    static boolean offline(ItemStack head) {
        for (String l : Text.lore(head)) if (l.toLowerCase(Locale.ROOT).matches(".*\\boffline\\b.*")) return true;
        return false;
    }

    static DungeonRun.Member member(String headName) {
        String n = DungeonRun.clean(Text.strip(headName));
        int sp = n.lastIndexOf(' ');
        String last = sp >= 0 ? n.substring(sp + 1) : n; // heads may carry a rank prefix
        for (DungeonRun.Member m : DungeonRun.party.values())
            if (m.name.equalsIgnoreCase(n) || m.name.equalsIgnoreCase(last)) return m;
        return null;
    }

    private static void onTooltip(ItemStack stack, List<Component> lines) {
        if (feature == null || !feature.isEnabled() || !feature.tooltip.get() || stack.isEmpty()) return;
        if (!stack.is(Items.PLAYER_HEAD) || leapMenu() == null) return;
        DungeonRun.Member m = member(Text.name(stack));
        log(Text.name(stack), m);
        if (m == null || m.cls.isEmpty()) return;
        lines.add(Component.literal("Class: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(m.cls + (m.level.isEmpty() ? "" : " " + m.level)).withStyle(classStyle(m.cls))));
        if (dead(stack, m)) lines.add(Component.literal("DEAD").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
    }

    /** Each name is written once per game start. */
    static void log(String name, DungeonRun.Member m) {
        if (Features.DUNGEON_DEBUG == null || !Features.DUNGEON_DEBUG.debug.get()) return;
        String log = name + " -> " + (m == null ? "no tab match" : m.cls);
        if (logged.add(log)) SkyHubClient.LOGGER.info("[dungeon] leap head {}", log);
    }

    private static ChatFormatting classStyle(String cls) {
        return switch (cls) {
            case "Archer" -> ChatFormatting.RED;
            case "Berserk" -> ChatFormatting.GOLD;
            case "Healer" -> ChatFormatting.LIGHT_PURPLE;
            case "Mage" -> ChatFormatting.AQUA;
            case "Tank" -> ChatFormatting.GREEN;
            default -> ChatFormatting.GRAY;
        };
    }

    private static HudWidget.Content panel(boolean preview) {
        if (icon == null) icon = new ItemStack(Items.ENDER_PEARL);
        Panel p = new Panel("Leap To", PURPLE, icon);
        if (preview) {
            p.line("Mage", DungeonInfoClient.classColor("Mage"), "Steve", WHITE, "slot 1", GRAY);
            p.line("Healer", DungeonInfoClient.classColor("Healer"), "Alex", WHITE, "DEAD", RED);
            return p.build();
        }
        AbstractContainerScreen<?> cs = leapMenu();
        if (cs == null) return null;
        record Row(String cls, String name, int pos, boolean dead) {}
        List<Row> rows = new ArrayList<>();
        int pos = 0;
        for (Slot s : cs.getMenu().slots) {
            if (!isHead(s)) continue;
            ItemStack st = s.getItem();
            pos++;
            DungeonRun.Member m = member(Text.name(st));
            rows.add(new Row(m == null || m.cls.isEmpty() ? "?" : m.cls, Text.name(st), pos, dead(st, m)));
        }
        rows.sort(Comparator.comparing(Row::cls));
        for (Row r : rows)
            p.line(r.cls(), DungeonInfoClient.classColor(r.cls()), r.name(), r.dead() ? RED : WHITE,
                    r.dead() ? "DEAD" : "head " + r.pos(), r.dead() ? RED : GRAY);
        if (p.isEmpty()) p.note("No teammates in the menu", GRAY);
        return p.build();
    }
}

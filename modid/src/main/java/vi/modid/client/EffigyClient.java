package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import vi.modid.render.WorldRender;
import vi.modid.rift.EffigyFeature;
import vi.modid.skyblock.SkyBlockLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Which effigies are broken, for {@link EffigyFeature}. Close by, the block itself says it: redstone while it can be
 * broken, bedrock after. Further away the sidebar does, with one sign per effigy on its "Effigies" line: grey = not
 * broken, red = broken. That the signs are in this order is not confirmed, so a block that was seen wins.
 */
public final class EffigyClient {
    private static final BlockPos[] PLACES = {
            new BlockPos(150, 73, 95), new BlockPos(193, 87, 119), new BlockPos(235, 104, 147),
            new BlockPos(293, 90, 134), new BlockPos(262, 93, 94), new BlockPos(240, 123, 118)};
    private static final int RED = 0xFFFF5555, GREY = 0xFF888888, LOOK = 2, SEE_BLOCKS = 40;

    private static EffigyFeature feature;
    private static final boolean[] broken = new boolean[PLACES.length];
    private static boolean here;
    private static int ticks;
    private static String lastLog = "";

    private EffigyClient() {}

    public static void register(EffigyFeature f) {
        feature = f;
        ClientTickEvents.END_CLIENT_TICK.register(EffigyClient::tick);
        WorldRender.register(EffigyClient::render);
    }

    private static void tick(Minecraft mc) {
        if (++ticks % 10 != 0) return;
        here = false;
        if (mc.player == null || mc.level == null || !feature.isEnabled()) return;
        if (!SkyBlockLocation.islandNow().toLowerCase(Locale.ROOT).contains("rift")) return;
        Component line = sidebarLine(mc);
        String sub = SkyBlockLocation.subArea().toLowerCase(Locale.ROOT);
        if (line == null && !sub.contains("stillgore") && !sub.contains("oubliette")) return;
        here = true;

        List<Boolean> signs = line == null ? List.of() : signs(line);
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < PLACES.length; i++) {
            Boolean block = block(mc, PLACES[i]);
            Boolean sign = signs.size() == PLACES.length ? signs.get(i) : null;
            broken[i] = block != null ? block : sign != null && sign;
            log.append(" ").append(i + 1).append(" sign=").append(sign).append(" block=").append(block);
        }
        if (feature.debug.get() && !log.toString().equals(lastLog)) {
            lastLog = log.toString();
            SkyHubClient.LOGGER.info("[effigies] '{}'{}", line == null ? "" : line.getString(), log);
        }
    }

    /** TRUE if this effigy is broken, FALSE if not, null if we are too far away to see its blocks. */
    private static Boolean block(Minecraft mc, BlockPos at) {
        if (mc.player.position().distanceTo(Vec3.atCenterOf(at)) > SEE_BLOCKS) return null;
        boolean bedrock = false;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-LOOK, -LOOK, -LOOK), at.offset(LOOK, LOOK, LOOK))) {
            var s = mc.level.getBlockState(p);
            if (s.is(Blocks.REDSTONE_BLOCK)) return false;
            if (s.is(Blocks.BEDROCK)) bedrock = true;
        }
        return bedrock ? true : null;
    }

    /** The sidebar's "Effigies" line with its colours, or null. */
    private static Component sidebarLine(Minecraft mc) {
        Scoreboard sb = mc.level.getScoreboard();
        Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (obj == null) return null;
        for (PlayerScoreEntry e : sb.listPlayerScores(obj)) {
            PlayerTeam team = sb.getPlayersTeam(e.owner());
            if (team == null) continue;
            Component c = Component.empty().append(team.getPlayerPrefix()).append(e.owner()).append(team.getPlayerSuffix());
            if (c.getString().contains("Effigies")) return c;
        }
        return null;
    }

    /** One entry per red or grey sign after the word: TRUE = red = broken. Colours come as styles or as § codes. */
    private static List<Boolean> signs(Component line) {
        List<Boolean> out = new ArrayList<>();
        boolean[] after = {false};
        line.visit((style, text) -> {
            Boolean red = colour(style);
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                if (ch == '§' && i + 1 < text.length()) {
                    char code = Character.toLowerCase(text.charAt(++i));
                    red = code == 'c' || code == '4' ? Boolean.TRUE : code == '7' || code == '8' ? Boolean.FALSE : null;
                } else if (ch == ':') after[0] = true;
                else if (after[0] && red != null && !Character.isWhitespace(ch) && !Character.isLetterOrDigit(ch)) out.add(red);
            }
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    private static Boolean colour(Style style) {
        if (style.getColor() == null) return null;
        int rgb = style.getColor().getValue(), r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        if (r > g + 60 && r > b + 60) return true;
        return Math.abs(r - g) < 20 && Math.abs(g - b) < 20 && r < 230 ? false : null;
    }

    private static void render(WorldRender.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        if (!here || mc.player == null || !feature.isEnabled()) return;
        for (int i = 0; i < PLACES.length; i++) {
            if (broken[i] && !feature.broken.get()) continue;
            BlockPos p = PLACES[i];
            int color = broken[i] ? GREY : RED;
            double dist = mc.player.position().distanceTo(Vec3.atCenterOf(p));
            f.blockBox(p.getX(), p.getY(), p.getZ(), color, 2f);
            if (feature.beam.get()) f.beam(p.getX(), p.getY() + 1, p.getZ(), 60, color, 2f);
            String label = "Effigy" + (broken[i] ? " (broken)" : "") + (feature.distance.get() ? String.format(Locale.ROOT, " (%.0fm)", dist) : "");
            f.label(label, new Vec3(p.getX() + 0.5, p.getY() + 1.6, p.getZ() + 0.5), (float) Math.max(1, dist / 12), color);
        }
    }
}

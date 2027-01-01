package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vi.modid.alerts.Alerts;
import vi.modid.client.puzzles.ServerTicks;
import vi.modid.dungeons.DungeonRun;
import vi.modid.dungeons.LividFinderFeature;
import vi.modid.dungeons.LividLogic;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.kuudra.KuudraFight;
import vi.modid.render.WorldRender;
import vi.modid.skyblock.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static vi.modid.hud.Panel.*;

/** Livid Finder: reads the ceiling wool and the Livids' names, and boxes the real one. {@link LividLogic} decides. */
public final class LividFinderClient {
    /** Blocks of the coloured ceiling. Other mods each read a different one, so any that is wool will do. */
    private static final List<BlockPos> CEILING = List.of(new BlockPos(5, 108, 43), new BlockPos(6, 109, 43), new BlockPos(5, 110, 42));

    private static LividFinderFeature feature;
    private static Object lastLevel;
    private static LividLogic logic = new LividLogic();
    private static Player real;
    private static String lastLog = "";

    private LividFinderClient() {}

    public static void register(LividFinderFeature f) {
        feature = f;
        DungeonRun.onChat(s -> logic.chat(s, ServerTicks.now()));
        ClientTickEvents.END_CLIENT_TICK.register(LividFinderClient::tick);
        WorldRender.register(frame -> draw(frame.occluded()));
        HudManager.register(new HudWidget("Livid Timer", f.x, f.y, f.scale,
                () -> f.isEnabled() && f.timer.get() && onFloor() && logic.safeFor(ServerTicks.now()) > 0,
                preview -> {
                    long left = preview ? 130 : logic.safeFor(ServerTicks.now());
                    return KuudraFight.bigText(String.format(Locale.ROOT, "Livid in %.1fs", left / 20.0), left > 40 ? GOLD : GREEN);
                }).where(HudWidget.Where.DUNGEONS).when(HudWidget.When.POPUP));
    }

    private static boolean onFloor() {
        return (DungeonRun.floor.equals("F5") || DungeonRun.floor.equals("M5")) && DungeonRun.end == 0;
    }

    private static void tick(Minecraft mc) {
        if (mc.level != lastLevel) { lastLevel = mc.level; logic = new LividLogic(); lastLog = ""; }
        real = null;
        if (!feature.isEnabled() || mc.level == null || mc.player == null || !DungeonRun.inDungeon() || !onFloor()) return;

        List<Player> livids = new ArrayList<>();
        for (Player p : mc.level.players()) if (LividLogic.isLivid(name(p))) livids.add(p);
        if (livids.isEmpty()) return;

        String wool = wool(mc);
        if (logic.update(ServerTicks.now(), mc.player.hasEffect(MobEffects.BLINDNESS), wool) && feature.alert.get())
            Alerts.show("Real Livid: " + logic.real().name() + " (" + logic.real().colour() + ")", logic.real().argb(), true);
        if (logic.real() != null)
            for (Player p : livids) if (p.isAlive() && name(p).equals(logic.real().entity())) { real = p; break; }

        if (DungeonRun.debug()) {
            String s = "ceiling=" + wool + " real=" + logic.real() + " found=" + (real != null) + " names=" + livids.stream().map(LividFinderClient::name).sorted().toList();
            if (!s.equals(lastLog)) SkyHubClient.LOGGER.info("[dungeon] livid {}", s);
            lastLog = s;
        }
    }

    private static String name(Player p) { return Text.strip(p.getName().getString()).trim(); }

    private static String wool(Minecraft mc) {
        for (BlockPos at : CEILING) {
            String id = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(at).getBlock()).getPath();
            if (LividLogic.isWool(id)) return id;
        }
        return "";
    }

    private static void draw(WorldRender.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        if (real == null || !feature.isEnabled() || !feature.box.get() || mc.player == null || mc.player.hasEffect(MobEffects.BLINDNESS)) return;
        Vec3 at = real.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
        AABB box = real.getBoundingBox().move(at.subtract(real.position())).inflate(0.1);
        int colour = logic.real().argb();
        f.filledBox(box, colour & 0xFFFFFF | 0x50000000);
        f.box(box, colour, feature.width.get().floatValue());
        KuudraFight.label(f, "Livid", new Vec3(at.x, box.maxY + 0.7, at.z), colour);
    }
}

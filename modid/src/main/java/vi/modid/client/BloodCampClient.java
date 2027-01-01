package vi.modid.client;

import com.mojang.authlib.properties.Property;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vi.modid.alerts.Alerts;
import vi.modid.client.puzzles.ServerTicks;
import vi.modid.dungeons.BloodCampFeature;
import vi.modid.dungeons.BloodLogic;
import vi.modid.dungeons.DungeonRooms;
import vi.modid.dungeons.DungeonRun;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.kuudra.KuudraFight;
import vi.modid.render.WorldRender;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import static vi.modid.hud.Panel.*;

/** Blood Camp Timer: reads the Watcher's lines and follows the heads it throws. {@link BloodLogic} does the sums. */
public final class BloodCampClient {
    /** Heads this close to the Watcher are its own. A head with a skin we don't know must start right next to it. */
    private static final double NEAR = 20, BESIDE = 3;
    /** A mark goes this long after its mob should be there (ticks). */
    private static final int KEEP = 20;

    private static BloodCampFeature feature;
    private static Object lastLevel;
    private static BloodLogic logic = new BloodLogic();
    private static boolean alerted;
    /** The heads it threw, by entity id. */
    private static final Map<Integer, BloodLogic.Head> heads = new HashMap<>();
    private static Zombie watcher;

    private BloodCampClient() {}

    public static void register(BloodCampFeature f) {
        feature = f;
        DungeonRun.onChat(BloodCampClient::chat);
        ClientTickEvents.END_CLIENT_TICK.register(BloodCampClient::tick);
        WorldRender.register(frame -> draw(frame.occluded()));
        HudManager.register(new HudWidget("Blood Camp Timer", f.x, f.y, f.scale,
                () -> f.isEnabled() && f.timer.get() && here() && left() > 0,
                preview -> {
                    long left = preview ? 130 : left();
                    return KuudraFight.bigText(String.format(Locale.ROOT, "Watcher moves in %.1fs", left / 20.0), left > 40 ? GOLD : GREEN);
                }).where(HudWidget.Where.DUNGEONS).when(HudWidget.When.POPUP));
    }

    private static void chat(String line) {
        long now = ServerTicks.now();
        BloodLogic.Said said = logic.chat(line, now, DungeonRun.startSeen);
        if (said != BloodLogic.Said.NOTHING && DungeonRun.debug())
            SkyHubClient.LOGGER.info("[dungeon] blood {} {} ticks after the greeting", said, logic.sinceGreeting(now));
    }

    /** Ticks until the Watcher moves, 0 or less if it has or isn't awake. */
    private static long left() {
        long since = logic.sinceGreeting(ServerTicks.now());
        return since < 0 || DungeonRun.bloodDone > 0 ? 0 : Math.round(feature.seconds.get() * 20) - since;
    }

    private static boolean here() {
        DungeonRooms.Current room = DungeonRooms.current();
        return !feature.inRoom.get() || room != null && room.name().equals("Blood");
    }

    private static void tick(Minecraft mc) {
        if (mc.level != lastLevel) { lastLevel = mc.level; logic = new BloodLogic(); alerted = false; forget(); }
        if (!feature.isEnabled() || mc.level == null || mc.player == null || !DungeonRun.inDungeon()
                || DungeonRun.bloodDone > 0 || DungeonRun.bossEntry > 0) { forget(); return; }

        long now = ServerTicks.now();
        if (!alerted && logic.sinceGreeting(now) >= 0 && left() <= 0) {
            alerted = true;
            if (feature.alert.get() && here()) Alerts.show("Watcher moves: kill the blood mobs!", RED, true);
        }
        if (feature.spots.get()) followHeads(mc, now);
        else forget();
    }

    private static void forget() { heads.clear(); watcher = null; }

    private static void followHeads(Minecraft mc, long now) {
        if (watcher == null || !watcher.isAlive() || mc.level.getEntity(watcher.getId()) != watcher) {
            watcher = null;
            for (Entity e : mc.level.entitiesForRendering())
                if (e instanceof Zombie z && BloodLogic.isWatcher(skin(z))) { watcher = z; break; }
        }
        heads.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        if (watcher == null) return;
        for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, watcher.getBoundingBox().inflate(NEAR))) {
            BloodLogic.Head head = heads.get(s.getId());
            if (head == null) {
                String skin = skin(s);
                boolean known = BloodLogic.isMob(skin);
                // stays off the list, so a stand that gets its head a moment later still counts
                if (skin.isEmpty() || !known && s.distanceTo(watcher) > BESIDE) continue;
                heads.put(s.getId(), head = new BloodLogic.Head(s.getX(), s.getY(), s.getZ()));
                if (!known && DungeonRun.debug()) SkyHubClient.LOGGER.info("[dungeon] blood unknown head {}", skin);
            }
            boolean flying = head.flying();
            head.update(s.getX(), s.getY(), s.getZ(), now, logic.firstWave());
            if (!flying && head.flying() && DungeonRun.debug())
                SkyHubClient.LOGGER.info("[dungeon] blood head {} flies, first wave {}", s.getId(), logic.firstWave());
        }
    }

    /** The texture id of the head it wears, or "". */
    private static String skin(LivingEntity e) {
        ResolvableProfile profile = e.getItemBySlot(EquipmentSlot.HEAD).get(DataComponents.PROFILE);
        if (profile == null) return "";
        for (Property p : profile.partialProfile().properties().get("textures")) {
            try {
                String json = new String(Base64.getDecoder().decode(p.value()), StandardCharsets.UTF_8);
                int at = json.indexOf("/texture/");
                return at < 0 ? "" : json.substring(at + 9).split("\"")[0];
            } catch (IllegalArgumentException ignored) { /* not base64 */ }
        }
        return "";
    }

    private static void draw(WorldRender.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        if (!feature.isEnabled() || !feature.spots.get() || mc.level == null) return;
        long now = ServerTicks.now();
        float width = feature.width.get().floatValue();
        heads.forEach((id, head) -> {
            Entity e = mc.level.getEntity(id);
            // the first bit of the flight is too short to know the direction
            if (e == null || !head.flying() || head.flown() < 0.6 || head.left(now) < -KEEP) return;
            double[] end = head.end();
            Vec3 spot = new Vec3(end[0], end[1] + 2, end[2]);
            long left = head.left(now);
            int colour = left > 30 ? GREEN : left > 10 ? GOLD : RED;
            AABB box = new AABB(spot, spot).inflate(0.5);
            f.filledBox(box, colour & 0xFFFFFF | 0x40000000);
            f.box(box, colour, width);
            f.line(e.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true)).add(0, 2, 0), spot, colour, width / 2);
            if (feature.countdown.get())
                f.label(left > 0 ? String.format(Locale.ROOT, "%.1fs", left / 20.0) : "Now", spot.add(0, 1.4, 0),
                        (float) Math.clamp(f.cameraPos().distanceTo(spot) / 6, 1.5, 5), colour);
        });
    }
}

package vi.modid.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vi.modid.alerts.Alerts;
import vi.modid.hud.Panel;
import vi.modid.render.WorldRender;
import vi.modid.skyblock.ChatFeed;
import vi.modid.skyblock.Text;
import vi.modid.slayer.MiniBossFeature;
import vi.modid.slayer.MiniBossFeature.Mini;
import vi.modid.slayer.SlayerType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Chat alert and outlines for {@link MiniBossFeature}. */
public final class MiniBossClient {
    private record Seen(Entity tag, Entity body, boolean big) {}

    private static MiniBossFeature feature;
    private static List<Seen> seen = new ArrayList<>();
    private static final Set<String> logged = new HashSet<>();
    private static int ticks;

    private MiniBossClient() {}

    public static void register(MiniBossFeature f) {
        feature = f;
        ChatFeed.register((message, overlay) -> {
            if (overlay || !feature.isEnabled()) return;
            String line = Text.strip(message.getString());
            Mini m = MiniBossFeature.spawned(line);
            if (m == null) return;
            if (feature.debug.get()) SkyHubClient.LOGGER.info("[mini-boss] chat '{}' -> {}", line, m);
            if (feature.alert.get() && (m.big() || !feature.onlyBig.get()))
                Alerts.show((m.big() ? "Strong mini-boss: " : "Mini-boss: ") + m.name(), m.big() ? Panel.GOLD : Panel.ORANGE, feature.sound.get());
        });
        ClientTickEvents.END_CLIENT_TICK.register(MiniBossClient::tick);
        WorldRender.register(MiniBossClient::render);
    }

    private static void tick(Minecraft mc) {
        if (++ticks % 4 != 0) return;
        seen = new ArrayList<>();
        if (mc.player == null || mc.level == null || !feature.isEnabled() || !feature.outline.get()) return;
        SlayerType doing = SlayerMeterClient.doing();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e.distanceToSqr(mc.player) > 40 * 40) continue;
            String name = SlayerHighlightClient.name(e);
            Mini m = name == null ? null : MiniBossFeature.in(name);
            if (m == null || feature.onlyQuest.get() && m.slayer() != doing) continue;
            Entity body = SlayerHighlightClient.bodyFor(mc, e, false);
            seen.add(new Seen(e, body, m.big()));
            if (feature.debug.get() && logged.add(name.replaceAll("[\\d.,]+[kKmM]?", "")))
                SkyHubClient.LOGGER.info("[mini-boss] tag '{}' body={}", name, body == null ? "none" : body.getType());
        }
    }

    private static void render(WorldRender.Frame frame) {
        if (seen.isEmpty() || !feature.isEnabled()) return;
        WorldRender.Frame f = frame.occluded(); // never through walls
        for (Seen s : seen) {
            if (s.tag().isRemoved()) continue;
            Vec3 t = s.tag().position();
            AABB box = s.body() != null && !s.body().isRemoved() ? s.body().getBoundingBox().inflate(0.15)
                    : new AABB(t.x - 0.5, t.y - 2, t.z - 0.5, t.x + 0.5, t.y - 0.1, t.z + 0.5);
            f.box(box, s.big() ? Panel.GOLD : Panel.ORANGE, s.big() ? 4f : 3f);
        }
    }
}

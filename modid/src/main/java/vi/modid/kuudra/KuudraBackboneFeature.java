package vi.modid.kuudra;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import vi.modid.alerts.Alerts;
import vi.modid.client.puzzles.ServerTicks;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.skyblock.Text;

import java.util.Locale;

/** Kuudra Backbone Alert: a bar from your Bonemerang throw to the moment it hits Kuudra's back, then "REND NOW!". Display only, you pull yourself. */
public class KuudraBackboneFeature extends Feature {
    private static final int GREEN = 0xFF55FF55, GOLD = 0xFFFFAA00, RED = 0xFFFF5555;
    private static final double NEAR = 26;

    public final Setting.Bool sound = add(new Setting.Bool("sound", "Sound", true));
    public final Setting.Slider earlier = add(new Setting.Slider("earlier", "Say It Earlier (ticks, below 0 is later)", 0, -10, 10, 1));
    public final Setting.Bool bossOnly = add(new Setting.Bool("boss_only", "Only In The Kuudra Boss Fight", true));
    private final Setting.Group layout = add(new Setting.Group("layout", "Position & Size"));
    public final Setting.Slider x = inLayout(new Setting.Slider("x", "X (%)", 50, 0, 100, 1));
    public final Setting.Slider y = inLayout(new Setting.Slider("y", "Y (%)", 60, 0, 100, 1));
    public final Setting.Slider scale = inLayout(new Setting.Slider("scale", "Size", 2.0, 0.5, 4.0, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Kuudra Backbone (debug)", false));

    private final BackboneTimer timer = new BackboneTimer();
    private Vec3 from = Vec3.ZERO;
    private long thrownAt;
    private int bone = -1;

    public KuudraBackboneFeature() {
        super("kuudra_backbone", "Kuudra Backbone Alert",
                "Throw your Bonemerang and a bar fills until it hits Kuudra's back. Then it says REND NOW!", Category.COMBAT, "Kuudra");
    }

    private <S extends Setting<?>> S inLayout(S s) { s.setGroup(layout); return add(s); }

    private boolean active() { return isEnabled() && (!bossOnly.get() || KuudraFight.on() && KuudraFight.phase == KuudraLogic.BOSS); }

    public void install() {
        HudManager.register(new HudWidget("Kuudra Backbone Alert", x, y, scale,
                () -> active() && (timer.flying() || timer.pull(ServerTicks.now())), this::content));
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide() && hand == InteractionHand.MAIN_HAND && active()) used(player, player.getItemInHand(hand));
            return InteractionResult.PASS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void used(Player me, ItemStack item) {
        if (!Text.name(item).toLowerCase(Locale.ROOT).contains("bonemerang") && !"BONE_BOOMERANG".equals(Text.skyblockId(item))) return;
        if (!timer.thrown(ServerTicks.now(), (int) Math.round(earlier.get()))) return;
        from = me.getEyePosition();
        thrownAt = ServerTicks.now();
        bone = -1;
        if (debug.get()) KuudraFight.LOGGER.info("[kuudra backbone] thrown, phase {}", KuudraFight.phase);
    }

    private void tick(Minecraft mc) {
        if (!active() || mc.level == null || mc.player == null) {
            timer.reset();
            return;
        }
        if (!timer.flying()) return;
        long now = ServerTicks.now();
        boolean seen = behind(mc) && timer.hit(now);
        if (!seen && !timer.tick(now)) return;
        if (sound.get()) Alerts.ding(1.6f);
        if (debug.get()) KuudraFight.LOGGER.info("[kuudra backbone] rend now, {} ticks after the throw, {}", now - thrownAt, seen ? "bone seen behind it" : "by the timer");
    }

    /** True once the flying bone is behind Kuudra, or behind another mob when there is no Kuudra. */
    private boolean behind(Minecraft mc) {
        Entity b = bone < 0 ? null : mc.level.getEntity(bone);
        if (b == null) b = find(mc);
        if (b == null) return false;
        if (KuudraFight.kuudra != null) return behind(b, KuudraFight.kuudra);
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof LivingEntity mob && mob.isAlive() && !(mob instanceof Player) && !(mob instanceof ArmorStand) && behind(b, mob)) return true;
        }
        return false;
    }

    private static boolean behind(Entity bone, LivingEntity mob) {
        Vec3 d = bone.position().subtract(mob.position()), look = mob.getViewVector(1);
        return BackboneTimer.behind(d.x, d.y, d.z, look.x, look.z, mob.getBbWidth());
    }

    /** The bone is a stand holding a bone. Yours is the closest one in front of you, soon after the throw. */
    private Entity find(Minecraft mc) {
        if (ServerTicks.now() - thrownAt > 15) return null;
        Vec3 look = mc.player.getViewVector(1);
        Entity best = null;
        double near = Double.MAX_VALUE;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof ArmorStand stand) || !stand.getMainHandItem().is(Items.BONE) || e.position().distanceTo(from) > NEAR) continue;
            Vec3 d = e.position().subtract(mc.player.position());
            if (d.length() < 0.1 || d.normalize().dot(look) < 0.35 || d.length() >= near) continue;
            near = d.length();
            best = e;
        }
        if (best != null) {
            bone = best.getId();
            if (debug.get()) KuudraFight.LOGGER.info("[kuudra backbone] bone found {} blocks away", String.format(Locale.ROOT, "%.1f", near));
        }
        return best;
    }

    private HudWidget.Content content(boolean preview) {
        long now = ServerTicks.now();
        if (!preview && timer.pull(now)) return KuudraFight.bigText("REND NOW!", GREEN);
        double done = preview ? 0.4 : timer.progress(now);
        int color = done > 0.85 ? GREEN : done > 0.6 ? GOLD : RED;
        String text = "Backbone " + Math.round(done * 100) + "%";
        Font font = Minecraft.getInstance().font;
        return new HudWidget.Content() {
            public int width() { return 84; }
            public int height() { return 17; }
            public void draw(GuiGraphicsExtractor g) {
                g.text(font, text, (84 - font.width(text)) / 2, 2, color);
                g.fill(2, 12, 82, 15, 0xA0202020);
                g.fill(2, 12, 2 + (int) Math.round(80 * done), 15, color);
            }
        };
    }
}

package vi.modid.kuudra;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import vi.modid.alerts.Alerts;
import vi.modid.client.Chat;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.hud.Panel;
import vi.modid.render.WorldRender;
import vi.modid.skyblock.Text;

import java.util.Locale;

import static vi.modid.hud.Panel.*;

/** Kuudra Boss: its real health, the side it comes up on, how hard each Rend pull hit, and a warning before a tentacle hits. Display only. */
public class KuudraBossFeature extends Feature {
    public final Setting.Bool panel = add(new Setting.Bool("panel", "Boss Panel", true));
    public final Setting.Bool floating = add(new Setting.Bool("floating", "Health Over Kuudra", true));
    public final Setting.Bool outline = add(new Setting.Bool("outline", "Outline Kuudra", true));
    public final Setting.Bool sideAlert = add(new Setting.Bool("side", "Alert For The Side It Comes Up On", true));
    public final Setting.Bool rend = add(new Setting.Bool("rend", "Rend Damage In Your Own Chat", true));
    public final Setting.Bool danger = add(new Setting.Bool("danger", "Warn Me When The Floor Under Me Changes Colour", true));
    public final Setting.Bool sound = add(new Setting.Bool("sound", "Sound With The Alerts", true));
    private final Setting.Group layout = add(new Setting.Group("layout", "Panel Position & Size"));
    public final Setting.Slider x = inLayout(new Setting.Slider("x", "Panel X (%)", 60, 0, 100, 1));
    public final Setting.Slider y = inLayout(new Setting.Slider("y", "Panel Y (%)", 30, 0, 100, 1));
    public final Setting.Slider scale = inLayout(new Setting.Slider("scale", "Panel Size", 1.0, 0.5, 3.0, 0.1));
    private final Setting.Group warning = add(new Setting.Group("warning", "Tentacle Warning Position & Size"));
    public final Setting.Slider wx = inWarning(new Setting.Slider("warning_x", "Warning X (%)", 50, 0, 100, 1));
    public final Setting.Slider wy = inWarning(new Setting.Slider("warning_y", "Warning Y (%)", 40, 0, 100, 1));
    public final Setting.Slider wscale = inWarning(new Setting.Slider("warning_scale", "Warning Size", 3.0, 0.5, 5.0, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log Kuudra Boss (debug)", false));

    private ItemStack icon;
    private int level, ticks;

    public KuudraBossFeature() {
        super("kuudra_boss", "Kuudra Boss",
                "Kuudra's real health, the side it comes up on, Rend damage and a warning before a tentacle hits.",
                Category.COMBAT, "Kuudra");
    }

    private <S extends Setting<?>> S inLayout(S s) { s.setGroup(layout); return add(s); }
    private <S extends Setting<?>> S inWarning(S s) { s.setGroup(warning); return add(s); }

    public void install() {
        HudManager.register(new HudWidget("Kuudra Boss", x, y, scale,
                () -> isEnabled() && panel.get() && KuudraFight.phase >= KuudraLogic.STUN && KuudraFight.kuudra != null, this::content));
        HudManager.register(new HudWidget("Kuudra Tentacle Warning", wx, wy, wscale, () -> isEnabled() && danger.get() && level > 0,
                preview -> preview || level == 2 ? KuudraFight.bigText("JUMP!", 0xFFFFFF55) : KuudraFight.bigText("Danger", RED)));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        WorldRender.register(this::draw);
    }

    private void tick(Minecraft mc) {
        if (++ticks % 2 != 0) return;
        int before = level;
        level = 0;
        if (!isEnabled() || !danger.get() || KuudraFight.phase < 0 || mc.player == null || mc.level == null) return;
        for (int i = 0; i < 5 && level == 0; i++) {
            String block = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(mc.player.blockPosition().below(i)).getBlock()).getPath();
            level = FightLogic.danger(block);
            if (level > 0) KuudraFight.log("floor " + block, "floor under you is {} in phase {}", block, KuudraFight.phase);
        }
        if (level == 2 && before != 2 && sound.get()) Alerts.ding(2f);
    }

    void sideFound(FightLogic.Side side) {
        if (isEnabled() && sideAlert.get()) Alerts.show("Kuudra: " + side, GOLD, sound.get());
    }

    void pulled(double damage, long bossMs) {
        if (!isEnabled() || !rend.get()) return;
        Chat.say("Rend hit for §a" + Text.coins(damage) + "§r, " + String.format(Locale.ROOT, "%.2fs", bossMs / 1000.0) + " into the boss fight");
    }

    private static boolean boss() { return KuudraFight.phase == KuudraLogic.BOSS; }

    private static int healthColor(double left) { return left > 0.75 ? GREEN : left > 0.5 ? 0xFFFFFF55 : left > 0.25 ? ORANGE : RED; }

    private void draw(WorldRender.Frame f) {
        MagmaCube k = KuudraFight.kuudra;
        if (!isEnabled() || k == null || KuudraFight.phase < KuudraLogic.EATEN) return;
        WorldRender.Frame hidden = f.occluded();
        int color = healthColor(FightLogic.left(k.getHealth(), boss()));
        AABB box = k.getBoundingBox();
        if (outline.get()) hidden.box(box, color, 2);
        if (floating.get() && KuudraFight.phase >= KuudraLogic.STUN)
            KuudraFight.label(hidden, FightLogic.health(k.getHealth(), boss()), box.getCenter().add(0, box.getYsize() / 2 + 2, 0), color);
    }

    private HudWidget.Content content(boolean preview) {
        if (icon == null) icon = new ItemStack(Items.MAGMA_CREAM);
        Panel p = new Panel("Kuudra", RED, icon);
        MagmaCube k = KuudraFight.kuudra;
        boolean boss = preview || boss();
        if (!preview && k == null) return null;
        double raw = preview ? 16_000 : k.getHealth(), left = FightLogic.left(raw, boss);
        p.tag(FightLogic.health(raw, boss), healthColor(left), null);
        p.bar(left, Math.round(left * 100) + "%", healthColor(left));
        FightLogic.Side side = preview ? FightLogic.Side.RIGHT : KuudraFight.side;
        if (side != null) p.line("Side", LABEL, side.name(), GOLD, "", GRAY);
        if (boss) {
            double far = preview ? 13.1 : distance(Minecraft.getInstance(), k);
            // 12 to 14 blocks is IQ Addons' range for throwing the Bonemerang
            p.line("Distance", LABEL, String.format(Locale.ROOT, "%.1f", far), far >= 12 && far <= 14 ? GREEN : far < 12 ? RED : ORANGE, "", GRAY);
            double last = preview ? 48_000_000 : KuudraFight.lastRend;
            if (last > 0) p.line("Last Rend", LABEL, Text.coins(last), GREEN, "", GRAY);
        }
        return p.build();
    }

    /** From you to the nearest edge of Kuudra, seen from above. */
    private static double distance(Minecraft mc, MagmaCube k) {
        if (mc.player == null) return 0;
        AABB b = k.getBoundingBox();
        double px = mc.player.getX(), pz = mc.player.getZ();
        return Math.hypot(px - Math.max(b.minX, Math.min(b.maxX, px)), pz - Math.max(b.minZ, Math.min(b.maxZ, pz)));
    }
}

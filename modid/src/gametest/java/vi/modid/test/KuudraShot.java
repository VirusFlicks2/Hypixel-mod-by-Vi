package vi.modid.test;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import vi.modid.core.*;
import java.util.*;
public class KuudraShot implements FabricClientGameTest {
    static final List<Integer> CLICKS = Collections.synchronizedList(new ArrayList<>());
    static ItemStack item(Item i, String name, String... lore) {
        var s = new ItemStack(i); s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        s.set(DataComponents.LORE, new ItemLore(Arrays.stream(lore).map(l -> (Component) Component.literal(l)).toList())); return s;
    }
    static class Menu extends ChestMenu {
        Menu(MenuType<?> t, int id, Inventory inv, Container c, int rows) { super(t, id, inv, c, rows); }
        @Override public void clicked(int slot, int button, ContainerInput in, Player p) { CLICKS.add(slot); sendAllDataToRemote(); }
    }
    ClientGameTestContext c; TestSingleplayerContext w; StringBuilder bad = new StringBuilder();
    void cmd(String s) { w.getServer().runCommand(s); }
    void chat(String s) { cmd("tellraw @a {text:\"" + s + "\"}"); c.waitTicks(4); }
    void open(String title, Map<Integer, ItemStack> items) {
        w.getServer().runOnServer(s -> {
            var box = new SimpleContainer(54);
            for (int i = 0; i < 54; i++) box.setItem(i, items.getOrDefault(i, item(Items.COAL, " ")));
            s.getPlayerList().getPlayers().get(0).openMenu(new SimpleMenuProvider((id, inv, p) -> new Menu(MenuType.GENERIC_9x6, id, inv, box, 6), Component.literal(title)));
        });
        c.waitTicks(20);
    }
    void close() { c.runOnClient(mc -> mc.player.closeContainer()); c.waitTicks(8); }
    void key(String what, int key, Integer... want) {
        CLICKS.clear(); c.getInput().pressKey(key); c.waitTicks(8);
        System.out.println("KUUDRACHECK " + what + " " + CLICKS); if (!CLICKS.equals(List.of(want))) bad.append("\n" + what + " " + CLICKS);
    }
    void at(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dz = tz - z, dy = ty - y - 1.62; double yaw = Math.toDegrees(Math.atan2(-dx, dz)), pitch = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        cmd(String.format(Locale.ROOT, "fill %d %d %d %d %d %d glass keep", (int) Math.floor(x) - 1, (int) y - 1, (int) Math.floor(z) - 1, (int) Math.floor(x) + 1, (int) y - 1, (int) Math.floor(z) + 1));
        cmd(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.2f %.2f", x, y, z, yaw, pitch)); c.waitTicks(30);
    }
    void use() { c.runOnClient(mc -> mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND)); }
    static Object get(Object o, String n) throws Exception { var f = o.getClass().getDeclaredField(n); f.setAccessible(true); return f.get(o); }
    static net.minecraft.world.phys.Vec3 mark(int i) throws Exception {
        var e = Features.KUUDRA_ETHERWARP; var area = get(e, "area"); if (area == null) return null; var t = ((List<?>) get(area, "targets")).get(i);
        var m = e.getClass().getDeclaredMethod("place", t.getClass(), net.minecraft.world.phys.Vec3.class); m.setAccessible(true);
        return (net.minecraft.world.phys.Vec3) m.invoke(e, t, Minecraft.getInstance().player.getEyePosition());
    }
    static void look(double x, double y, double z) { var p = Minecraft.getInstance().player; double l = Math.sqrt(x * x + y * y + z * z); p.setYRot((float) Math.toDegrees(Math.atan2(-x, z))); p.setXRot((float) -Math.toDegrees(Math.asin(y / l))); }
    void ether(String name, double x, double y, double z, double tx, double ty, double tz, int target) {
        at(x, y, z, tx, ty, tz);
        c.runOnClient(mc -> { try { var a = get(((List<?>) get(Features.KUUDRA_PEARLS, "shots")).get(0), "aim"); look((double) get(a, "x"), (double) get(a, "y"), (double) get(a, "z")); } catch (Exception e) { throw new RuntimeException(e); } });
        c.waitTicks(3); use(); c.waitTicks(7);
        float[] in = c.computeOnClient(mc -> { try { var m = mark(target); if (m == null) return null; var d = m.subtract(mc.player.getEyePosition()); look(d.x, d.y, d.z); return new float[]{mc.player.getYRot(), mc.player.getXRot()}; } catch (Exception e) { throw new RuntimeException(e); } });
        if (in == null) { bad.append("\nno marks " + name); return; }
        c.waitTicks(3); c.takeScreenshot("kuudra-ether-" + name + "-1-flying"); c.waitTicks(24); c.takeScreenshot("kuudra-ether-" + name + "-2-landed");
        double[] l = c.computeOnClient(mc -> { try { var v = (net.minecraft.world.phys.Vec3) get(Features.KUUDRA_ETHERWARP, "landing"); return new double[]{v.x, v.y, v.z, mc.player.getX(), mc.player.getZ()}; } catch (Exception e) { throw new RuntimeException(e); } });
        System.out.println("KUUDRACHECK " + name + " expected and real " + Arrays.toString(l)); if (Math.hypot(l[0] - l[3], l[2] - l[4]) > 2.3) bad.append("\n" + name + Arrays.toString(l));
        cmd(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f", l[0], l[1], l[2])); c.waitTicks(4); // where Hypixel would put you
        c.getInput().holdKey(o -> o.keyShift); c.waitTicks(6); c.takeScreenshot("kuudra-ether-" + name + "-3-sneaking");
        double off = c.computeOnClient(mc -> { try { var d = mark(target).subtract(mc.player.getEyePosition()).normalize(); return Math.toDegrees(Math.acos(Math.min(1, d.dot(mc.player.getViewVector(1))))); } catch (Exception e) { throw new RuntimeException(e); } });
        c.getInput().releaseKey(o -> o.keyShift);
        System.out.println("KUUDRACHECK " + name + " aimed in flight, off after landing by " + off + " degrees"); if (off > 0.3) bad.append("\n" + name + " off " + off);
        c.waitTicks(5);
    }
    void stand(String tag, double x, double y, double z, String name) {
        cmd(String.format(Locale.ROOT, "summon armor_stand %.2f %.2f %.2f {NoGravity:1b,Invisible:1b,Marker:1b,CustomNameVisible:1b,Tags:[%s],CustomName:{text:\"%s\"}}", x, y, z, tag, name));
    }
    void title(String kind, String s) { cmd("title @a " + kind + " {text:\"" + s + "\"}"); }
    static void health(float h) throws Exception {
        var f = LivingEntity.class.getDeclaredField("DATA_HEALTH_ID"); f.setAccessible(true);
        for (var e : Minecraft.getInstance().level.entitiesForRendering()) if (e instanceof MagmaCube m) m.getEntityData().set((EntityDataAccessor<Float>) f.get(null), h);
    }
    @Override public void runTest(ClientGameTestContext c) {
        this.c = c;
        try (var w = c.worldBuilder().create()) {
            this.w = w;
            cmd("time set noon"); cmd("gamerule spawn_mobs false"); cmd("gamemode creative @a"); c.waitTicks(40);
            c.runOnClient(mc -> {
                mc.getWindow().setWindowed(1280, 720);
                for (Feature f : List.of(Features.KUUDRA_PEARLS, Features.KUUDRA_SUPPLIES, Features.KUUDRA_BUILD, Features.KUUDRA_STUN, Features.KUUDRA_BOSS, Features.KUUDRA_ETHERWARP, Features.KUUDRA_BACKBONE, Features.KUUDRA_CHESTS, Features.KUUDRA_RUN, Features.LOADOUT_KEYS, Features.QUIVER_WARNING)) f.setEnabled(true);
                Features.MOD_SETTINGS.testMode.set(true);
            });
            c.waitTicks(10); c.runOnClient(mc -> { mc.options.guiScale().set(2); mc.resizeGui(); });
            cmd("tp @a -102 82 -106"); c.waitTicks(40);
            cmd("fill -117 77 -119 -88 77 -93 netherrack");
            int[][] safe = {{-135,77,-139},{-131,78,-115},{-135,78,-129},{-141,78,-91},{-142,77,-87},{-114,77,-69},{-66,76,-87},{-68,77,-123},{-86,78,-129},{-71,79,-135}};
            for (int[] b : safe) cmd("fill " + (b[0]-2) + " " + b[1] + " " + (b[2]-2) + " " + (b[0]+2) + " " + b[1] + " " + (b[2]+2) + " blackstone");
            cmd("scoreboard objectives add k dummy {text:\"SKYBLOCK\"}"); cmd("scoreboard objectives setdisplay sidebar k"); cmd("scoreboard players set line1 k 1");
            cmd("team add t"); cmd("team join t line1"); cmd("team modify t prefix {text:\"Kuudra's Hollow (T5) \"}"); c.waitTicks(20);
            // ---- supplies
            at(-67.5, 78, -122.5, -94, 80, -106);
            chat("[NPC] Elle: Okay adventurers, I will go and fish up Kuudra!"); c.waitTicks(10);
            double[][] crates = {{-142.5,-151},{-143,-125},{-143,-80},{-113.5,-68.5},{-65.5,-87.5},{-67.5,-122.5}};
            for (double[] k : crates) cmd(String.format(Locale.ROOT, "summon giant %.2f 62 %.2f {NoAI:1b,NoGravity:1b,Silent:1b,PersistenceRequired:1b,Rotation:[50f,0f],equipment:{mainhand:{id:\"minecraft:player_head\",count:1}}}", k[0] + 3.7, k[1]));
            c.waitTicks(25);
            cmd("give @a ender_pearl 16");
            // from Triangle and from X: throw along the low ring, look at a mark in flight, and compare after landing
            ether("tri", -67.5, 78, -122.5, -94, 80, -106, 1);
            chat("Party > [MVP+] Someone: missing shop");
            ether("x", -134.5, 78, -138.5, -106, 80, -113, 0);
            cmd("kill @e[type=giant]");
            chat("[NPC] Elle: OMG! Great work collecting my supplies!");
            chat("[NPC] Elle: Phew! The Ballista is finally ready! It should be strong enough to tank Kuudra's blows now!");
            chat("Someone has been eaten by Kuudra!"); chat("Someone destroyed one of Kuudra's pods!"); chat("[NPC] Elle: POW! SURELY THAT'S IT! I don't think he has any more in him!");
            cmd("fill -112 4 -110 -100 4 -100 netherrack"); at(-106, 5, -106, -135, 10, -106);
            cmd("summon magma_cube -128 4 -106 {Size:29,NoAI:1b,NoGravity:1b,Silent:1b,PersistenceRequired:1b,Rotation:[-90f,0f]}"); c.waitTicks(10);
            w.getServer().runOnServer(s -> s.getPlayerList().getPlayers().get(0).getInventory().setItem(0, item(Items.BONE, "Heroic Bonemerang"))); c.waitTicks(10);
            use(); c.waitTicks(8); c.takeScreenshot("kuudra-bone-1"); c.waitTicks(16); c.takeScreenshot("kuudra-bone-2"); c.waitTicks(30);
            use(); cmd("summon armor_stand -120 5 -106 {NoGravity:1b,Tags:[bone],equipment:{mainhand:{id:\"minecraft:bone\",count:1}}}"); c.waitTicks(4); cmd("tp @e[tag=bone] -135 5 -106"); c.waitTicks(6); c.takeScreenshot("kuudra-bone-3");
            if (!bad.isEmpty()) throw new AssertionError(bad);
        }
    }
}

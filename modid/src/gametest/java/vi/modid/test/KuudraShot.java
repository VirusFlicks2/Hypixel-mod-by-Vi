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
                for (Feature f : List.of(Features.KUUDRA_PEARLS, Features.KUUDRA_SUPPLIES, Features.KUUDRA_BUILD, Features.KUUDRA_STUN, Features.KUUDRA_BOSS, Features.KUUDRA_CHESTS, Features.KUUDRA_RUN, Features.LOADOUT_KEYS, Features.QUIVER_WARNING)) f.setEnabled(true);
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
            stand("sup", -98, 79, -99, "SUPPLIES RECEIVED"); c.waitTicks(25);
            c.takeScreenshot("kuudra-1-next-crate");
            at(-130.5, 79, -114.5, -110, 82, -106);
            for (int p : new int[]{5, 11, 17, 23, 29, 35}) { title("title", "[||||||||||||||||||||] " + p + "%"); c.waitTicks(5); }
            c.takeScreenshot("kuudra-2-pearl-timer");
            for (int p : new int[]{41, 47, 53, 59, 65, 71, 77}) { title("title", "[||||||||||||||||||||] " + p + "%"); c.waitTicks(5); }
            c.takeScreenshot("kuudra-3-pearl-throw"); title("title", " ");
            // throw a real pearl along the low ring and see where it lands
            c.runOnClient(mc -> { try {
                var f = Features.KUUDRA_PEARLS.getClass().getDeclaredField("shots"); f.setAccessible(true); var shot = ((List<?>) f.get(Features.KUUDRA_PEARLS)).get(0);
                var am = shot.getClass().getDeclaredMethod("aim"); am.setAccessible(true); var a = am.invoke(shot); double[] d = new double[3]; int i = 0;
                for (String n : new String[]{"x", "y", "z"}) { var m = a.getClass().getDeclaredMethod(n); m.setAccessible(true); d[i++] = (double) m.invoke(a); }
                mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d[0], d[2]))); mc.player.setXRot((float) -Math.toDegrees(Math.asin(d[1])));
            } catch (Exception e) { throw new RuntimeException(e); } });
            cmd("give @a ender_pearl 16"); c.waitTicks(10);
            c.runOnClient(mc -> mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND)); c.waitTicks(50);
            double[] landed = c.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
            System.out.println("KUUDRACHECK pearl landed " + Arrays.toString(landed) + " want -110 78 -106");
            if (Math.hypot(landed[0] + 110, landed[2] + 106) > 1.6) bad.append("\npearl landed " + Arrays.toString(landed));
            chat("Party > [MVP+] Someone: missing square");
            at(-113.5, 78, -76, -135, 84, -92);
            c.runOnClient(mc -> { try {
                var f = Features.KUUDRA_PEARLS.getClass().getDeclaredField("shots"); f.setAccessible(true); var all = (List<?>) f.get(Features.KUUDRA_PEARLS);
                System.out.println("KUUDRACHECK slash " + all);
                var am = all.get(all.size() - 1).getClass().getDeclaredMethod("aim"); am.setAccessible(true); var a = am.invoke(all.get(all.size() - 1)); double[] d = new double[3]; int i = 0;
                for (String n : new String[]{"x", "y", "z"}) { var m = a.getClass().getDeclaredMethod(n); m.setAccessible(true); d[i++] = (double) m.invoke(a); }
                mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d[0], d[2]))); mc.player.setXRot((float) -Math.toDegrees(Math.asin(d[1])));
            } catch (Exception e) { throw new RuntimeException(e); } });
            title("title", "[||||||||||||||||||||] 10%"); c.waitTicks(5); c.takeScreenshot("kuudra-4-from-slash"); title("title", " ");
            at(-102, 84, -125, -102, 78, -106); c.takeScreenshot("kuudra-5-piles");
            // ---- build
            cmd("kill @e[type=giant]"); cmd("kill @e[tag=sup]");
            chat("[NPC] Elle: OMG! Great work collecting my supplies!");
            int[][] piles = {{-106,-113},{-110,-106},{-98,-99},{-106,-99},{-94,-106},{-98,-113}}; int n = 8;
            for (int[] p : piles) { stand("b", p[0], 79, p[1], n > 90 ? "PROGRESS: COMPLETE" : "PROGRESS: " + n + "%"); n += 18; }
            stand("b", -102, 81, -106, "Building Progress: 53% (3 Players Helping)");
            chat("Your Fresh Tools Perk bonus doubles your building speed for the next 10 seconds!"); chat("Party > [VIP] Other_Player: FRESH"); c.waitTicks(10);
            c.takeScreenshot("kuudra-6-build");
            // ---- eaten
            chat("You purchased Human Cannonball!");
            chat("[NPC] Elle: Phew! The Ballista is finally ready! It should be strong enough to tank Kuudra's blows now!");
            at(-100, 84, -90, -112, 78, -71); title("subtitle", "2"); title("title", " "); c.waitTicks(10); c.takeScreenshot("kuudra-7-eaten");
            // ---- stun
            chat("Someone has been eaten by Kuudra!"); cmd("fill -170 20 -185 -150 24 -165 netherrack"); cmd("fill -157 20 -176 -149 26 -169 netherrack"); at(-161, 25, -183, -155, 27, -172); c.takeScreenshot("kuudra-8-stun");
            // ---- dps, skip, boss
            at(-102, 84, -106, -145, 84, -106);
            chat("Someone destroyed one of Kuudra's pods!");
            cmd("summon magma_cube -145 74 -106 {Size:29,NoAI:1b,NoGravity:1b,Silent:1b,PersistenceRequired:1b}"); c.waitTicks(20);
            c.runOnClient(mc -> { try { health(62_500); } catch (Exception e) { throw new RuntimeException(e); } }); c.waitTicks(6);
            cmd("fill -104 83 -108 -100 83 -104 yellow_terracotta"); c.waitTicks(10); c.takeScreenshot("kuudra-9-dps");
            cmd("fill -104 83 -108 -100 83 -104 netherrack");
            chat("[NPC] Elle: POW! SURELY THAT'S IT! I don't think he has any more in him!");
            cmd("kill @e[type=magma_cube]"); cmd("fill -112 4 -110 -100 4 -100 netherrack"); at(-106, 5, -106, -135, 10, -106); c.waitTicks(10);
            cmd("summon magma_cube -140 4 -106 {Size:29,NoAI:1b,NoGravity:1b,Silent:1b,PersistenceRequired:1b}"); c.waitTicks(10);
            c.runOnClient(mc -> { try { health(24_000); } catch (Exception e) { throw new RuntimeException(e); } }); c.waitTicks(50);
            c.runOnClient(mc -> { try { health(17_500); } catch (Exception e) { throw new RuntimeException(e); } }); c.waitTicks(10);
            c.takeScreenshot("kuudra-10-boss");
            cmd("kill @e[type=magma_cube]"); chat("KUUDRA DOWN!"); c.waitTicks(20);
            // ---- chests, loadouts, arrows
            var chest = new HashMap<Integer, ItemStack>();
            chest.put(11, item(Items.DIAMOND_CHESTPLATE, "Aurora Chestplate")); chest.put(12, item(Items.PLAYER_HEAD, "Crimson Essence x1650")); chest.put(13, item(Items.PLAYER_HEAD, "Kuudra Teeth x3"));
            chest.put(31, item(Items.CHEST, "Open Reward Chest", "Contents", "Cost", "Infernal Kuudra Key")); chest.put(49, item(Items.PAPER, "Info", "Tier: Infernal Kuudra"));
            open("Paid Chest", chest); c.takeScreenshot("kuudra-11-chest"); close();
            var runs = new HashMap<Integer, ItemStack>(); for (int i : new int[]{10, 11, 12, 19, 20}) runs.put(i, item(Items.PLAYER_HEAD, "Kuudra's Hollow", "Tier: Infernal", i == 20 ? "No more chests to open!" : "Chests expire in 1d 3h"));
            open("Vesuvius", runs); c.takeScreenshot("kuudra-12-vesuvius"); close();
            var sets = new HashMap<Integer, ItemStack>(); for (int i : new int[]{14, 15, 16, 23}) sets.put(i, item(Items.LEATHER_CHESTPLATE, "Loadout")); sets.put(44, item(Items.ARROW, "Next Page"));
            open("(1/3) Loadouts", sets); key("loadout 1", InputConstants.KEY_1, 14); key("loadout 4", InputConstants.KEY_4, 23); key("next page", InputConstants.KEY_RIGHT, 44); key("no previous page", InputConstants.KEY_LEFT);
            close(); var armour = new HashMap<Integer, ItemStack>(); armour.put(38, item(Items.EMERALD, "Slot 3: Ready")); open("Armor Sets", armour); key("wardrobe 3", InputConstants.KEY_3, 38); close();
            w.getServer().runOnServer(s -> s.getPlayerList().getPlayers().get(0).getInventory().setItem(8, item(Items.FEATHER, "Flint Arrow", "", "Arrows Remaining: 1,284"))); c.waitTicks(20);
            c.takeScreenshot("kuudra-13-arrows");
            if (!bad.isEmpty()) throw new AssertionError(bad);
        }
    }
}

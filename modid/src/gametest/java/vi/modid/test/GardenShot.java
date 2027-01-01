package vi.modid.test;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import vi.modid.core.*;
import vi.modid.farming.*;
import java.util.*;
public class GardenShot implements FabricClientGameTest {
    ClientGameTestContext c; TestSingleplayerContext w; StringBuilder bad = new StringBuilder();
    static ItemStack item(Item i, String name, String... lore) {
        var s = new ItemStack(i); s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        s.set(DataComponents.LORE, new ItemLore(Arrays.stream(lore).map(l -> (Component) Component.literal(l)).toList())); return s;
    }
    void cmd(String s) { w.getServer().runCommand(s); }
    void chat(String s) { cmd("tellraw @a {text:\"" + s + "\"}"); c.waitTicks(4); }
    void open(String title, Map<Integer, ItemStack> items) {
        w.getServer().runOnServer(s -> {
            var box = new SimpleContainer(54);
            for (int i = 0; i < 54; i++) box.setItem(i, items.getOrDefault(i, item(Items.PAPER, " ")));
            s.getPlayerList().getPlayers().get(0).openMenu(new SimpleMenuProvider((id, inv, p) -> new ChestMenu(MenuType.GENERIC_9x6, id, inv, box, 6), Component.literal(title)));
        });
        c.waitTicks(25);
    }
    void close() { c.runOnClient(mc -> mc.player.closeContainer()); c.waitTicks(8); }
    @SuppressWarnings("unchecked")
    void tab(String... lines) {
        c.runOnClient(mc -> { try {
            var conn = mc.getConnection();
            var f = ClientPacketListener.class.getDeclaredField("listedPlayers"); f.setAccessible(true);
            var set = (Set<PlayerInfo>) f.get(conn); set.removeIf(p -> p.getProfile().name().startsWith("zz"));
            int i = 0;
            for (String l : lines) { var p = new PlayerInfo(new GameProfile(UUID.randomUUID(), String.format("zz%02d", i++)), false); p.setTabListDisplayName(Component.literal(l)); set.add(p); }
        } catch (Exception e) { throw new RuntimeException(e); } });
        c.waitTicks(45);
    }
    void tool(long count) {
        w.getServer().runOnServer(s -> {
            var t = item(Items.DIAMOND_HOE, "Gauss Carrot Shovel"); var tag = new CompoundTag(); tag.putString("id", "THEORETICAL_HOE_CARROT_3"); tag.putString("uuid", "tool-1"); tag.putLong("farmed_cultivating", count);
            t.set(DataComponents.CUSTOM_DATA, CustomData.of(tag)); var inv = s.getPlayerList().getPlayers().get(0).getInventory(); inv.setItem(inv.getSelectedSlot(), t);
        });
    }
    static Object get(Object o, String n) throws Exception { var f = (o instanceof Class<?> k ? k : o.getClass()).getDeclaredField(n); f.setAccessible(true); return f.get(o instanceof Class<?> ? null : o); }
    static Object client(String n) { try { return get(Class.forName("vi.modid.client.GardenClient"), n); } catch (Exception e) { throw new RuntimeException(e); } }
    void want(String what, Object got, Object want) { System.out.println("GARDENCHECK " + what + " " + got); if (!Objects.equals(got, want)) bad.append("\n" + what + " " + got + " want " + want); }
    @Override public void runTest(ClientGameTestContext c) {
        this.c = c;
        try (var w = c.worldBuilder().create()) {
            this.w = w;
            cmd("time set noon"); cmd("gamerule spawn_mobs false"); cmd("gamemode creative @a"); c.waitTicks(40);
            c.runOnClient(mc -> {
                mc.getWindow().setWindowed(1280, 720);
                for (Feature f : List.of(Features.JACOB_CONTEST, Features.CROP_MILESTONES, Features.COMPOSTER)) f.setEnabled(true);
                Features.MOD_SETTINGS.testMode.set(true); Features.JACOB_CONTEST.lead.set(60.0); Features.JACOB_CONTEST.alertEverywhere.set(true);
            });
            c.waitTicks(10); c.runOnClient(mc -> { mc.options.guiScale().set(2); mc.resizeGui(); });
            long now = System.currentTimeMillis(), on = JacobContests.current(now), next = JacobContests.next(now), first = on != 0 ? on : next;
            List<String> t = new ArrayList<>(List.of("Area: Garden", on != 0 ? "Jacob's Contest: " + (on + JacobContests.LENGTH - now) / 60000 + "m left" : "Jacob's Contest:"));
            if (on == 0) t.add(" Starts In: " + (next - now) / 60000 + "m " + (next - now) / 1000 % 60 + "s");
            t.addAll(List.of(" ○ Carrot" + (on != 0 ? " ◆ Top 4.2%" : ""), " \uE051 Melon Slice", " ○ Wild Rose", "Crop Milestones:", " Carrot 45: 99.9%", "Composter:", " Organic Matter: 41.3k", " Fuel: 30k", " Time Left: 2m 10s", " Stored Compost: 1,204", "Pests:", " Alive: 0"));
            tab(t.toArray(String[]::new)); c.waitTicks(120);
            c.takeScreenshot("garden-1-first-look");
            t.removeIf(l -> l.startsWith(" Carrot 45")); tab(t.toArray(String[]::new));
            want("island", c.computeOnClient(mc -> client("inGarden")), true);
            // the three menus
            var m = new HashMap<Integer, ItemStack>(); int i = 10;
            Object[][] have = {{"Wheat", 41_400_296}, {"Carrot", 66_100_000}, {"Potato", 79_407_901}, {"Melon Slice", 136_289_227}, {"Cactus", 51_882_223}, {"Wild Rose", 86_390_195}, {"Pumpkin", 15_000_000}};
            for (Object[] h : have) m.put(i++, item(Items.WHEAT, h[0] + " 46", "Harvest " + h[0] + " on your", "Garden to increase", "", String.format(Locale.ROOT, "Total: %,d", h[1])));
            open("Crop Milestones", m); c.takeScreenshot("garden-2-menu"); close();
            m.clear(); m.put(20, item(Items.PAPER, "Composter Speed VIII", "Current Tier: 8/25")); m.put(21, item(Items.PAPER, "Multi Drop XIII")); m.put(22, item(Items.PAPER, "Fuel Cap VIII")); m.put(23, item(Items.PAPER, "Organic Matter Cap VIII")); m.put(24, item(Items.PAPER, "Cost Reduction XIV"));
            open("Composter Upgrades", m); close(); chat("  COMPOSTER UPGRADED Multi Drop 13➜14");
            // the Calendar page with the contest after this one
            long at = first + JacobContests.EVERY; var d = vi.modid.calendar.SkyBlockCalendar.date(at + 1000);
            m.clear(); String[][] later = {{"Wheat", "Cactus", "Nether Wart"}, {"Potato", "Pumpkin", "Sunflower"}, {"Sugar Cane", "Mushroom", "Moonflower"}};
            for (int k = 0; k < 3; k++) if (d.day() + 3 * k <= 31) m.put(10 + k, item(Items.PAPER, "Day " + (d.day() + 3 * k), "12:00 am to 11:59 pm: Jacob's Farming Contest", " ○ " + later[k][0], " ○ " + later[k][1], " \uE051 " + later[k][2]));
            open(vi.modid.calendar.SkyBlockCalendar.MONTHS[d.month() - 1] + ", Year " + d.year(), m); close();
            want("next known", c.computeOnClient(mc -> ((JacobContests) client("contests")).crops(at) != null), true);
            chat("[NPC] Jacob: You placed in the SILVER bracket in the Carrot Contest!"); chat("[NPC] Jacob: You collected 383,676 items!");
            if (on != 0) {
                cmd("scoreboard objectives add k dummy {text:\"SKYBLOCK\"}"); cmd("scoreboard objectives setdisplay sidebar k");
                String[] s = {"Jacob's Contest", "○ Carrot 12m3s", "Collected 1,000"}; for (int k = 0; k < 3; k++) { cmd("scoreboard players set §" + k + " k " + (9 - k)); cmd("team add t" + k); cmd("team join t" + k + " §" + k); }
                for (int k = 0; k < 3; k++) { cmd("scoreboard players display name §" + k + " k {text:\"\"}"); cmd("team modify t" + k + " prefix {text:\"" + s[k] + " \"}"); }
            }
            // farm carrots
            cmd("fill ~-3 ~-1 ~-3 ~3 ~-1 ~3 farmland"); tool(1000); c.waitTicks(20);
            for (int k = 1; k <= 25; k++) {
                cmd("setblock ~1 ~0.5 ~1 carrots[age=7]"); c.waitTicks(6);
                c.runOnClient(mc -> mc.gameMode.startDestroyBlock(net.minecraft.core.BlockPos.containing(mc.player.position().add(1, 0.5, 1)), net.minecraft.core.Direction.UP));
                tool(1000 + k * 2400L); if (on != 0) cmd("team modify t2 prefix {text:\"SILVER with " + (1000 + k * 2400) + " \"}"); c.waitTicks(14);
            }
            long n = c.computeOnClient(mc -> ((CropMilestones) client("milestones")).count(Crop.CARROT));
            want("carrots", n, 66_100_000L + 25 * 2400);
            c.takeScreenshot("garden-3-farming");
            var comp = c.computeOnClient(mc -> ((Composter) client("composter")).output()); want("composts", comp, 18L);
            // leave the Garden and run dry
            c.runOnClient(mc -> { Features.COMPOSTER.everywhere.set(true); Features.COMPOSTER.lead.set(60.0); }); tab("Area: Hub"); c.waitTicks(20);
            c.takeScreenshot("garden-4-hub");
            c.runOnClient(mc -> mc.setScreenAndShow(new vi.modid.hud.HudEditorScreen(null))); c.waitTicks(10); c.takeScreenshot("garden-5-editor");
            if (!bad.isEmpty()) throw new AssertionError(bad);
        }
    }
}

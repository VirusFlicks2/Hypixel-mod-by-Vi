package vi.modid.test;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import vi.modid.core.Features;
import vi.modid.dungeons.DungeonRun;
import java.util.*;
public class MenuShot implements FabricClientGameTest {
    static final List<Integer> CLICKS = Collections.synchronizedList(new ArrayList<>());
    static ItemStack item(Item i, String name, String... lore) {
        var s = new ItemStack(i); s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        s.set(DataComponents.LORE, new ItemLore(Arrays.stream(lore).map(l -> (Component) Component.literal(l)).toList())); return s;
    }
    static class Menu extends ChestMenu {
        Menu(MenuType<?> t, int id, Inventory inv, Container c, int rows) { super(t, id, inv, c, rows); }
        @Override public void clicked(int slot, int button, ContainerInput in, Player p) { CLICKS.add(slot); sendAllDataToRemote(); }
    }
    ClientGameTestContext c; StringBuilder bad = new StringBuilder();
    void open(TestSingleplayerContext w, String title, int rows, Map<Integer, ItemStack> items) {
        w.getServer().runOnServer(s -> {
            var box = new SimpleContainer(rows * 9);
            for (int i = 0; i < rows * 9; i++) box.setItem(i, items.getOrDefault(i, item(Items.COAL, " ")));
            s.getPlayerList().getPlayers().get(0).openMenu(new SimpleMenuProvider((id, inv, p) ->
                new Menu(rows == 4 ? MenuType.GENERIC_9x4 : MenuType.GENERIC_9x6, id, inv, box, rows), Component.literal(title)));
        });
        c.waitTicks(20);
    }
    /** x and y in the menu's own GUI pixels from its corner. */
    void mouse(double x, double y) {
        double[] at = c.computeOnClient(mc -> { var b = (vi.modid.mixin.AbstractContainerScreenAccessor) mc.gui.screen(); double s = mc.getWindow().getGuiScale();
            return new double[]{(b.modbyvi$getLeftPos() + x) * s, (b.modbyvi$getTopPos() + y) * s}; });
        c.getInput().setCursorPos(at[0], at[1]); c.waitTicks(6);
    }
    void click(String what, Integer... want) {
        CLICKS.clear(); c.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT); c.waitTicks(14);
        System.out.println("MENUCHECK " + what + " " + CLICKS); if (!CLICKS.equals(List.of(want))) bad.append("\n" + what + " " + CLICKS);
    }
    void scale(int s) { c.runOnClient(mc -> { mc.options.guiScale().set(s); mc.resizeGui(); }); c.waitTicks(5); }
    @Override public void runTest(ClientGameTestContext c) {
        this.c = c;
        try (var w = c.worldBuilder().create()) {
            w.getServer().runCommand("time set noon"); w.getServer().runCommand("give @a diamond_sword"); c.waitTicks(60);
            c.runOnClient(mc -> {
                Features.LEAP_HELPER.setEnabled(true); Features.PARTY_FINDER.setEnabled(true); Features.PARTY_FINDER.myClass.set("Mage"); Features.PARTY_FINDER.addAvoid("Griefer99", "left early");
                try {
                    var k = DungeonRun.Member.class.getDeclaredConstructor(String.class); k.setAccessible(true);
                    String[][] who = {{"Archie", "Archer", "XL"}, {"Bert_The_Berserk", "Berserk", "XXXVIII"}, {"Hilda", "Healer", "XLII"}, {"Tony", "Tank", "L"}};
                    for (String[] q : who) { var m = k.newInstance(q[0]); m.cls = q[1]; m.level = q[2]; m.dead = q[0].equals("Hilda"); DungeonRun.party.put(q[0], m); }
                } catch (Exception e) { throw new RuntimeException(e); }
            });
            c.runOnClient(mc -> mc.getWindow().setWindowed(1280, 720)); c.waitTicks(10); scale(2);
            var leap = new HashMap<Integer, ItemStack>(); int i = 11;
            for (String n : new String[]{"[MVP+] Archie", "Bert_The_Berserk", "Hilda", "Tony"}) leap.put(i++, item(Items.PLAYER_HEAD, n, "Click to teleport!"));
            open(w, "Spirit Leap", 4, leap);
            mouse(-60, 5); c.takeScreenshot("menu-leap-plain");
            mouse(8 + 3 * 18 + 8, 18 + 18 + 8); c.takeScreenshot("menu-leap-hover"); click("real head", 12);
            mouse(20, 70); click("card, setting off");
            mouse(8 + 8, 18 + 8); click("blank glass");
            mouse(20, 150); click("hidden inventory");
            c.runOnClient(mc -> Features.LEAP_HELPER.clickCards.set(true));
            mouse(20, 70); c.takeScreenshot("menu-leap-card"); click("card, setting on", 11);
            mouse(20, 125); click("dead card");
            scale(3); mouse(150, 75); c.takeScreenshot("menu-leap-big"); click("card at scale 3", 12); scale(2);
            c.runOnClient(mc -> Features.LEAP_HELPER.fancy.set(false)); c.waitTicks(2); c.runOnClient(mc -> mc.player.closeContainer()); c.waitTicks(5);
            open(w, "Spirit Leap", 4, leap); click("fancy off, inventory slot is the game's"); 
            var pf = new HashMap<Integer, ItemStack>();
            String[] d = {"Dungeon: Master Mode The Catacombs", "Floor: Floor VII", "", "Note: fast runs, 45+ only please", "", "Members:"};
            String[] e = {"Dungeon: The Catacombs", "Floor: Floor V", "", "Members:"};
            pf.put(10, item(Items.PLAYER_HEAD, "Archie's Party", cat(d, " Archie: Archer (47)", " Hilda: Healer (45)", " Tony: Tank (50)", " Empty", " Empty", "", "Dungeon Level Required: 40", "Class Level Required: 45", "", "Click to join!")));
            pf.put(11, item(Items.PLAYER_HEAD, "Merlin's Party", cat(d, " Merlin: Mage (50)", " Bert: Berserk (44)", " Empty", " Empty", " Empty", "", "Click to join!")));
            pf.put(12, item(Items.PLAYER_HEAD, "Griefer99's Party", cat(e, " Griefer99: Berserk (20)", " Empty", " Empty", " Empty", " Empty", "", "Click to join!")));
            pf.put(13, item(Items.PLAYER_HEAD, "Pro's Party", cat(d, " Pro: Tank (50)", " Empty", " Empty", " Empty", " Empty", "", "Requires Catacombs Level 50!")));
            pf.put(45, item(Items.NETHER_STAR, "Start a Queue", "Find a party!")); pf.put(46, item(Items.EMERALD, "Refresh", "Click to refresh!")); pf.put(49, item(Items.BARRIER, "Close")); pf.put(50, item(Items.HOPPER, "Search Settings", "Click to change!")); pf.put(53, item(Items.ARROW, "Next Page"));
            c.runOnClient(mc -> mc.player.closeContainer()); c.waitTicks(5);
            open(w, "Party Finder", 6, pf);
            mouse(8 + 18 + 8, 18 + 18 + 8); c.takeScreenshot("menu-pf-free"); click("group", 10);
            mouse(8 + 54 + 8, 18 + 18 + 8); c.takeScreenshot("menu-pf-avoid");
            mouse(8 + 18 + 8, 18 + 90 + 8); c.takeScreenshot("menu-pf-button"); click("refresh", 46); scale(3); mouse(8 + 18 + 8, 18 + 18 + 8); c.takeScreenshot("menu-pf-big"); scale(2);
            mouse(20, 150); click("hidden inventory pf");
            if (!bad.isEmpty()) throw new AssertionError(bad);
        }
    }
    static String[] cat(String[] a, String... b) { var l = new ArrayList<>(List.of(a)); l.addAll(List.of(b)); return l.toArray(new String[0]); }
}

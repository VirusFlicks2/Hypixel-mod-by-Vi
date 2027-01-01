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
    void is(String what, String want) {
        String got = c.computeOnClient(mc -> { var f = Features.PARTY_FINDER; var t = List.of("Mage", "Berserk"); return f.mine() + "|" + f.fit(t) + "|" + f.fitText(t); });
        if (want.endsWith("|MINE") && want.startsWith("|")) want += "|";
        System.out.println("MENUCHECK " + what + " " + got); if (!got.equals(want)) bad.append("\n" + what + " " + got);
    }
    void scale(int s) { c.runOnClient(mc -> { mc.options.guiScale().set(s); mc.resizeGui(); }); c.waitTicks(5); }
    @Override public void runTest(ClientGameTestContext c) {
        this.c = c;
        try (var w = c.worldBuilder().create()) {
            w.getServer().runCommand("time set noon"); w.getServer().runCommand("give @a diamond_sword"); c.waitTicks(60);
            c.runOnClient(mc -> {
                Features.LEAP_HELPER.setEnabled(true); Features.PARTY_FINDER.setEnabled(true); Features.PARTY_FINDER.addAvoid("Griefer99", "left early");
                try {
                    var k = DungeonRun.Member.class.getDeclaredConstructor(String.class); k.setAccessible(true);
                    String[][] who = {{"Archie", "Archer", "XL"}, {"Bert_The_Berserk", "Berserk", "XXXVIII"}, {"Hilda", "Healer", "XLII"}, {"Tony", "Tank", "L"}};
                    for (String[] q : who) { var m = k.newInstance(q[0]); m.cls = q[1]; m.level = q[2]; m.dead = q[0].equals("Hilda"); DungeonRun.party.put(q[0], m); }
                } catch (Exception e) { throw new RuntimeException(e); }
            });
            c.runOnClient(mc -> mc.getWindow().setWindowed(1280, 720)); c.waitTicks(10); scale(2);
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
            c.waitTicks(5); is("unknown", "|MINE");
            w.getServer().runCommand("tellraw @a \"You have selected the Mage Dungeon Class!\""); c.waitTicks(10); is("selected", "Mage|NONE|Mage is taken");
            mouse(8 + 36 + 8, 18 + 18 + 8); c.takeScreenshot("menu-one-class");
            c.runOnClient(mc -> { for (var x : Features.PARTY_FINDER.settings()) if (x instanceof vi.modid.core.Setting.Bool t && (x.id().equals("play_tank") || x.id().equals("play_berserk") || x.id().equals("play_mage"))) t.set(true); });
            is("others", "Mage|OTHER|Mage is taken, but you can play Tank"); c.waitTicks(5); c.takeScreenshot("menu-other-class");
            String me = c.computeOnClient(mc -> mc.player.getName().getString());
            w.getServer().runCommand("tellraw @a \"Party Finder > Somebody joined the dungeon group! (Healer Level 20)\""); c.waitTicks(5); is("other joins", "Mage|OTHER|Mage is taken, but you can play Tank");
            w.getServer().runCommand("tellraw @a \"Party Finder > " + me + " joined the dungeon group! (Berserk Level 32)\""); c.waitTicks(5); is("I join", "Berserk|OTHER|Berserk is taken, but you can play Tank");
            c.runOnClient(mc -> Features.PARTY_FINDER.myClass.set("Healer")); is("by hand", "Healer|MINE|Healer is free");
            c.runOnClient(mc -> { try { var m = vi.modid.dungeons.PartyFinderFeature.class.getDeclaredMethod("loadClass"); m.setAccessible(true); Features.PARTY_FINDER.myClass.set("Selected"); m.invoke(Features.PARTY_FINDER); } catch (Exception ex) { throw new RuntimeException(ex); } });
            is("saved", "Berserk|OTHER|Berserk is taken, but you can play Tank");
            if (!bad.isEmpty()) throw new AssertionError(bad);
        }
    }
    static String[] cat(String[] a, String... b) { var l = new ArrayList<>(List.of(a)); l.addAll(List.of(b)); return l.toArray(new String[0]); }
}

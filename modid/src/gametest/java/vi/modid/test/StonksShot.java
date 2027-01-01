package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import vi.modid.client.StonksReminderClient;
import vi.modid.client.gui.SkyHubScreen;
import vi.modid.core.*;
import vi.modid.diana.SkyBlockTime;
import vi.modid.skyblock.SkyBlockLocation;
import vi.modid.stonks.*;
import java.util.*;
public class StonksShot implements FabricClientGameTest {
    static final Class<?> K = StonksReminderClient.class;
    static Object get(Class<?> k, String f) { try { var x = k.getDeclaredField(f); x.setAccessible(true); return x.get(null); } catch (Exception e) { throw new RuntimeException(e); } }
    static void set(Class<?> k, String f, Object v) { try { var x = k.getDeclaredField(f); x.setAccessible(true); x.set(null, v); } catch (Exception e) { throw new RuntimeException(e); } }
    StringBuilder bad = new StringBuilder(); ClientGameTestContext c; TestSingleplayerContext w;
    void is(String what, Object got, Object want) { boolean ok = String.valueOf(want).equals(String.valueOf(got)); System.out.println("STONKCHECK " + (ok ? "ok " : "FAIL ") + what + ": " + got + (ok ? "" : " not " + want)); if (!ok) bad.append("\n" + what); }
    static StonksRound.Saved saved() { return (StonksRound.Saved) get(K, "saved"); }
    static long now() { return System.currentTimeMillis() + (Long) get(K, "clockShift"); }
    void stay(int n, String island) { for (int i = 0; i < n; i++) { c.runOnClient(mc -> { set(SkyBlockLocation.class, "ticks", 0); set(SkyBlockLocation.class, "island", island); }); c.waitTick(); } }
    void say(String t) { w.getServer().runCommand("tellraw @a \"" + t + "\""); c.waitTicks(4); }
    /** Moves the clock to this many minutes before the end of an auction, and forgets what was done in it. */
    void before(double min, boolean fresh) { c.runOnClient(mc -> {
        if (fresh) { saved().bids.clear(); saved().menuEnd = 0; }
        long end = StonksRound.end(saved(), now()); set(K, "clockShift", end - (long) (min * 60_000) - System.currentTimeMillis()); set(K, "arrivedAt", now() - 60_000); set(K, "busyAt", 0L); }); }
    int reminded() { return c.computeOnClient(mc -> { var b = saved().bids.get(saved().lastProfile); return b == null ? 0 : b.reminded; }); }
    int left() { return c.computeOnClient(mc -> (Integer) get(K, "urgentLeft")); }
    void line(int i, String t) { w.getServer().runCommand("team modify l" + i + " prefix \"" + t + "\""); c.waitTicks(2); }
    static StonksRound.Bid in20() { var b = new StonksRound.Bid(); b.round = 20 * 60_000; return b; }
    long coins() { return c.computeOnClient(mc -> StonksRound.bid(saved(), saved().lastProfile, now()).coins); }
    String alerts() { return c.computeOnClient(mc -> String.valueOf(get(vi.modid.alerts.Alerts.class, "LINES"))); }
    void menu(String bid, String ends) {
        w.getServer().runCommand("setblock 0 -60 2 air"); 
        w.getServer().runCommand("setblock 0 -60 2 chest{CustomName:\"Stonks Auction\",Items:[{Slot:13b,id:\"minecraft:paper\",count:1,components:{\"minecraft:custom_name\":\"Stonks Auction\",\"minecraft:lore\":[\"Top bidders win.\",\"   Minimum Bid: 2,000,000 Coins\",\"Your current bid: " + bid + "\",\"Auction ends in " + ends + "\"]}}]}"); c.waitTicks(3);
        w.getServer().runOnServer(s -> s.getPlayerList().getPlayers().get(0).openMenu((net.minecraft.world.MenuProvider) s.overworld().getBlockEntity(new net.minecraft.core.BlockPos(0, -60, 2)))); stay(25, "Hub");
        c.runOnClient(mc -> mc.player.closeContainer()); stay(5, "Hub");
    }
    @Override public void runTest(ClientGameTestContext ctx) {
        c = ctx;
        // round ends, from the real calendar: the menu said 2027-01-01 00:55 UTC; the term ends 2027-01-06 03:15 UTC
        c.runOnClient(mc -> {
            var s = new StonksRound.Saved();
            is("first round", StonksRound.end(s, 1798763178000L), 1798764900000L); is("second round", StonksRound.end(s, 1798764900000L), 1798764900000L + 37_200_000L);
            is("last round ends with term", StonksRound.end(s, 1799205300000L - 60_000), 1799205300000L);
            is("due join late", StonksRound.due(in20(), 0, 3600_000, 1800_000), 2);
            is("due off", StonksRound.due(in20(), 0, 0, 0), 0);
            is("due first only", StonksRound.due(in20(), 0, 3600_000, 0), 1);
            is("left", StonksRound.left(3_599_000) + "," + StonksRound.left(1_800_000) + "," + StonksRound.left(3_900_000) + "," + StonksRound.left(10), "1 hour,30 minutes,1 hour 5 minutes,1 minute");
        });
        try (var world = c.worldBuilder().create()) {
            w = world;
            c.runOnClient(mc -> { mc.options.guiScale().set(2); Features.STONKS_REMINDER.debug.set(true); is("on from the start", Features.STONKS_REMINDER.isEnabled(), true); });
            w.getServer().runCommand("time set noon"); say("Profile ID: d04512ba-75b1-4311-b215-7268b7cb1de9");
            // the real lookup, against Hypixel
            before(300, true); stay(40, "Hub"); c.waitTicks(100); stay(20, "Hub");
            c.runOnClient(mc -> System.out.println("STONKCHECK real lookup: perk=" + saved().perk + " term=" + saved().term + " now term=" + SkyBlockTime.electionYear(now())));
            is("real lookup says active", c.computeOnClient(mc -> StonksRound.running(saved(), now())), true);
            c.runOnClient(mc -> { saved().perk = true; saved().term = SkyBlockTime.electionYear(now()); });
            stay(40, "Hub"); is("nothing 5 h before", reminded(), 0);
            before(59.9, false); stay(25, "Hub"); is("first reminder", reminded(), 1); is("flashing text", alerts().contains("NO STONKS BID! Ends in 1 hour"), true); c.takeScreenshot("stonks-a-nobid");
            say("Someone: Successfully placed your Stonk bid of 9,000,000 Coins!"); is("player chat ignored", coins(), 0);
            say("Successfully placed your Stonk bid of 2,000,000 Coins!"); say("Successfully increased your Stonk bid by 1,000,000 Coins!"); is("bid from chat", coins(), 3000000);
            is("flash stops on bid", c.computeOnClient(mc -> get(K, "urgentLeft")), 0);
            c.waitTicks(90); before(29.9, false); stay(40, "Catacombs"); is("has bid: waits in a dungeon", reminded(), 1);
            stay(40, "Hub"); is("not at once after it", reminded(), 1); stay(90, "Hub"); is("second reminder", reminded(), 2); is("calm text", alerts().contains("Stonks Auction ends in 30 minutes") && !alerts().contains("NO STONKS"), true); c.takeScreenshot("stonks-b-bid");
            before(-0.5, false); stay(40, "Hub"); is("next auction starts without a bid", coins() + "/" + reminded(), "0/0");
            // no bid: nothing loud in a run or a boss fight
            for (String place : new String[]{"Catacombs", "Kuudra's Hollow"}) {
                before(25, true); c.waitTicks(80); stay(60, place); is(place + " holds", reminded() + "/" + left() + "/" + alerts().contains("NO STONKS"), "0/0/false");
                if (place.startsWith("C")) c.takeScreenshot("stonks-d-held");
                stay(130, "Hub"); is(place + " then rings", reminded() + "/" + (left() > 0), "2/true"); c.runOnClient(mc -> set(K, "urgentLeft", 0));
            }
            w.getServer().runCommand("scoreboard objectives add sb dummy \"SKYBLOCK\""); w.getServer().runCommand("scoreboard objectives setdisplay sidebar sb");
            for (int i = 0; i < 3; i++) { w.getServer().runCommand("team add l" + i); w.getServer().runCommand("team join l" + i + " \u00a7" + i); w.getServer().runCommand("scoreboard players set \u00a7" + i + " sb " + (9 - i)); }
            line(0, "Slayer Quest"); line(1, "Voidgloom Seraph IV"); line(2, "(1,200/2,000) Combat XP");
            for (boolean timer : new boolean[]{true, false}) {
                c.runOnClient(mc -> Features.SLAYER_TIMER.setEnabled(timer)); String t = " (boss timer " + timer + ")";
                before(25, true); c.waitTicks(80); stay(25, "Hub"); is("quest without a boss rings" + t, left() > 200, true);
                line(2, "Slay the boss!"); stay(25, "Hub"); is("boss spawn stops it" + t, reminded() + "/" + left(), "1/0");
                stay(130, "Hub"); is("quiet all fight" + t, reminded() + "/" + left(), "1/0");
                say("NICE! SLAYER BOSS SLAIN!"); line(2, "(0/2,000) Combat XP"); stay(140, "Hub"); is("rings after the kill" + t, reminded() + "/" + (left() > 0), "2/true");
                if (timer) { stay(140, "Hub"); line(2, "Slay the boss!"); stay(25, "Hub"); is("stopped late: not again", reminded() + "/" + left(), "2/0"); line(2, "(0/2,000) Combat XP"); say("NICE! SLAYER BOSS SLAIN!"); stay(220, "Hub"); }
            }
            before(25, true); stay(25, "Hub"); is("one only", reminded(), 2);
            menu("5,000,000 Coins", "24m 12s"); is("bid from menu", coins(), 5000000); is("menu stops flash", c.computeOnClient(mc -> get(K, "urgentLeft")), 0);
            before(300, true); menu("None", "2h 30m"); is("menu time wins", c.computeOnClient(mc -> Math.abs(StonksRound.end(saved(), now()) - now() - 150 * 60_000L) < 20_000), true); is("menu none", coins(), 0);
            c.runOnClient(mc -> { saved().bids.clear(); saved().menuEnd = 0; saved().perk = false; }); before(29, true); stay(40, "Hub"); is("silent without the perk", reminded(), 0);
            c.waitTicks(80); c.runOnClient(mc -> StonksReminderClient.preview()); c.waitTicks(15); is("preview", alerts().contains("NO STONKS BID! Ends in 30 minutes"), true); c.waitTicks(200);
            c.runOnClient(mc -> { set(SkyHubScreen.class, "selCategory", Category.EVENTS); set(SkyHubScreen.class, "query", "stonks auction"); @SuppressWarnings("unchecked") Set<String> x = (Set<String>) get(SkyHubScreen.class, "expanded"); x.add("stonks_reminder"); });
            c.setScreen(SkyHubScreen::new); c.waitTicks(5); c.takeScreenshot("stonks-c-menu"); c.setScreen(() -> null);
            is("saved file", vi.modid.core.SafeFiles.readJson(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("skyhub_stonks.json"), new com.google.gson.Gson(), StonksRound.Saved.class, org.slf4j.LoggerFactory.getLogger("t")) != null, true);
        }
        if (!bad.isEmpty()) throw new RuntimeException(bad.toString());
    }
}

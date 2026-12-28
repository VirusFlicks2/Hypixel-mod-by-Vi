package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import vi.modid.core.*;
import java.util.function.Consumer;
public class SlayerShot implements FabricClientGameTest {
    Consumer<String> cmd; ClientGameTestContext c;
    void line(int i, String text) { cmd.accept("team modify l" + i + " prefix \"" + text + "\""); }
    void quest(String boss, String status) { line(1, boss); line(2, status); c.waitTicks(45); }
    void chat(String s) { cmd.accept("tellraw @a \"" + s + "\""); c.waitTicks(3); }
    void check(String what) {
        String s = c.computeOnClient(mc -> {
            var out = new StringBuilder();
            for (String b : new String[]{"Revenant Horror IV", "Voidgloom Seraph III"}) { var x = Features.SLAYER_TIMER.session(b); out.append(b + " kills=" + x.kills + " ms=" + x.activeMs + " last=" + x.lastKillMs + "; "); }
            double[] sum = Features.SLAYER_LOOT.summary("Session");
            return out + " all ms=" + sum[1];
        });
        System.out.println("SLAYCHECK " + what + ": " + s);
    }
    void shot(String n) { c.takeScreenshot("slayer-" + n); }
    @Override public void runTest(ClientGameTestContext ctx) {
        c = ctx;
        try (var w = c.worldBuilder().create()) {
            cmd = s -> w.getServer().runCommand(s);
            c.runOnClient(mc -> { mc.options.guiScale().set(2); Features.SLAYER_LOOT.setEnabled(true); Features.SLAYER_TIMER.setEnabled(true); });
            cmd.accept("time set noon");
            cmd.accept("scoreboard objectives add sb dummy \"SKYBLOCK\"");
            cmd.accept("scoreboard objectives setdisplay sidebar sb");
            for (int i = 0; i < 3; i++) { cmd.accept("team add l" + i); cmd.accept("team join l" + i + " §" + i); cmd.accept("scoreboard players set §" + i + " sb " + (9 - i)); }
            line(0, "Slayer Quest");
            quest("Revenant Horror IV", "(10/2,400) Combat XP"); quest("Revenant Horror IV", "(900/2,400) Combat XP");
            quest("Revenant Horror IV", "Slay the boss!");
            chat("RARE DROP! (2x Foul Flesh) (+208% ✯ Magic Find)");
            chat("NICE! SLAYER BOSS SLAIN!"); chat("SLAYER QUEST COMPLETE!");
            chat("RARE DROP! (Revenant Catalyst) (+208% ✯ Magic Find)");
            line(2, "Boss slain!"); c.waitTicks(30); check("after revenant"); shot("1-revenant");
            // new slayer within ten seconds, one late drop of the old boss
            chat("SLAYER QUEST STARTED!");
            quest("Voidgloom Seraph III", "(5/4,800) Combat XP");
            chat("RARE DROP! (3x Undead Catalyst) (+208% ✯ Magic Find)");
            check("voidgloom started"); shot("2-voidgloom-new");
            quest("Voidgloom Seraph III", "(2,000/4,800) Combat XP"); quest("Voidgloom Seraph III", "Slay the boss!");
            chat("NICE! SLAYER BOSS SLAIN!"); chat("RARE DROP! (24x Null Sphere) (+208% ✯ Magic Find)");
            c.waitTicks(30); check("after voidgloom"); shot("3-voidgloom");
            c.runOnClient(mc -> { Features.SLAYER_LOOT.shown.fromJson(new com.google.gson.JsonPrimitive("All Slayers")); }); c.waitTicks(5); shot("4-all");
            c.runOnClient(mc -> { Features.SLAYER_LOOT.shown.fromJson(new com.google.gson.JsonPrimitive("Auto")); });
            quest("Revenant Horror IV", "(10/2,400) Combat XP"); check("back to revenant"); shot("5-revenant-again");
            cmd.accept("save-all");
        }
        try (var s = java.nio.file.Files.walk(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir())) {
            for (var p : s.filter(x -> x.toString().contains("slayer_periods")).toList()) System.out.println("SLAYCHECK file " + p + " " + java.nio.file.Files.readString(p));
        } catch (java.io.IOException e) { throw new RuntimeException(e); }
    }
}

package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import vi.modid.core.*;
import java.util.function.Consumer;
public class HelperShot implements FabricClientGameTest {
    Consumer<String> cmd; ClientGameTestContext c; String me; StringBuilder bad = new StringBuilder();
    void tag(String id, double x, double y, double z, String text) {
        cmd.accept("summon armor_stand " + x + " " + y + " " + z + " {Tags:[\"" + id + "\",\"all\"],Marker:1b,Invisible:1b,NoGravity:1b,CustomNameVisible:1b,CustomName:\"" + text + "\"}");
    }
    void name(String id, String text) { cmd.accept("data modify entity @e[tag=" + id + ",limit=1] CustomName set value \"" + text + "\""); c.waitTicks(6); }
    void boss(String mob, String text) {
        cmd.accept("kill @e[tag=all]"); c.waitTicks(40);
        cmd.accept("summon " + mob + " 0.5 -60 6.5 {Tags:[\"all\",\"body\"],NoAI:1b,Silent:1b,PersistenceRequired:1b,Invulnerable:1b}");
        tag("boss", 0.5, -57.4, 6.5, text); tag("own", 0.5, -57.7, 6.5, "Spawned by: " + me); c.waitTicks(10);
    }
    String state() {
        return c.computeOnClient(mc -> {
            try {
                var k = Class.forName("vi.modid.client.SlayerHelperClient"); var o = new StringBuilder();
                for (String f : new String[]{"type", "tier", "hp", "maxHp", "rows", "marks"}) { var x = k.getDeclaredField(f); x.setAccessible(true); o.append(f + "=" + x.get(null) + " "); }
                var a = Class.forName("vi.modid.alerts.Alerts").getDeclaredField("LINES"); a.setAccessible(true); return o + "alerts=" + a.get(null);
            } catch (Exception e) { throw new RuntimeException(e); }
        });
    }
    void want(String what, String... has) {
        String s = state(); System.out.println("HELPCHECK " + what + ": " + s);
        for (String h : has) if (h.startsWith("!") ? s.contains(h.substring(1)) : !s.contains(h)) { bad.append("\n" + what + " wrong: " + h); System.out.println("HELPBAD " + what + ": " + h); }
    }
    void carry(TestSingleplayerContext w, net.minecraft.world.level.block.state.BlockState b) {
        w.getServer().runOnServer(s -> { for (var e : s.overworld().getAllEntities()) if (e instanceof net.minecraft.world.entity.monster.Enderman m) m.setCarriedBlock(b); });
    }
    void shot(String n) { c.takeScreenshot("helper-" + n); }
    @Override public void runTest(ClientGameTestContext ctx) {
        c = ctx;
        try (var w = c.worldBuilder().create()) {
            cmd = s -> w.getServer().runCommand(s);
            me = c.computeOnClient(mc -> mc.player.getName().getString());
            c.runOnClient(mc -> { mc.options.guiScale().set(2); Features.SLAYER_HELPER.debug.set(true); });
            for (String s : new String[]{"time set noon", "gamerule spawn_mobs false", "gamerule advance_time false", "difficulty normal", "gamemode creative @a", "kill @e[type=!player]", "tp @a 0.5 -60 0.5 0 5"}) cmd.accept(s);
            c.waitTicks(60);
            // Zombie
            boss("zombie", "☠ Revenant Horror 1.5M❤"); tag("clock", .5, -57.1, 6.5, "2:18"); c.waitTicks(10);
            want("enrage", "REVENANT", "tier=4", "Enrages in", "Enrages in 5 seconds!");
            boss("zombie", "☠ Atoned Horror 10M❤"); name("boss", "☠ Atoned Horror 3.2M❤"); tag("boom", .5, -56.9, 6.5, "Boom!");
            cmd.accept("fill -1 -61 -1 1 -61 1 red_terracotta"); c.waitTicks(20);
            want("atoned", "tier=5", "Boom: get away", "TNT lands on you", "Faster TNT now"); shot("1-zombie");
            cmd.accept("fill -1 -61 -1 1 -61 1 grass_block");
            // someone else's boss
            boss("zombie", "☠ Atoned Horror 10M❤"); 
            cmd.accept("kill @e[tag=all]"); c.waitTicks(150); want("ended", "type=null");
            tag("boss", .5, -57.4, 6.5, "☠ Atoned Horror 10M❤"); tag("own", .5, -57.7, 6.5, "Spawned by: Somebody"); c.waitTicks(10); want("not mine", "type=null");
            // Spider
            boss("spider", "☠ Tarantula Broodfather 2.4M❤"); name("boss", "☠ Tarantula Broodfather 1.6M❤"); tag("egg", 2.5, -57, 6.5, "Egg Sac 6/6"); tag("egg", -1.5, -57, 6.5, "Egg Sac 6/6"); c.waitTicks(10);
            want("spider", "tier=4", "Break the 3 egg sacs", "Egg sacs left"); shot("2-spider");
            boss("spider", "☠ Primordial Broodfather 10M❤"); name("boss", "☠ Conjoined Brood 20M❤"); want("conjoined", "TARANTULA", "Second boss", "maxHp=2.0E7");
            // Enderman
            boss("enderman", "☠ Voidgloom Seraph 210M❤"); name("boss", "☠ Voidgloom Seraph 100 Hits"); want("shield", "VOIDGLOOM", "tier=4", "100 hits");
            name("boss", "☠ Voidgloom Seraph 130M❤"); cmd.accept("setblock 5 -60 9 beacon"); c.waitTicks(5);
            carry(w, net.minecraft.world.level.block.Blocks.BEACON.defaultBlockState()); c.waitTicks(10); want("carry", "Holding a glyph", "!Stand on the glyph");
            carry(w, null); cmd.accept("setblock 3 -60 5 beacon"); c.waitTicks(10); want("glyph", "Stand on the glyph", "Glyph landed"); shot("3-glyph");
            cmd.accept("setblock 3 -60 5 air"); c.waitTicks(5); want("glyph gone", "!Stand on the glyph");
            String head = "{Tags:[\"all\"],Invisible:1b,NoGravity:1b,equipment:{head:{id:\"player_head\",count:1}}";
            cmd.accept("summon armor_stand 4.5 -60 3.5 " + head + "}"); c.waitTicks(10); // somebody's pet, there before the heads
            name("boss", "☠ Voidgloom Seraph 69M❤"); want("no heads yet", "!Look at the heads");
            cmd.accept("summon armor_stand -2 -60 4 " + head + "}"); cmd.accept("summon armor_stand -3 -59.5 5 " + head + "}"); c.waitTicks(10);
            want("heads", "Look at the heads", "right=2"); shot("4-heads");
            cmd.accept("summon armor_stand 0.5 -61 6.5 {Tags:[\"all\",\"seat\"],Invisible:1b,NoGravity:1b,Marker:1b}"); cmd.accept("ride @e[tag=body,limit=1] mount @e[tag=seat,limit=1]"); c.waitTicks(10); want("beams", "Beams");
            // Blaze
            boss("blaze", "☠ Inferno Demonlord 150M❤"); tag("sh", .5, -57.1, 6.5, "AURIC ♨5 2:30"); cmd.accept("give @a iron_sword[custom_name=\"Heroic Twilight Dagger\"]"); c.waitTicks(20);
            want("blaze", "INFERNO", "tier=4", "AURIC 5", "Swap to the Firedust dagger");
            cmd.accept("clear @a"); cmd.accept("give @a iron_sword[custom_name=\"Pyrochaos Dagger\",lore=[\"Attuned: Ashen\"]]"); tag("pil", 3.5, -58, 5.5, "6s 8 hits"); c.waitTicks(10);
            want("pillar", "Right-click: dagger is on ASHEN", "Fire pillar: 8 hits"); shot("5-blaze");
            cmd.accept("kill @e[tag=boss]"); cmd.accept("kill @e[tag=own]"); cmd.accept("kill @e[tag=sh]"); cmd.accept("kill @e[tag=pil]"); c.waitTicks(25);
            tag("q", -2.5, -57.5, 6.5, "☠ Quazii 10M❤"); tag("q", -2.5, -57.2, 6.5, "IMMUNE"); tag("t", 3.5, -57.5, 6.5, "☠ Typhoeus 10M❤"); tag("t", 3.5, -57.2, 6.5, "ASHEN ♨8 2:10"); c.waitTicks(130);
            want("demons", "text=Quazii", "immune", "ASHEN 8", "Dagger is right"); shot("6-demons");
            // Vampire: the body is a player model there, so only the tag is used here
            boss("zombie", "☠ Bloodfiend 3,000❤"); name("boss", "☠ Bloodfiend 2,300❤"); tag("m", .5, -57.1, 6.5, "MANIA 12.0s"); tag("i", .5, -56.8, 6.5, "IMPEL SNEAK 1.8s"); tag("k", 3.5, -58.5, 5.5, "KILLER SPRING"); tag("cl", .5, -56.5, 6.5, "TWINCLAWS 1.2s"); c.waitTicks(10);
            want("vampire", "BLOODFIEND", "tier=5", "get on green", "SNEAK", "Killer Spring", "Twinclaws"); shot("7-vampire");
            cmd.accept("setblock 0 -61 0 lime_terracotta"); name("boss", "☠ Bloodfiend 590❤"); want("stake", "you are on green", "Steak Stake now");
            cmd.accept("tellraw @a \"NICE! SLAYER BOSS SLAIN!\""); c.waitTicks(20); want("slain", "type=null");
        }
        if (!bad.isEmpty()) throw new RuntimeException(bad.toString());
    }
}

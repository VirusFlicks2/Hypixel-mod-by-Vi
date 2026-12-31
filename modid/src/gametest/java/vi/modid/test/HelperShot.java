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
        tag("boss", 0.5, -57.4, 6.5, text); tag("own", 0.5, -57.7, 6.5, me + "'s SLAYER BOSS"); c.waitTicks(10);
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
    Object get(String k, String f) { return c.computeOnClient(mc -> { try { var x = Class.forName("vi.modid." + k).getDeclaredField(f); x.setAccessible(true); return x.get(null); } catch (Exception e) { throw new RuntimeException(e); } }); }
    void is(String what, Object got, Object want) { System.out.println("HELPCHECK " + what + ": " + got); if (!String.valueOf(want).equals(String.valueOf(got))) { bad.append("\n" + what + ": " + got + " not " + want); System.out.println("HELPBAD " + what + ": " + got + " not " + want); } }
    void line(int i, String json) { cmd.accept("team modify l" + i + " prefix " + json); }
    void say(String t) { cmd.accept("tellraw @a \"" + t + "\""); c.waitTicks(6); }
    String meter(vi.modid.slayer.SlayerType t) { return c.computeOnClient(mc -> { var m = Features.SLAYER_METER.meter(t); return m.item + "|" + m.stored + "|" + m.required + "|" + m.lastGain + "|" + m.level + "|" + m.nextLevelXp + "|" + m.maxed; }); }
    long spawnedAt() { return (Long) get("client.SlayerTimerClient", "bossSpawn"); }
    void bossTag(String id, double x, String hp, String owner) { tag(id, x, -57.4, 6.5, "[Lv655]  Voidgloom Seraph IV " + hp); tag(id, x, -57.1, 6.5, owner + "'s SLAYER BOSS"); }
    void timer() {
        c.runOnClient(mc -> { Features.SLAYER_TIMER.setEnabled(true); Features.SLAYER_TIMER.debug.set(true); });
        c.waitTicks(220); // the kill earlier in this test
        line(3, "\"14/20 Kills\""); c.waitTicks(15); is("no boss yet", spawnedAt() > 0, false);
        line(3, "\"Slay the boss!\""); c.waitTicks(10); is("sidebar spawn", spawnedAt() > 0, true); long first = spawnedAt();
        say("SLAYER BOSS! The Voidgloom Seraph IV spawned!"); is("chat after sidebar", spawnedAt() == first, true);
        bossTag("old", 2.5, "5M/210M❤", me); c.waitTicks(80);
        cmd.accept("scoreboard objectives setdisplay sidebar"); c.waitTicks(25); cmd.accept("scoreboard objectives setdisplay sidebar sb"); c.waitTicks(15); is("sidebar blink", spawnedAt() == first, true);
        // killed: old tag stays, another player's boss turns up, sidebar still says slay the boss
        say("SLAYER QUEST COMPLETE!"); say("SLAYER QUEST STARTED!"); bossTag("theirs", -2.5, "210M/210M❤", "Somebody"); c.waitTicks(25); is("old and theirs", spawnedAt() > 0, false);
        bossTag("dead", 5.5, "0/210M❤", me); c.waitTicks(10); is("dead one", spawnedAt() > 0, false);
        bossTag("next", 0.5, "100 Hits", me); c.waitTicks(10); is("next at once", spawnedAt() > 0, true); want("alert", "Voidgloom Seraph IV spawned!"); long second = spawnedAt();
        c.waitTicks(220); is("no second alert", spawnedAt() == second, true); want("no late alert", "!Voidgloom Seraph IV spawned!");
        cmd.accept("kill @e[tag=all]"); say("SLAYER QUEST COMPLETE!"); say("SLAYER QUEST STARTED!"); line(3, "\"3/20 Kills\""); c.waitTicks(60); is("between", spawnedAt() > 0, false);
        say("SLAYER BOSS! The Voidgloom Seraph IV spawned!"); is("chat spawn in the 10 s", spawnedAt() > 0, true);
        c.waitTicks(40); say("SLAYER QUEST COMPLETE!"); say("SLAYER QUEST STARTED!"); line(3, "\"5/20 Kills\"");
    }
    void extras(TestSingleplayerContext w) {
        c.runOnClient(mc -> { Features.MINI_BOSS.debug.set(true); Features.SLAYER_METER.debug.set(true); Features.EFFIGIES.debug.set(true); });
        cmd.accept("kill @e[tag=all]"); cmd.accept("clear @a"); c.waitTicks(120);
        cmd.accept("scoreboard objectives add sb dummy \"SKYBLOCK\""); cmd.accept("scoreboard objectives setdisplay sidebar sb");
        for (int i = 0; i < 4; i++) { cmd.accept("team add l" + i); cmd.accept("team join l" + i + " §" + i); cmd.accept("scoreboard players set §" + i + " sb " + (9 - i)); }
        line(0, "\"The End\""); line(1, "\"Slayer Quest\""); line(2, "\"Voidgloom Seraph IV\""); line(3, "\"(1,200/2,000) Combat XP\""); c.waitTicks(30);
        is("doing", get("client.SlayerMeterClient", "doing"), "VOIDGLOOM");
        timer(); cmd.accept("kill @e[tag=all]"); line(2, "\"Voidgloom Seraph IV\""); line(3, "\"(1,200/2,000) Combat XP\""); c.waitTicks(250);
        // two bosses side by side: the other player's is closer to you
        cmd.accept("summon enderman 0.5 -60 4.5 {Tags:[\"all\"],NoAI:1b,Silent:1b,PersistenceRequired:1b}"); tag("b1", .5, -57.4, 4.5, "[Lv420]  ☠ Voidgloom Seraph 90M/210M❤"); tag("b1", .5, -57.1, 4.5, "Somebody's SLAYER BOSS"); c.waitTicks(60); want("only theirs", "type=null");
        cmd.accept("summon enderman 2.5 -60 6.5 {Tags:[\"all\"],NoAI:1b,Silent:1b,PersistenceRequired:1b}"); tag("b2", 2.5, -57.4, 6.5, "[Lv420]  ☠ Voidgloom Seraph 200M/210M❤"); tag("b2", 2.5, -57.1, 6.5, me + "'s SLAYER BOSS"); c.waitTicks(20); want("mine of two", "VOIDGLOOM", "hp=2.0E8", "maxHp=2.1E8");
        cmd.accept("summon armor_stand 4 -59 6 {Tags:[\"all\",\"fly\"],Invisible:1b,NoGravity:1b,equipment:{head:{id:\"beacon\",count:1}}}"); c.waitTicks(8); want("flying, not seen held", "Glyph in the air"); cmd.accept("kill @e[tag=fly]");
        cmd.accept("setblock 5 -60 5 beacon"); c.waitTicks(8); want("landed, not seen held", "Stand on the glyph"); shot("d-two"); cmd.accept("setblock 5 -60 5 air"); c.waitTicks(220);
        cmd.accept("setblock 5 -60 7 beacon"); c.waitTicks(8); want("landed only", "Stand on the glyph"); cmd.accept("setblock 5 -60 7 air"); c.waitTicks(10);
        cmd.accept("setblock -1 -60 3 beacon"); c.waitTicks(8); want("their glyph", "!Stand on the glyph"); cmd.accept("setblock -1 -60 3 air");
        // the tag far above and beside the boss, a zombie closer to it, and the boss holding a beacon
        cmd.accept("summon zombie 3.5 -60 7.5 {Tags:[\"all\"],NoAI:1b,Silent:1b,PersistenceRequired:1b}"); cmd.accept("execute as @e[tag=b2] at @s run tp @s ~1.2 ~1.9 ~.8"); carry(w, net.minecraft.world.level.block.Blocks.BEACON.defaultBlockState()); c.waitTicks(10); want("far tag", "Holding a glyph"); carry(w, null);
        cmd.accept("kill @e[tag=all]"); c.waitTicks(150);
        cmd.accept("summon enderman 2.5 -60 6.5 {Tags:[\"all\"],NoAI:1b,Silent:1b,PersistenceRequired:1b}"); tag("b3", 2.5, -57.4, 6.5, "☠ Voidgloom Seraph 200M/210M❤"); c.waitTicks(60); want("no owner line", "VOIDGLOOM"); cmd.accept("kill @e[tag=all]"); c.waitTicks(200);
        say("[MVP+] Friend: a Voidcrazed Maniac spawned"); want("player chat", "!mini-boss: Voidcrazed");
        cmd.accept("summon enderman 2.5 -60 6.5 {Tags:[\"all\"],NoAI:1b,Silent:1b,PersistenceRequired:1b}"); tag("mini", 2.5, -57.0, 6.5, "Voidcrazed Maniac 12M❤");
        cmd.accept("summon enderman -1.5 -60 6.5 {Tags:[\"all\"],NoAI:1b,Silent:1b,PersistenceRequired:1b}"); tag("mini", -1.5, -57.0, 6.5, "Voidling Radical 8M❤");
        cmd.accept("summon zombie -4.5 -60 7.5 {Tags:[\"all\"],NoAI:1b,Silent:1b,PersistenceRequired:1b}"); tag("mini", -4.5, -57.9, 7.5, "Revenant Sycophant 24k❤"); c.waitTicks(10);
        say("MINIBOSS! A Voidcrazed Maniac spawned!"); want("mini big", "Strong mini-boss: Voidcrazed Maniac"); shot("a-minis");
        say("SLAYER MINI-BOSS Voidling Radical has spawned!"); want("mini", "Mini-boss: Voidling Radical");
        is("outlined", ((java.util.List<?>) get("client.MiniBossClient", "seen")).size(), 2);
        // meter
        say("  RNG Meter - 610,500 Stored XP"); say("  RNG Meter - 612,000 Stored XP"); say("  Enderman Slayer LVL 8 - Next LVL in 240,000 XP!");
        is("meter chat", meter(vi.modid.slayer.SlayerType.VOIDGLOOM), "|612000|0|1500|8|240000|false"); say("[243] [MVP+] Friend: LVL UP! ➜ Enderman Slayer LVL 5!"); is("friend level up", meter(vi.modid.slayer.SlayerType.VOIDGLOOM), "|612000|0|1500|8|240000|false"); say("   Wolf Slayer LVL 9 - LVL MAXED OUT!"); is("maxed", meter(vi.modid.slayer.SlayerType.SVEN), "|0|0|0|9|0|true");
        cmd.accept("setblock 0 -60 2 chest{CustomName:\"Enderman Slayer RNG Meter\",Items:[{Slot:13b,id:\"minecraft:experience_bottle\",count:1,components:{\"minecraft:custom_name\":\"RNG Meter\",\"minecraft:lore\":[\"Collect XP to fill it.\",\"\",\"Selected Drop\",\"Judgement Core\",\"\",\"Progress: 69.1%\",\"------ 612,000/885,000\"]}}]}"); c.waitTicks(5);
        w.getServer().runOnServer(s -> s.getPlayerList().getPlayers().get(0).openMenu((net.minecraft.world.MenuProvider) s.overworld().getBlockEntity(new net.minecraft.core.BlockPos(0, -60, 2)))); c.waitTicks(20);
        is("meter menu", meter(vi.modid.slayer.SlayerType.VOIDGLOOM), "Judgement Core|612000|885000|1500|8|240000|false");
        c.runOnClient(mc -> mc.player.closeContainer()); c.waitTicks(10); cmd.accept("setblock 0 -60 2 air"); cmd.accept("kill @e[tag=all]"); c.waitTicks(80); shot("b-meter");
        say("  RNG Meter - 884,000 Stored XP"); say("  RNG Meter - 884,500 Stored XP"); want("meter full", "Next boss fills the RNG meter!");
        say("You set your Zombie Slayer RNG Meter to drop Scythe Blade!"); is("picked", meter(vi.modid.slayer.SlayerType.REVENANT), "Scythe Blade|0|0|0|0|0|false");
        // effigies
        cmd.accept("tp @a 150.5 72 86.5 -15 -10"); c.waitTicks(60); cmd.accept("fill 146 71 85 154 71 99 stone"); cmd.accept("setblock 150 73 95 bedrock"); cmd.accept("tp @a 150.5 72 86.5 -15 -10"); c.waitTicks(60);
        c.runOnClient(mc -> { try { var k = Class.forName("vi.modid.lodestone.HypixelLocation"); var a = k.getDeclaredField("currentMap"); a.setAccessible(true); a.set(null, "The Rift"); var b = k.getDeclaredField("mapWorld"); b.setAccessible(true); b.set(null, mc.level); } catch (Exception e) { throw new RuntimeException(e); } });
        line(1, "\"\""); line(2, "\"\"");
        line(3, "[{text:\"Effigies: \",color:\"white\"},{text:\"⧯⧯\",color:\"gray\"},{text:\"⧯\",color:\"red\"},{text:\"⧯⧯⧯\",color:\"gray\"}]"); c.waitTicks(30);
        is("effigies", java.util.Arrays.toString((boolean[]) get("client.EffigyClient", "broken")), "[true, false, true, false, false, false]");
        cmd.accept("setblock 150 73 95 redstone_block"); c.waitTicks(20);
        is("effigy whole", java.util.Arrays.toString((boolean[]) get("client.EffigyClient", "broken")), "[false, false, true, false, false, false]"); is("effigy here", get("client.EffigyClient", "here"), true); shot("c-effigies");
    }
    @Override public void runTest(ClientGameTestContext ctx) {
        c = ctx;
        try (var w = c.worldBuilder().create()) {
            cmd = s -> w.getServer().runCommand(s);
            me = c.computeOnClient(mc -> mc.player.getName().getString());
            c.runOnClient(mc -> { mc.options.guiScale().set(2); Features.SLAYER_HELPER.debug.set(true); });
            for (String s : new String[]{"time set noon", "gamerule spawn_mobs false", "gamerule advance_time false", "difficulty normal", "gamemode creative @a", "kill @e[type=!player]", "tp @a 0.5 -60 0.5 0 5"}) cmd.accept(s);
            c.waitTicks(60);
            // Zombie
            boss("zombie", "☠ Revenant Horror 1.5M❤"); tag("clock", .5, -57.1, 6.5, "2 02:18"); c.waitTicks(10);
            want("enrage", "REVENANT", "tier=4", "Enrages in", "Enrages in 5 seconds!");
            boss("zombie", "☠ Atoned Horror 10M❤"); name("boss", "☠ Atoned Horror 3.2M❤"); tag("boom", .5, -56.9, 6.5, "Boom!");
            cmd.accept("fill -1 -61 -1 1 -61 1 red_terracotta"); c.waitTicks(20);
            want("atoned", "tier=5", "Boom: get away", "TNT lands on you", "Faster TNT now"); shot("1-zombie");
            cmd.accept("fill -1 -61 -1 1 -61 1 grass_block");
            // someone else's boss
            boss("zombie", "☠ Atoned Horror 10M❤"); 
            cmd.accept("kill @e[tag=all]"); c.waitTicks(150); want("ended", "type=null");
            tag("boss", .5, -57.4, 6.5, "☠ Atoned Horror 10M❤"); tag("own", .5, -57.7, 6.5, "Somebody's SLAYER BOSS"); c.waitTicks(10); want("not mine", "type=null");
            // Spider
            boss("spider", "☠ Tarantula Broodfather 2.4M❤"); name("boss", "☠ Tarantula Broodfather 1.6M❤"); tag("egg", 2.5, -57, 6.5, "Egg Sac 6/6"); tag("egg", -1.5, -57, 6.5, "Egg Sac 6/6"); c.waitTicks(10);
            want("spider", "tier=4", "Break the 3 egg sacs", "Egg sacs left"); shot("2-spider");
            boss("spider", "☠ Primordial Broodfather 10M❤"); name("boss", "☠ Conjoined Brood 20M❤"); want("conjoined", "TARANTULA", "Second boss", "maxHp=2.0E7");
            // Enderman
            cmd.accept("setblock 5 -60 9 beacon");
            boss("enderman", "[Lv420]  ☠ Voidgloom Seraph 210M/210M❤"); name("boss", "[Lv420]  ☠ Voidgloom Seraph 100 Hits"); want("shield", "VOIDGLOOM", "tier=4", "100 hits");
            name("boss", "[Lv420]  ☠ Voidgloom Seraph 130M/210M❤");
            carry(w, net.minecraft.world.level.block.Blocks.BEACON.defaultBlockState()); c.waitTicks(10); want("carry", "Holding a glyph", "throws in", "text=Glyph", "!Stand on the glyph"); shot("8-carry");
            carry(w, null); cmd.accept("summon armor_stand 2 -59 6 {Tags:[\"all\",\"fly\"],Invisible:1b,NoGravity:1b,equipment:{head:{id:\"beacon\",count:1}}}"); c.waitTicks(8); want("flying", "Glyph in the air", "text=Glyph"); shot("9-flying"); cmd.accept("kill @e[tag=fly]"); cmd.accept("setblock 3 -60 5 beacon"); c.waitTicks(10); want("glyph", "Stand on the glyph", "Glyph landed"); shot("3-glyph");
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
            extras(w);
        }
        if (!bad.isEmpty()) throw new RuntimeException(bad.toString());
    }
}

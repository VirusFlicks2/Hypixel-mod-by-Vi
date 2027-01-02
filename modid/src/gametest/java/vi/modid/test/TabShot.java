package vi.modid.test;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.multiplayer.*;
import net.minecraft.network.chat.Component;
import vi.modid.core.Features;
import vi.modid.misc.TabSections;
import java.util.*;
public class TabShot implements FabricClientGameTest {
    static final String[] NAMES = {"§8[§c528§8] §bVirusFlicks", "§8[§c566§8] §6PlayerTwo", "§8[§9293§8] §bPlayerThree", "§8[§3257§8] §bPlayerFour", "§8[§3274§8] §bPlayerFive", "§8[§e209§8] §bPlayerSix_", "§8[§3262§8] §bPlayerSeven", "§8[§e105§8] §bPlayerEight", "§8[§3261§8] §bPlayerNine", "§8[§2182§8] §bPlayerTen", "§8[§e106§8] §bPlayer11", "§8[§e90§8] §aPlayer12", "§8[§f57§8] §aPlayer13", "§8[§a134§8] §aPlayer14", "§8[§f54§8] §aPlayer15", "§8[§728§8] §aPlayer16", "§8[§734§8] §7Player17"};
    static final String I1 = "§e§lArea: §7Dungeon Hub| Server: §8mini62AH| Gems: §a14k| Fairy Souls: §d7§5/§d7| Unclaimed chests: §60||§e§lProfile: §aRaspberry| SB Level: §8[§c528§8] §b41§3/§b100 XP| Bank: §6790.1M| Interest: §e39 Minutes §6(855.8k)| Soulflow: §36,965";
    static final String I2 = "§e§lCollection:| Bonzo VI: §e336§6/§e1k| Scarf VI: §e328§6/§e1k| The Professor VI: §e804§6/§e1k| Thorn III: §e120§6/§e150| Livid IV: §e237§6/§e250| Sadan IV: §e150§6/§e250| Necron I: §e34§6/§e50||§6§lDungeons:| Catacombs 40: §a7.4%| §aMage 35: 64.5%||§d§lRNG Meter| §cCatacombs Floor I| §6Recombobulator 3000| §d2,433§5/§d6,450||§b§lEssence:";
    static final String FOOT = "\n§a§lActive Effects\n§7You have a §cGod Potion §7active! §d2 hours\n§7You have §e5 §7non-god effects.\n§7Use \"§6/effects§7\" to see them!\n§dCelestial Mason Jar I §f2d\n\n§d§lCookie Buff\n§f4 months, 15 days\n\n§6§lUpgrades\n§eLoadout Slots V §f3 Days\n\n§aRanks, Boosters & MORE! §c§lSTORE.HYPIXEL.NET";
    static Object get(Object o, String f) { try { var x = o.getClass().getDeclaredField(f); x.setAccessible(true); return x.get(o); } catch (Exception e) { throw new RuntimeException(e); } }
    static void col(List<String> out, String title, String body) { out.add(title); for (String s : body.split("\\|", -1)) out.add(s); while (out.size() % 20 != 0) out.add(""); }
    @SuppressWarnings("unchecked") static void fill(net.minecraft.client.Minecraft mc, List<String> lines) {
        var map = (Map<UUID, PlayerInfo>) get(mc.getConnection(), "playerInfoMap"); var listed = (Set<PlayerInfo>) get(mc.getConnection(), "listedPlayers");
        listed.clear();
        for (int i = 0; i < lines.size(); i++) { var id = new UUID(7, i * 7919L); var p = new PlayerInfo(new com.mojang.authlib.GameProfile(id, "e" + i), false);
            p.setTabListDisplayName(Component.literal(lines.get(i))); p.setTabListOrder(1000 - i); map.put(id, p); listed.add(p); }
        mc.gui.hud.getTabList().setHeader(Component.literal("§bYou are playing on §e§lMC.HYPIXEL.NET")); mc.gui.hud.getTabList().setFooter(Component.literal(FOOT));
        List<String> raw = new ArrayList<>(); for (String s : lines) raw.add(s.replaceAll("§.", ""));
        for (var b : TabSections.blocks(raw)) System.out.println("TABCHECK " + b.people + " " + b.cutOff + " " + b.lines.stream().map(raw::get).toList());
    }
    @Override public void runTest(ClientGameTestContext c) {
        try (var w = c.worldBuilder().create()) {
            w.getServer().runCommand("time set noon"); c.waitTicks(40);
            System.out.println("TABCHECK default on " + Features.COMPACT_TAB.isEnabled());
            List<String> hub = new ArrayList<>(); col(hub, "       §a§lPlayers §f(17)", String.join("|", NAMES)); col(hub, "       §a§lPlayers §f(17)", ""); col(hub, "            §3§lInfo", I1); col(hub, "            §3§lInfo", I2);
            // full lobby, no blank lines between sections, one section carried over to the next column
            List<String> full = new ArrayList<>(); List<String> many = new ArrayList<>(); for (int i = 0; i < 38; i++) many.add(NAMES[i % 17]);
            col(full, "       §a§lPlayers §f(38)", String.join("|", many.subList(0, 19))); col(full, "       §a§lPlayers §f(38)", String.join("|", many.subList(19, 38)));
            List<String> info = new ArrayList<>(Arrays.asList((I1 + "|" + I2).replace("||", "|").split("\\|")));
            col(full, "            §3§lInfo", String.join("|", info.subList(0, 19))); col(full, "            §3§lInfo", String.join("|", info.subList(19, info.size())) + "| Wither: §d1,204| Undead: §d8,812");
            c.getInput().holdKey(o -> o.keyPlayerList);
            for (int gs : new int[]{1, 2}) for (var e : Map.of("hub", hub, "full", full).entrySet()) for (boolean on : new boolean[]{false, true}) {
                if (gs == 1 && !on) continue;
                c.runOnClient(mc -> { mc.options.guiScale().set(gs); mc.resizeGui(); Features.COMPACT_TAB.setEnabled(on); fill(mc, e.getValue()); });
                c.waitTicks(5); c.takeScreenshot("tab-" + e.getKey() + gs + (on ? "-new" : "-old"));
            }
            List<String> dun = new ArrayList<>(); StringBuilder party = new StringBuilder();
            for (int i = 0; i < 5; i++) party.append(i > 0 ? "|" : "").append(NAMES[i]).append(" §f(§dMage XL§f)| Ultimate: §aReady| Revive Stones: §c0|");
            col(dun, "        §b§lParty §f(5)", party.toString()); col(dun, "      §a§lPlayer Stats", "§e§lSkills: §aCombat 60: §cMAX| Speed: §f400| Strength: §c900");
            col(dun, "      §6§lDungeon Stats", "§e§lDungeon: §7Catacombs| Opened Rooms: §54| Completed Rooms: §d3| Secrets Found: §b12.5%| Time: §603m 12s||§b§lPuzzles: §f(1)| Water Board: §7[✦]"); col(dun, "       §3§lAccount Info", "§e§lProfile: §aRaspberry| Bank: §6790.1M");
            for (boolean people : new boolean[]{true, false}) { c.runOnClient(mc -> { Features.COMPACT_TAB.players.set(people); fill(mc, people ? dun : hub); }); c.waitTicks(5); c.takeScreenshot("tab-" + (people ? "dungeon" : "noplayers")); }
            c.runOnClient(mc -> { List<String> lobby = new ArrayList<>(); for (int i = 0; i < 30; i++) lobby.add("§aLobby" + i); fill(mc, lobby); });
            c.waitTicks(5); c.takeScreenshot("tab-lobby");
        }
    }
}

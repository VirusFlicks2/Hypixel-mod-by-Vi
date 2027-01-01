/*
 * Names, colours, ceiling block and the 340 ticks from Odin (github.com/odtheking/Odin), LividSolver.kt, BSD 3-Clause.
 * Changed for Mod by Vi: rewritten without Minecraft types, and red only counts once the darkness is over.
 */
package vi.modid.dungeons;

import java.util.Map;

/** Which Livid is the real one, from the colour of the wool in the ceiling of the floor 5 boss room. Plain Java. */
public final class LividLogic {
    /** Ticks from Livid's welcome until it can be hurt. */
    public static final int SAFE_TICKS = 340;
    /** The wool is red before the fight too, so red only counts this long after you were blinded. */
    static final int SETTLE_TICKS = 40;
    private static final String WELCOME = "[BOSS] Livid: Welcome, you've arrived right on time";

    public record Livid(String name, String colour, int argb) {
        /** What the game calls the copy of this colour. */
        public String entity() { return name + " Livid"; }
    }

    private static final Map<String, Livid> BY_WOOL = Map.of(
            "white_wool", new Livid("Vendetta", "white", 0xFFFFFFFF),
            "magenta_wool", new Livid("Crossed", "pink", 0xFFFF55FF),
            "yellow_wool", new Livid("Arcade", "yellow", 0xFFFFFF55),
            "lime_wool", new Livid("Smile", "light green", 0xFF55FF55),
            "gray_wool", new Livid("Doctor", "gray", 0xFFAAAAAA),
            "purple_wool", new Livid("Purple", "purple", 0xFFAA00AA),
            "blue_wool", new Livid("Scream", "blue", 0xFF5555FF),
            "green_wool", new Livid("Frog", "dark green", 0xFF00AA00),
            "red_wool", new Livid("Hockey", "red", 0xFFFF5555));

    private long welcome = -1, blinded = -1, firstSeen = -1;
    private Livid real;

    public static boolean isWool(String block) { return BY_WOOL.containsKey(block); }
    public static boolean isLivid(String entityName) { return entityName.endsWith(" Livid"); }

    public void chat(String line, long now) { if (line.startsWith(WELCOME)) welcome = now; }

    /** Once a tick while Livids are around. wool is the block id in the ceiling, "" if it can't be read. Returns true if the real one changed. */
    public boolean update(long now, boolean blind, String wool) {
        if (firstSeen < 0) firstSeen = now;
        if (blind && blinded < 0) blinded = now;
        Livid l = BY_WOOL.get(wool);
        if (l == null || l.equals(real)) return false;
        if (real == null && l.name().equals("Hockey") && !settled(now)) return false;
        real = l;
        return true;
    }

    private boolean settled(long now) {
        return blinded >= 0 && now - blinded >= SETTLE_TICKS || now - (welcome >= 0 ? welcome : firstSeen) >= SAFE_TICKS;
    }

    /** The real one, or null while it can't be known yet. */
    public Livid real() { return real; }

    /** Ticks until Livid can be hurt, 0 if it already can or the start was missed. */
    public long safeFor(long now) { return welcome < 0 ? 0 : Math.max(0, welcome + SAFE_TICKS - now); }
}

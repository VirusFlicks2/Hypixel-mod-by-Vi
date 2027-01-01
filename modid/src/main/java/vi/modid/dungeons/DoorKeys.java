package vi.modid.dungeons;

import java.util.regex.Pattern;

/** The Wither and Blood keys your party holds, counted from chat. Plain Java. */
public final class DoorKeys {
    private static final String WHO = "^(?:\\[[^]]+] )?\\w{1,16} ";
    private static final Pattern WITHER_BY = Pattern.compile(WHO + "has obtained Wither Key!?$");
    private static final Pattern BLOOD_BY = Pattern.compile(WHO + "has obtained Blood Key!?$");
    private static final Pattern WITHER_ANY = Pattern.compile("^A Wither Key was picked up!?$");
    private static final Pattern BLOOD_ANY = Pattern.compile("^A Blood Key was picked up!?$");
    private static final Pattern WITHER_OPEN = Pattern.compile(WHO + "opened a WITHER door!?$");
    private static final Pattern BLOOD_OPEN = Pattern.compile("^The BLOOD DOOR has been opened!?$");
    /** If one key is announced by both lines, the second comes within this many ms. */
    private static final long SAME_KEY = 1500;

    private int wither;
    private boolean blood;
    private long namedAt = Long.MIN_VALUE / 2;

    /** Returns true if the line was about a key or a door. */
    public boolean chat(String line, long now) {
        if (WITHER_BY.matcher(line).matches()) { wither++; namedAt = now; }
        else if (WITHER_ANY.matcher(line).matches()) { if (now - namedAt > SAME_KEY) wither++; }
        else if (WITHER_OPEN.matcher(line).matches()) wither = Math.max(0, wither - 1);
        else if (BLOOD_BY.matcher(line).matches() || BLOOD_ANY.matcher(line).matches()) blood = true;
        else if (BLOOD_OPEN.matcher(line).matches()) blood = false;
        else return false;
        return true;
    }

    public int wither() { return wither; }
    public boolean blood() { return blood; }
}

/*
 * Chat lines, times, distances and head skins from Odin (github.com/odtheking/Odin), BloodCamp.kt, BSD 3-Clause.
 * Changed for Mod by Vi: rewritten without Minecraft types.
 */
package vi.modid.dungeons;

import java.util.Set;

/** The blood room: when the Watcher starts to move, and where and when each flying head turns into a mob. Plain Java. */
public final class BloodLogic {
    private static final String WATCHER = "[BOSS] The Watcher: ";
    /** What it says when you come in. */
    private static final Set<String> GREETINGS = Set.of(
            "Congratulations, you made it through the Entrance.", "Ah, you've finally arrived.", "Ah, we meet again...",
            "So you made it this far... interesting.", "You've managed to scratch and claw your way here, eh?",
            "I'm starting to get tired of seeing you around here...", "Oh.. hello?",
            "Things feel a little more roomy now, eh?", "Ah, we meet again. As I foresaw...");
    private static final String SECOND_WAVE = "Let's see how you can handle this.";

    /** The first heads fly further and slower than the rest. */
    private static final double FIRST_BLOCKS = 16.1, LATER_BLOCKS = 11.9;
    private static final int FIRST_TICKS = 78, LATER_TICKS = 38;
    private static final double MOVED = 0.05;

    private static final Set<String> WATCHER_SKINS = Set.of(
            "5662b6fb4b8b586dc4cdf803b0444d9b41d245cdf668dab38fa6c064afe8e461",
            "2739d7f4e66a7db2ea6cd414e4c4ba41df7a92455c9fc42caab014665c367ad5",
            "bf6e1e7ed36586c2d98057002bc1adc981e2889f7bd7b5b3852bc55cc7802204",
            "4cec40008e1c31c1984f4d650abb3410f2037119fd624afc953563b73515a077",
            "b37dd18b5983a767e556dc64424af4b9abdb75d4c9e8b097818afbc431bf0e09",
            "f5f0d78fe38d1d7f75f08cdcf2a1855d6da0337e114a3c63e3bf3c618bc732b0",
            "51967db5e3199916252021903cf4e9952ef7cec220faaca1ba79bafe5938bd80",
            "9fd61e8055f6ee97ab5b6196a8d7ec98078ac37e00376157b6b520eaaa2f93af",
            "e5c1dc47a04ce57001a8b726f018cdef40b7ea9d7bd6d835ca495a0ef169f893");
    private static final Set<String> MOB_SKINS = Set.of(
            "5a79860aca799407c0faa10b1bbcf42998fad4ebcf31d7a214180826b4ac94e1",
            "4774871190c878c9a2c4496c1e10257c6c4ea13807d72c15d7ac6ab3a7a9a8dc",
            "f4624a9a8c69ca204504abb043d47456cd9b09749a36357462303f276a229d4",
            "c919e5b8d56f062a21d224de14af771e2f55d09b59e7b099d09daa57540b79cf",
            "a89f6303af85877610912dc04b8b1e89724752f0a7eea05ab6547e228179c06f",
            "67237eddaebdbbdaacfa912885560ccdc65da93b4c3d513532868ec23bb5b448",
            "ff184c19e725623d32828a0a4e741e86f135ac63dbc828ff3c8468338f3683b",
            "5cccd53f5191c29a9dc8f0170fbdc4e59e66476aae33de27b468f1de1b7cf3b2",
            "b5ba76e02cab72fa7d8ac54ceec849976ab0b00a01068d68c266766bf70c3997",
            "aa23c8cde2943c84249de8351bc3540be5f8afaaba8b2cb032fc5acad78a269b",
            "9171f35b8f508142bd8c65417d0f324153ab9147739ee4d10dea733cc80eaa20",
            "7d12b2ade413a6cd7cca3c95e961ba9f0ae7165fa41fc7b5d5f094a01240c609",
            "96c3e31cfc66733275c42fcfb5d9a44342d643b55cd14c9c77d273a2352",
            "8421ba5b8e3573ef97beb5b40e15d15b20f30631c4c5330c3deda3047df0e92",
            "ad22772f769045fdc5be819ad68b01a97ac04c60886d2ca7afee39b282f7a383",
            "ad67f97d7f821729beb34a82c3f13592b40439fe5248e72576fde7aa180bf77",
            "fb3973a752b24a2f3abb003427f6dbe6ca3a61db0a1bcf351c6eab27ec27e50",
            "12716ecbf5b8da00b05f316ec6af61e8bd02805b21eb8e440151468dc656549c",
            "3260325171a7ba8460830c0eea515c757a665e5b16a14207ba1a3182752bee87",
            "62d8fd3aa5617b1dac0aae9c81f6dd70ad93a59942f460d27e4d55a5cb8918e8",
            "56fc854bb84cf4b7697297973e02b79bc10698460b51a639c60e5e417734e11",
            "7de7bbbdf22bfe17980d4e20687e386f11d59ee1db6f8b4762391b79a5ac532d",
            "c1007c5b7114abec734206d4fc613da4f3a0e99f71ff949cedadc99079135a0b");

    public enum Said { NOTHING, GREETING, SECOND_WAVE }

    private long greeted = -1;
    private boolean anyLine, firstWave = true;

    public static boolean isWatcher(String skin) { return WATCHER_SKINS.contains(skin); }
    public static boolean isMob(String skin) { return MOB_SKINS.contains(skin); }

    /** sawRunStart: then the Watcher's first line is always its greeting, also if Hypixel adds a new one. */
    public Said chat(String line, long now, boolean sawRunStart) {
        if (!line.startsWith(WATCHER)) return Said.NOTHING;
        String said = line.substring(WATCHER.length());
        boolean first = !anyLine;
        anyLine = true;
        if (said.equals(SECOND_WAVE)) { firstWave = false; return Said.SECOND_WAVE; }
        if (greeted >= 0 || !GREETINGS.contains(said) && !(first && sawRunStart)) return Said.NOTHING;
        greeted = now;
        return Said.GREETING;
    }

    public boolean firstWave() { return firstWave; }

    /** Ticks since the greeting, -1 if there was none. */
    public long sinceGreeting(long now) { return greeted < 0 ? -1 : now - greeted; }

    /** One flying head. */
    public static final class Head {
        private double sx, sy, sz, x, y, z;
        private long started = -1;
        private boolean first;

        public Head(double x, double y, double z) { sx = this.x = x; sy = this.y = y; sz = this.z = z; }

        public void update(double nx, double ny, double nz, long now, boolean firstWave) {
            x = nx; y = ny; z = nz;
            if (started < 0 && flown() > MOVED) { started = now; first = firstWave; }
        }

        public boolean flying() { return started >= 0; }

        /** How far it is from where it started. */
        public double flown() { return Math.sqrt((x - sx) * (x - sx) + (y - sy) * (y - sy) + (z - sz) * (z - sz)); }

        /** Where it will stop: straight on, a fixed distance from the start. */
        public double[] end() {
            double k = (first ? FIRST_BLOCKS : LATER_BLOCKS) / Math.max(flown(), 1e-6);
            return new double[]{sx + (x - sx) * k, sy + (y - sy) * k, sz + (z - sz) * k};
        }

        /** Ticks until it is a mob, below 0 once it should be one. */
        public long left(long now) { return started + (first ? FIRST_TICKS : LATER_TICKS) - now; }
    }
}

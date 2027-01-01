package vi.modid.farming;

import java.util.Locale;

/**
 * The 13 Garden crops, and how many of each every crop milestone takes (numbers are Hypixel's, same as the wiki's table).
 * No game classes, so it can be checked on its own.
 */
public enum Crop {
    WHEAT("Wheat", Steps.SMALL, 1),
    CARROT("Carrot", Steps.ROOT, 1),
    POTATO("Potato", Steps.ROOT, 1),
    PUMPKIN("Pumpkin", Steps.SMALL, 1),
    MELON("Melon Slice", Steps.MELON, 1),
    SUGAR_CANE("Sugar Cane", Steps.SMALL, 2),
    COCOA_BEANS("Cocoa Beans", Steps.BEAN, 1),
    CACTUS("Cactus", Steps.SMALL, 2),
    MUSHROOM("Mushroom", Steps.SMALL, 1),
    NETHER_WART("Nether Wart", Steps.BEAN, 1),
    SUNFLOWER("Sunflower", Steps.SMALL, 1),
    MOONFLOWER("Moonflower", Steps.SMALL, 1),
    WILD_ROSE("Wild Rose", Steps.SMALL, 2);

    /** The last milestone Hypixel has. Past it we keep counting in steps of the last size. */
    public static final int MAX_TIER = 46;

    private static final class Steps {
        static final int[] SMALL = {30, 50, 80, 200, 350, 700, 1_500, 2_500, 3_500, 5_000, 6_500, 8_000, 10_000, 20_000, 35_000,
                50_000, 75_000, 100_000, 175_000, 250_000, 325_000, 400_000, 500_000, 650_000, 800_000};
        static final int[] ROOT = {100, 150, 250, 500, 1_000, 2_000, 4_500, 9_000, 12_000, 15_000, 20_000, 25_000, 35_000, 70_000,
                120_000, 180_000, 250_000, 350_000, 600_000, 850_000, 1_100_000, 1_400_000, 1_800_000, 2_200_000, 2_600_000};
        static final int[] MELON = {150, 250, 400, 1_000, 1_800, 3_500, 7_500, 12_500, 17_500, 25_000, 32_500, 40_000, 50_000, 100_000,
                175_000, 250_000, 375_000, 500_000, 875_000, 1_200_000, 1_600_000, 2_000_000, 2_500_000, 3_200_000, 4_000_000};
        static final int[] BEAN = {90, 150, 250, 500, 1_000, 2_000, 4_000, 7_500, 10_000, 15_000, 20_000, 25_000, 30_000, 50_000,
                100_000, 150_000, 200_000, 300_000, 500_000, 750_000, 1_000_000, 1_300_000, 1_600_000, 2_000_000, 2_400_000};
    }

    public final String label;
    private final int[] steps; // milestone 1 and up; every later one is as big as the last
    private final int times;

    Crop(String label, int[] steps, int times) { this.label = label; this.steps = steps; this.times = times; }

    /** How many crops it takes to go from this tier to the next one. */
    public long toNext(int tier) { return (long) steps[Math.min(tier, steps.length - 1)] * times; }

    /** How many crops in total this tier takes. */
    public long total(int tier) {
        long sum = 0;
        for (int t = 0; t < tier; t++) sum += toNext(t);
        return sum;
    }

    /** The tier this many crops are at. Goes past MAX_TIER. */
    public int tier(long crops) {
        int t = 0;
        for (long left = crops - toNext(0); left >= 0; left -= toNext(t)) t++;
        return t;
    }

    /** The crop a piece of text names, or null. "Melon" and "Melon Slice" are the same, "Mushrooms" works too. */
    public static Crop byName(String text) {
        String s = text.trim().toLowerCase(Locale.ROOT);
        for (Crop c : values()) if (s.equals(c.label.toLowerCase(Locale.ROOT))) return c;
        return switch (s) {
            case "melon" -> MELON;
            case "cocoa", "cocoa bean" -> COCOA_BEANS;
            case "mushrooms" -> MUSHROOM;
            default -> null;
        };
    }

    /** The crop whose name this text starts with, or null. */
    public static Crop at(String text) {
        String s = text.trim().toLowerCase(Locale.ROOT);
        for (Crop c : values()) {
            String name = c == MELON ? "melon" : c == COCOA_BEANS ? "cocoa" : c.label.toLowerCase(Locale.ROOT);
            if (s.startsWith(name)) return c;
        }
        return null;
    }
}

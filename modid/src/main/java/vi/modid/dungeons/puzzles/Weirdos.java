package vi.modid.dungeons.puzzles;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Whose chest has the reward in Three Weirdos. Each of the NPCs' sentences always means the same: some are only ever
 * said by the one with the reward, the others only by the two without. Plain Java.
 */
public final class Weirdos {
    private Weirdos() {}

    private static final List<Pattern> RIGHT = list(
            "The reward is not in my chest!",
            "At least one of them is lying, and the reward is not in .+'s chest[.!]?",
            "My chest doesn't have the reward\\. We are all telling the truth[.!]?",
            "My chest has the reward and I'm telling the truth[.!]?",
            "The reward isn't in any of our chests[.!]?",
            "Both of them are telling the truth\\. Also, .+ has the reward in their chest[.!]?");
    private static final List<Pattern> WRONG = list(
            "One of us is telling the truth[.!]?",
            "They are both telling the truth\\. The reward isn't in .+'s chest[.!]?",
            "We are all telling the truth[.!]?",
            ".+ is telling the truth and the reward is in (?:his|her|their) chest[.!]?",
            "My chest doesn't have the reward\\. At least one of the others is telling the truth[.!]?",
            "One of the others is lying[.!]?",
            "They are both telling the truth, the reward is in .+'s chest[.!]?",
            "They are both lying, the reward is in my chest[.!]?",
            "The reward is in my chest[.!]?",
            "The reward is not in my chest\\. They are both lying[.!]?",
            "\\S+ is telling the truth[.!]?",
            "My chest has the reward[.!]?");

    /** True: this one's chest has the reward. False: it doesn't. Null: not one of the sentences we know. */
    public static Boolean verdict(String sentence) {
        String s = sentence.trim();
        for (Pattern p : RIGHT) if (p.matcher(s).matches()) return true;
        for (Pattern p : WRONG) if (p.matcher(s).matches()) return false;
        return null;
    }

    private static List<Pattern> list(String... regex) { return java.util.Arrays.stream(regex).map(Pattern::compile).toList(); }
}

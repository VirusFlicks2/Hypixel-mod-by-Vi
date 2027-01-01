package vi.modid.dungeons;

import vi.modid.core.Setting;

/** Puzzle Solvers: shows what to do next in the dungeon puzzle room you are in. Display only. */
public class PuzzleSolversFeature extends DungeonFeature {
    public final Setting.Bool weirdos = add(new Setting.Bool("weirdos", "Three Weirdos", true));
    public final Setting.Bool ticTacToe = add(new Setting.Bool("tic_tac_toe", "Tic Tac Toe", true));
    public final Setting.Bool beams = add(new Setting.Bool("beams", "Creeper Beams", true));
    public final Setting.Bool water = add(new Setting.Bool("water", "Water Board", true));
    public final Setting.Bool blaze = add(new Setting.Bool("blaze", "Higher or Lower (blazes)", true));
    public final Setting.Bool boulder = add(new Setting.Bool("boulder", "Boulder", true));
    public final Setting.Bool icePath = add(new Setting.Bool("ice_path", "Ice Path (silverfish)", true));
    public final Setting.Bool iceFill = add(new Setting.Bool("ice_fill", "Ice Fill", true));
    public final Setting.Bool maze = add(new Setting.Bool("maze", "Teleport Maze (marks pads you've used)", true));
    public final Setting.Bool mazeLine = add(new Setting.Bool("maze_line", "Teleport Maze: Line To The Best Guess", true));
    public final Setting.Slider width = add(new Setting.Slider("width", "Line Width", 4, 1, 8, 1));
    public final Setting.Action again;

    public PuzzleSolversFeature(Runnable startAgain) {
        super("puzzle_solvers", "Puzzle Solvers (beta)",
                "Shows the solution of the dungeon puzzle room you are in: which chest, lever, button, lantern or blaze is next, "
                        + "or the path to take. It only draws; you do every click, shot and step yourself. In Teleport Maze it "
                        + "marks the pads you've used and guesses the next one. Quiz is left to your other mods.", "Map");
        again = add(new Setting.Action("again", "Forget This Run's Puzzles And Read Them Again", "Start over", startAgain));
    }
}

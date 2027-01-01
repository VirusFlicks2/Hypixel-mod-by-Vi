package vi.modid.dungeons.puzzles;

/** Best move in Tic Tac Toe. You are O, the dungeon is X and goes first. A drawn game also solves the room. Plain Java. */
public final class TicTacToe {
    private TicTacToe() {}

    private static final int[][] LINES = {{0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 3, 6}, {1, 4, 7}, {2, 5, 8}, {0, 4, 8}, {2, 4, 6}};

    /** The square (0 to 8) to take, or -1 if it isn't your turn or the game is over. Squares hold 'X', 'O' or anything else for free. */
    public static int bestMove(char[] board) {
        int x = 0, o = 0;
        for (char c : board) { if (c == 'X') x++; else if (c == 'O') o++; }
        if (x != o + 1 || x + o == 9 || won(board, 'X') || won(board, 'O')) return -1;
        char[] b = board.clone();
        int best = -1, bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < 9; i++) {
            if (taken(b[i])) continue;
            char old = b[i];
            b[i] = 'O';
            int s = score(b, 'X', 1);
            b[i] = old;
            if (s > bestScore) { bestScore = s; best = i; }
        }
        return best;
    }

    /** Above 0 if O wins (sooner is higher), 0 for a draw, below 0 if X wins. */
    private static int score(char[] b, char turn, int depth) {
        if (won(b, 'O')) return 10 - depth;
        if (won(b, 'X')) return depth - 10;
        int best = turn == 'O' ? Integer.MIN_VALUE : Integer.MAX_VALUE;
        for (int i = 0; i < 9; i++) {
            if (taken(b[i])) continue;
            char old = b[i];
            b[i] = turn;
            int s = score(b, turn == 'O' ? 'X' : 'O', depth + 1);
            b[i] = old;
            best = turn == 'O' ? Math.max(best, s) : Math.min(best, s);
        }
        return best == Integer.MIN_VALUE || best == Integer.MAX_VALUE ? 0 : best;
    }

    private static boolean taken(char c) { return c == 'X' || c == 'O'; }

    private static boolean won(char[] b, char who) {
        for (int[] l : LINES) if (b[l[0]] == who && b[l[1]] == who && b[l[2]] == who) return true;
        return false;
    }
}

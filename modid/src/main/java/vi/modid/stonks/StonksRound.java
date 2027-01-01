package vi.modid.stonks;

import vi.modid.diana.SkyBlockTime;
import vi.modid.skyblock.Text;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When the current Stonks Auction ends, what you bid in it, and which reminder is due. No game code in here.
 *
 * While the Stock Exchange perk is active, Richard runs one auction after another. Each ends when a SkyBlock month ends
 * (10h 20m), and the last one with the mayor's term. Confirmed once from the game on 2026-12-31: the menu's end time was
 * exactly the end of the month. The menu's own time still wins whenever it has been seen.
 *
 * Chat wording confirmed from the owner's log (2026-12-31):
 *   Successfully placed your Stonk bid of 2,000,000 Coins!
 *   Successfully increased your Stonk bid by 1,000,000 Coins!
 */
public final class StonksRound {
    private static final Pattern PLACED = Pattern.compile("^Successfully placed your Stonk bid of ([\\d,.]+[kKmMbB]?) Coins!$");
    private static final Pattern RAISED = Pattern.compile("^Successfully increased your Stonk bid by ([\\d,.]+[kKmMbB]?) Coins!$");
    private static final Pattern ENDS_IN = Pattern.compile("Auction ends in:? ((?:\\d+[dhms] ?)+)");
    private static final Pattern PART = Pattern.compile("(\\d+)([dhms])");
    private static final Pattern YOUR_BID = Pattern.compile("Your current bid: (None|[\\d,.]+[kKmMbB]?)");
    /** Two end times this close are the same auction; the menu can show whole minutes only. */
    static final long SAME_MS = 5 * 60_000L;
    /** Right after a bid, the menu can still show the old "None" for a moment. */
    static final long MENU_LAG_MS = 5_000;

    /** What one profile did in one auction. Public fields: this is what the config file holds. */
    public static final class Bid {
        /** When the auction this is about ends (epoch ms). */
        public long round;
        /** Coins bid in it; 0 = none seen. */
        public long coins;
        /** Reminders given in it: 0 none, 1 the first, 2 the second. */
        public int reminded;
    }

    public static final class Saved {
        public String lastProfile = "";
        /** The end time read from the menu; 0 = not seen. */
        public long menuEnd;
        /** The mayor term last looked up, and if the Stock Exchange perk is active in it. */
        public int term;
        public boolean perk;
        public Map<String, Bid> bids = new HashMap<>();
    }

    /** What the Stonks Auction menu says. left: ms until the end. coins: your bid, -1 = not shown. */
    public record Menu(long left, long coins) {}

    private StonksRound() {}

    /** When the auction that runs at this moment ends. */
    public static long end(Saved s, long now) {
        return s.menuEnd > now ? s.menuEnd : calendarEnd(now);
    }

    static long calendarEnd(long now) {
        long month = SkyBlockTime.MONTH_MS;
        long monthEnd = SkyBlockTime.EPOCH_MS + (Math.floorDiv(now - SkyBlockTime.EPOCH_MS, month) + 1) * month;
        return Math.min(monthEnd, SkyBlockTime.termEndMs(SkyBlockTime.electionYear(now)));
    }

    /** True while auctions run. An open auction in the menu is proof enough, whatever the lookup said. */
    public static boolean running(Saved s, long now) {
        return s.menuEnd > now || s.perk && s.term == SkyBlockTime.electionYear(now);
    }

    /** This profile's bid in the auction that runs now; a fresh one when the last auction is over. */
    public static Bid bid(Saved s, String profile, long now) {
        long end = end(s, now);
        Bid b = s.bids.get(profile);
        if (b == null || Math.abs(b.round - end) > SAME_MS) {
            b = new Bid();
            s.bids.put(profile, b);
        }
        b.round = end;
        return b;
    }

    /** Counts a bid from chat. False if the line is about something else. */
    public static boolean chat(Saved s, String profile, String line, long now) {
        Matcher placed = PLACED.matcher(line), raised = RAISED.matcher(line);
        if (placed.matches()) bid(s, profile, now).coins = Text.amount(placed.group(1));
        else if (raised.matches()) bid(s, profile, now).coins += Text.amount(raised.group(1));
        else return false;
        return true;
    }

    /** Reads the item that shows the time left and your bid, or null if this isn't it. */
    public static Menu menu(List<String> lore) {
        long left = 0, coins = -1;
        for (String line : lore) {
            Matcher m = ENDS_IN.matcher(line);
            if (m.find()) left = millis(m.group(1));
            m = YOUR_BID.matcher(line);
            if (m.find()) coins = m.group(1).equals("None") ? 0 : Text.amount(m.group(1));
        }
        return left > 0 ? new Menu(left, coins) : null;
    }

    private static long millis(String text) {
        long ms = 0;
        Matcher m = PART.matcher(text);
        while (m.find()) ms += Long.parseLong(m.group(1)) * switch (m.group(2)) {
            case "d" -> 86_400_000L;
            case "h" -> 3_600_000L;
            case "m" -> 60_000L;
            default -> 1_000L;
        };
        return ms;
    }

    /** Takes over what the menu says. lastChatBid: when a bid was last seen in chat. True if something changed. */
    public static boolean see(Saved s, String profile, Menu menu, long now, long lastChatBid) {
        long end = now + menu.left(), month = calendarEnd(now);
        if (Math.abs(end - month) <= SAME_MS) end = month; // the same moment, to the second
        else if (Math.abs(end - s.menuEnd) <= SAME_MS) end = s.menuEnd; // don't wobble with every read
        boolean changed = end != s.menuEnd;
        s.menuEnd = end;
        if (menu.coins() < 0 || menu.coins() == 0 && now - lastChatBid < MENU_LAG_MS) return changed;
        Bid b = bid(s, profile, now);
        changed |= b.coins != menu.coins();
        b.coins = menu.coins();
        return changed;
    }

    /** The reminder that is due: 1 or 2, or 0. Joining late skips the first one instead of giving both. */
    public static int due(Bid b, long now, long firstMs, long secondMs) {
        long left = b.round - now;
        if (left <= 0) return 0;
        int stage = left <= Math.min(firstMs, secondMs) ? 2 : left <= Math.max(firstMs, secondMs) ? 1 : 0;
        return stage > b.reminded ? stage : 0;
    }

    /** "1 hour", "45 minutes", "1 hour 5 minutes"; rounded up, so never "0 minutes". */
    public static String left(long ms) {
        long min = Math.max(1, (ms + 59_999) / 60_000), h = min / 60, m = min % 60;
        String minutes = m + (m == 1 ? " minute" : " minutes");
        if (h == 0) return minutes;
        String hours = h + (h == 1 ? " hour" : " hours");
        return m == 0 ? hours : hours + " " + minutes;
    }
}

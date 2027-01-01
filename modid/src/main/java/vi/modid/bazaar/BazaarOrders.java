package vi.modid.bazaar;

import vi.modid.mining.BazaarPrices.Book;
import vi.modid.mining.BazaarPrices.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Your open Bazaar orders, read from chat and the orders menu, and whether someone has a better price. Pure logic, no
 * game classes. The chat lines are exactly as Hypixel sends them; the menu lines are not confirmed yet.
 */
public final class BazaarOrders {
    private static final String NUM = "([\\d,.]+)";
    private static final Pattern SETUP = Pattern.compile("^\\[Bazaar] (Buy Order|Sell Offer) Setup! ([\\d,]+)x (.+) for " + NUM + " coins\\.");
    private static final Pattern FILLED = Pattern.compile("^\\[Bazaar] Your (Buy Order|Sell Offer) for ([\\d,]+)x (.+) was filled!");
    private static final Pattern BOUGHT = Pattern.compile("^\\[Bazaar] Claimed ([\\d,]+)x (.+) worth .+ bought for " + NUM + " each!");
    private static final Pattern SOLD = Pattern.compile("^\\[Bazaar] Claimed .+ coins from selling ([\\d,]+)x (.+) at " + NUM + " each!");
    private static final Pattern CANCEL_SELL = Pattern.compile("^\\[Bazaar] Cancelled! Refunded ([\\d,]+)x (.+) from cancelling Sell Offer!");
    private static final Pattern CANCEL_BUY = Pattern.compile("^\\[Bazaar] Cancelled! Refunded " + NUM + " coins from cancelling Buy Order!");

    private static final Pattern MENU_NAME = Pattern.compile("^(BUY|SELL):? (.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern MENU_AMOUNT = Pattern.compile("^(?:Order|Offer) amount: ([\\d,.]+[kMB]?)x", Pattern.CASE_INSENSITIVE);
    private static final Pattern MENU_PRICE = Pattern.compile("^Price per unit: " + NUM + " coins", Pattern.CASE_INSENSITIVE);
    private static final Pattern MENU_FULL = Pattern.compile("^Filled: .*(?<![\\d.])100(?:\\.0+)?%.*", Pattern.CASE_INSENSITIVE);

    /** Prices go in steps of 0.1. */
    private static final double SAME = 0.04;
    /** Hypixel leaves out the decimals from 10,000 coins up, in chat at least. */
    private static final double ROUNDED = 0.56;
    /** Hypixel takes an order down after a week. */
    private static final long LASTS_MS = 7L * 24 * 3_600_000;

    /** Saved as it is, see BazaarOrdersClient. */
    public static final class Order {
        public boolean buy;
        public String name = "";
        public long amount;
        /** Coins each. Within {@link #slack} of the real price, as chat only gives a rounded total. */
        public double price, slack;
        public long claimed, since;
        public boolean filled, expired;
        /** The player was told that this order is beaten, and when that last happened. */
        public boolean told;
        public long toldAt;

        public String kind() { return buy ? "buy order" : "sell offer"; }

        @Override public String toString() {
            return kind() + " " + amount + "x " + name + " at " + price + (slack > 0 ? "~" + slack : "") + (filled ? " filled" : "");
        }
    }

    /** The price on the last "Confirm" menu. */
    public record Confirm(boolean buy, double price, long at) {}

    /** What a chat line did. order is null when a line was about an order that was not known. */
    public record Event(Type type, Order order) {}
    public enum Type { PLACED, FILLED, CLAIMED, CANCELLED }

    /** One order in the menu. */
    public record Seen(boolean buy, String name, long amount, double price, boolean filled, boolean expired) {}

    /** TOP: nobody has a better price. BEATEN: best is the better one. UNKNOWN: can't be told from this data. */
    public record Verdict(State state, double best) {}
    public enum State { TOP, BEATEN, UNKNOWN }
    private static final Verdict TOP = new Verdict(State.TOP, 0), UNKNOWN = new Verdict(State.UNKNOWN, 0);

    private BazaarOrders() {}

    // ------------------------------------------------------------------ chat

    /** Applies one chat line to the orders. Null if the line has nothing to do with them. */
    public static Event chat(List<Order> orders, String line, Confirm confirm, double tax, long now) {
        if (!line.startsWith("[Bazaar]")) return null;
        Matcher m = SETUP.matcher(line);
        if (m.find()) {
            Order o = new Order();
            o.buy = m.group(1).equals("Buy Order");
            o.amount = (long) num(m.group(2));
            o.name = m.group(3);
            o.since = now;
            if (o.amount <= 0) return null;
            price(o, num(m.group(4)), confirm, tax, now);
            orders.add(o);
            return new Event(Type.PLACED, o);
        }
        m = FILLED.matcher(line);
        if (m.find()) {
            boolean buy = m.group(1).equals("Buy Order");
            long amount = (long) num(m.group(2));
            Order found = null;
            for (Order o : orders) if (found == null && !o.filled && is(o, buy, m.group(3)) && o.amount == amount) found = o;
            if (found == null) { // kept out of the list: it is filled, so there is nothing left to watch
                found = new Order();
                found.buy = buy;
                found.name = m.group(3);
                found.amount = amount;
            }
            found.filled = true;
            return new Event(Type.FILLED, found);
        }
        m = BOUGHT.matcher(line);
        boolean bought = m.find();
        if (!bought) m = SOLD.matcher(line);
        if (bought || m.find()) return new Event(Type.CLAIMED, claim(orders, bought, m.group(2), (long) num(m.group(1)), num(m.group(3))));
        m = CANCEL_SELL.matcher(line);
        if (m.find()) return new Event(Type.CANCELLED, cancelSell(orders, m.group(2), (long) num(m.group(1))));
        m = CANCEL_BUY.matcher(line);
        if (m.find()) return new Event(Type.CANCELLED, cancelBuy(orders, num(m.group(1))));
        return null;
    }

    private static void price(Order o, double total, Confirm c, double tax, long now) {
        // the total is rounded to whole coins from 10,000 up
        double off = (total >= 10_000 ? 0.5 : 0.05) / o.amount;
        o.price = total / o.amount / (o.buy ? 1 : 1 - tax);
        o.slack = off * 1.05 + 0.06;
        if (c == null || c.buy() != o.buy || now - c.at() >= 60_000) return;
        double part = total / (c.price() * o.amount); // a sell offer's total is after tax
        if (o.buy ? Math.abs(part - 1) > 0.002 : part < 0.97 || part > 1.001) return; // the menu of another order
        double slack = slack(c.price());
        if (slack >= o.slack && Math.abs(c.price() - o.price) <= slack + o.slack) return; // chat is at least as exact
        o.price = c.price();
        o.slack = slack;
    }

    /** How far a price in a menu can be from the real one. */
    private static double slack(double shown) { return shown >= 10_000 && shown == Math.rint(shown) ? ROUNDED : 0; }

    /** You can claim part of an order, so it only leaves the list once everything was claimed. */
    private static Order claim(List<Order> orders, boolean buy, String name, long amount, double each) {
        Order best = null;
        int bestScore = -1;
        for (Order o : orders) {
            if (!is(o, buy, name) || o.claimed + amount > o.amount) continue;
            int score = (Math.abs(o.price - each) <= 1 + o.slack ? 2 : 0) + (o.filled ? 1 : 0);
            if (score > bestScore) { best = o; bestScore = score; }
        }
        if (best != null && (best.claimed += amount) >= best.amount) orders.remove(best);
        return best;
    }

    /** What comes back is the part that was not sold yet. */
    private static Order cancelSell(List<Order> orders, String name, long left) {
        Order best = null;
        for (Order o : orders) {
            if (o.filled || !is(o, false, name) || o.amount < left) continue;
            if (best == null || o.amount < best.amount) best = o;
        }
        orders.remove(best);
        return best;
    }

    /** The line does not name the item, so the coins have to fit one order only. Otherwise the menu sorts it out. */
    private static Order cancelBuy(List<Order> orders, double coins) {
        List<Order> fits = new ArrayList<>(), whole = new ArrayList<>();
        for (Order o : orders) {
            if (!o.buy || o.filled || !(o.price > 0)) continue;
            long left = Math.round(coins / o.price);
            if (left < 1 || left > o.amount || Math.abs(left * o.price - coins) > 1 + left * o.slack) continue;
            fits.add(o);
            if (left == o.amount) whole.add(o);
        }
        Order gone = whole.size() == 1 ? whole.getFirst() : fits.size() == 1 ? fits.getFirst() : null;
        orders.remove(gone);
        return gone;
    }

    private static boolean is(Order o, boolean buy, String name) { return o.buy == buy && o.name.equalsIgnoreCase(name); }

    // ------------------------------------------------------------------ menus

    /** One item of the orders menu, or null if it is not an order. */
    public static Seen menu(String name, List<String> lore) {
        Matcher n = MENU_NAME.matcher(name);
        if (!n.matches()) return null;
        long amount = 0;
        double price = priceLine(lore);
        boolean filled = false, expired = false;
        for (String l : lore) {
            Matcher a = MENU_AMOUNT.matcher(l);
            if (a.find()) amount = (long) num(a.group(1));
            filled |= MENU_FULL.matcher(l).matches();
            expired |= l.toLowerCase(Locale.ROOT).startsWith("expired");
        }
        return amount > 0 && price > 0 ? new Seen(n.group(1).equalsIgnoreCase("BUY"), n.group(2).trim(), amount, price, filled, expired) : null;
    }

    /** An item that should be an order but could not be read. Then the menu must not remove anything. */
    public static boolean unread(String name, List<String> lore) {
        return menu(name, lore) == null && (MENU_NAME.matcher(name).matches() || priceLine(lore) > 0);
    }

    /** The "Price per unit" of a menu item, 0 if it has none. */
    public static double priceLine(List<String> lore) {
        for (String l : lore) {
            Matcher p = MENU_PRICE.matcher(l);
            if (p.find()) return num(p.group(1));
        }
        return 0;
    }

    /** Makes the list the same as the menu. complete=false only adds and updates. True if anything changed. */
    public static boolean sync(List<Order> orders, List<Seen> menu, boolean complete, long now) {
        List<Order> left = new ArrayList<>(orders), kept = new ArrayList<>();
        boolean changed = false;
        for (Seen s : menu) {
            Order o = null;
            for (Order old : left) {
                if (!is(old, s.buy(), s.name()) || old.amount != s.amount()) continue;
                if (Math.abs(old.price - s.price()) <= SAME + old.slack + slack(s.price())) { o = old; break; }
            }
            if (o == null) {
                o = new Order();
                o.buy = s.buy();
                o.name = s.name();
                o.amount = s.amount();
                o.since = now;
                changed = true;
            } else left.remove(o);
            changed |= o.filled != s.filled() || o.expired != s.expired();
            double slack = slack(s.price());
            if (!(o.price > 0) || slack < o.slack) { // otherwise what we have is at least as exact
                o.price = s.price();
                o.slack = slack;
                changed = true;
            }
            o.filled = s.filled();
            o.expired = s.expired();
            kept.add(o);
        }
        if (complete) changed |= !left.isEmpty();
        else kept.addAll(left);
        orders.clear();
        orders.addAll(kept);
        return changed;
    }

    // ------------------------------------------------------------------ prices

    /** Worth looking up: still waiting for a buyer or seller. */
    public static boolean open(Order o, long now) { return !o.filled && !o.expired && now - o.since < LASTS_MS; }

    /** Compares an open order with the other orders. dataAt is when Hypixel made the book. */
    public static Verdict judge(Order o, List<Order> all, Book book, long dataAt, long now) {
        if (book == null || dataAt <= o.since + 2_000) return UNKNOWN; // from before the order was there
        List<Level> levels = o.buy ? book.buyOrders() : book.sellOffers();
        if (o.slack > 0) {
            Level mine = find(o, levels);
            if (mine == null) { // someone can still be ahead of every price it could have
                double best = levels.isEmpty() ? 0 : levels.getFirst().price();
                boolean near = levels.stream().anyMatch(l -> Math.abs(l.price() - o.price) <= o.slack);
                if (!near || (o.buy ? best <= o.price + o.slack : best >= o.price - o.slack)) return UNKNOWN;
                return ahead(o, all, levels, o.slack, now);
            }
            o.price = mine.price();
            o.slack = 0;
        }
        boolean there = false, pastIt = false;
        for (Level l : levels) {
            there |= Math.abs(l.price() - o.price) <= SAME;
            pastIt |= o.buy ? l.price() < o.price - SAME : l.price() > o.price + SAME;
        }
        if (!there && pastIt) return UNKNOWN; // it is gone: filled or cancelled without us seeing it
        return ahead(o, all, levels, SAME, now);
    }

    /** The price of an order that is only known roughly: the one that fits, or of several the one with its amount. */
    private static Level find(Order o, List<Level> levels) {
        List<Level> near = levels.stream().filter(l -> Math.abs(l.price() - o.price) <= o.slack).toList();
        if (near.size() > 1) near = near.stream().filter(l -> l.orders() == 1 && l.amount() == o.amount).toList();
        return near.size() == 1 ? near.getFirst() : null;
    }

    private static Verdict ahead(Order o, List<Order> all, List<Level> levels, double by, long now) {
        for (Level l : levels) {
            if (o.buy ? l.price() <= o.price + by : l.price() >= o.price - by) break;
            int own = 0; // your other orders do not count as someone beating you
            for (Order x : all) if (x != o && open(x, now) && is(x, o.buy, o.name) && Math.abs(x.price - l.price()) <= SAME) own++;
            if (l.orders() > own) return new Verdict(State.BEATEN, l.price());
        }
        return TOP;
    }

    /**
     * True if the player should be told now: once each time the order gets beaten, and not again for the same order
     * within againMs, as two people can outbid each other every few seconds.
     */
    public static boolean tell(Order o, Verdict v, long now, long againMs) {
        if (v.state() == State.TOP) o.told = false;
        if (v.state() != State.BEATEN || o.told || o.toldAt > 0 && now - o.toldAt < againMs) return false;
        o.told = true;
        o.toldAt = now;
        return true;
    }

    private static double num(String s) {
        String t = s.replace(",", "");
        double mult = switch (t.isEmpty() ? ' ' : Character.toLowerCase(t.charAt(t.length() - 1))) {
            case 'k' -> 1e3;
            case 'm' -> 1e6;
            case 'b' -> 1e9;
            default -> 1;
        };
        try { return Double.parseDouble(mult == 1 ? t : t.substring(0, t.length() - 1)) * mult; }
        catch (NumberFormatException e) { return 0; }
    }
}

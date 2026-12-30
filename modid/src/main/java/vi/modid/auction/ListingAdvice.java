package vi.modid.auction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Works out what to list an item for from the listings that are up now. A buyer takes the cheapest one that is at least
 * as good as yours, so that is the one to beat: not simply the cheapest with the same name, which may lack your upgrades.
 * No Minecraft classes in here.
 */
public record ListingAdvice(Trust trust, long price, List<Listing> alike, Listing cheapestAny, double sold, double soldCount,
                            double upgradeValue, List<String> notes) {

    /** GOOD is copied by itself. ROUGH is only shown: there was nothing close enough to compare with. */
    public enum Trust { GOOD, ROUGH, NONE }

    /** each = coins for one of them (a listing can be a stack). */
    public record Listing(AuctionItem item, double each, String seller) {}

    /** Coins an upgrade costs, 0 when it is worth nothing worth mentioning, below 0 when there is no price for it. */
    public interface Values {
        double enchant(String id, int level);
        double upgrade(String key, long have, long theirs);
    }

    /** What sold lately. fits = it is about items like yours, not upgraded ones or the other way round. */
    public record Sales(double median, double count, boolean fits) {
        public static final Sales NONE = new Sales(0, 0, false);
    }

    /** Upgrades a listing may lack and still count as the same thing, as a share of its price. */
    private static final double SMALL = 0.03;
    /** The cheapest is taken for a mistake when it is under this share of the next one. */
    private static final double TOO_LOW = 0.6;
    /** The cheapest is too dear when it is over this many times what they sell for. */
    private static final double TOO_HIGH = 1.5;
    /** What buyers pay for upgrades, as a share of what they cost. */
    private static final double RESALE = 0.7;

    public static ListingAdvice of(AuctionItem mine, List<Listing> listings, Sales sales, Values values, String me) {
        List<Listing> alike = new ArrayList<>();
        Listing cheapest = null;
        double rough = 0, added = 0;
        for (Listing l : listings) {
            if (l.each() <= 0 || !sameKind(mine, l.item())) continue;
            if (cheapest == null || l.each() < cheapest.each()) cheapest = l;
            if (mine.petLevel() > l.item().petLevel() || l.item().candied() && !mine.candied()) continue;
            double missing = missing(mine, l.item(), values);
            if (missing >= 0 && missing <= l.each() * SMALL) alike.add(l);
            else {
                double guess = l.each() + Math.max(0, missing) * RESALE;
                if (rough == 0 || guess < rough) { rough = guess; added = Math.max(0, missing); }
            }
        }
        alike.sort(Comparator.comparingDouble(Listing::each));
        List<String> notes = new ArrayList<>();
        double sold = sales.median();

        if (!alike.isEmpty()) {
            Listing beat = alike.get(0);
            boolean own = beat.seller().equals(me);
            double each = beat.each();
            if (!own && looksLikeAMistake(alike, sales)) {
                beat = alike.get(1);
                own = beat.seller().equals(me);
                each = beat.each();
                notes.add("The cheapest looks like a mistake, so");
                notes.add("this beats the next one.");
            } else if (!own && sales.fits() && sales.count() >= 1 && each > sold * TOO_HIGH) {
                notes.add("The ones listed cost far more than");
                notes.add("what they sell for, so this is that.");
                return new ListingAdvice(Trust.GOOD, Math.round(sold * mine.count()), alike, cheapest, sold, sales.count(), 0, notes);
            }
            if (own) notes.add("You have the cheapest one up already.");
            long total = (long) Math.floor(each * mine.count());
            return new ListingAdvice(Trust.GOOD, Math.max(1, own ? total : total - 1), alike, cheapest, sold, sales.count(), 0, notes);
        }
        if (rough > 0) {
            notes.add("No listing like yours is up.");
            if (added > 0) notes.add("Guessed from one without your upgrades.");
            else notes.add("Yours has something the others lack.");
            return new ListingAdvice(Trust.ROUGH, Math.max(1, Math.round(rough * mine.count())), alike, cheapest, sold, sales.count(), added, notes);
        }
        if (sold > 0) {
            notes.add("None are up now. This is what they sold for.");
            if (!sales.fits()) notes.add("Yours has upgrades, so it may be worth more.");
            return new ListingAdvice(Trust.ROUGH, Math.max(1, Math.round(sold * mine.count())), alike, cheapest, sold, sales.count(), 0, notes);
        }
        notes.add("None are up and none sold lately.");
        return new ListingAdvice(Trust.NONE, 0, alike, cheapest, 0, 0, 0, notes);
    }

    private static boolean looksLikeAMistake(List<Listing> alike, Sales sales) {
        if (alike.size() < 2) return false;
        double low = alike.get(0).each(), next = alike.get(1).each();
        if (low >= next * TOO_LOW) return false;
        // the next one must be a fair price itself: close to what they sell for, or to the one after it
        if (sales.fits() && sales.count() >= 1) return low < sales.median() * TOO_LOW && next <= sales.median() * TOO_HIGH;
        return alike.size() >= 3 && next >= alike.get(2).each() * 0.75;
    }

    /** The same item before upgrades: a recombobulated epic is no legendary. */
    static boolean sameKind(AuctionItem mine, AuctionItem other) {
        if (!mine.tag().equals(other.tag()) || !mine.identity().equals(other.identity())) return false;
        if (mine.tier() < 0 || other.tier() < 0) return true;
        if (mine.isPet()) return mine.tier() == other.tier();
        return mine.tier() - (mine.recombobulated() ? 1 : 0) == other.tier() - (other.recombobulated() ? 1 : 0);
    }

    /** Coins of upgrades that yours has and the other lacks, or -1 when one of them has no known price. */
    static double missing(AuctionItem mine, AuctionItem other, Values values) {
        double sum = 0;
        boolean unknown = false;
        for (var e : mine.enchants().entrySet()) {
            if (other.enchants().getOrDefault(e.getKey(), 0) >= e.getValue()) continue;
            double v = values.enchant(e.getKey(), e.getValue());
            if (v < 0) unknown = true; else sum += v;
        }
        for (var e : mine.upgrades().entrySet()) {
            long theirs = other.upgrades().getOrDefault(e.getKey(), 0L);
            if (theirs >= e.getValue()) continue;
            double v = values.upgrade(e.getKey(), e.getValue(), theirs);
            if (v < 0) unknown = true; else sum += v;
        }
        return unknown ? -1 : sum;
    }

    /** True when nothing on the item adds to its price, so what plain ones sell for says something about it. */
    public static boolean plain(AuctionItem mine, Values values, double price) {
        AuctionItem bare = new AuctionItem(mine.tag(), 1, mine.tier(), mine.petLevel(), false, java.util.Map.of(), java.util.Map.of(), mine.identity());
        double added = missing(mine, bare, values);
        return added >= 0 && added <= price * SMALL;
    }

    /** Drops auctions that came in twice, which happens when one sells between two pages. */
    public static <T> List<T> unique(List<T> in, java.util.function.Function<T, String> id) {
        Set<String> seen = new HashSet<>();
        List<T> out = new ArrayList<>();
        for (T t : in) if (seen.add(id.apply(t))) out.add(t);
        return out;
    }
}

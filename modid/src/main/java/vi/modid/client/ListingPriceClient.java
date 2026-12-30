package vi.modid.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vi.modid.auction.AuctionItem;
import vi.modid.auction.AuctionLookup;
import vi.modid.auction.ListingAdvice;
import vi.modid.auction.ListingPriceFeature;
import vi.modid.hud.HudManager;
import vi.modid.hud.HudWidget;
import vi.modid.hud.Panel;
import vi.modid.items.ItemBreakdown;
import vi.modid.skyblock.ItemPricer;
import vi.modid.skyblock.LowestBinPrices;
import vi.modid.skyblock.Text;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Glue for {@link ListingPriceFeature}: reads the item in the auction menu, looks it up and shows the panel.
 * It only fills your clipboard. Typing the price and pressing the buttons stays with you.
 */
public final class ListingPriceClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    private static final int ITEM_SLOT = 13;
    private static final long KEEP_MS = 120_000;
    /** The last line of an item's text: "LEGENDARY SWORD", or "a MYTHIC BOW a" when recombobulated. */
    private static final Pattern RARITY = Pattern.compile(
            "^(?:\\S )?(?:SHINY )?(VERY SPECIAL|UNCOMMON|COMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|ULTIMATE|ADMIN)(?: [A-Z ]+?)?(?: \\S)?$");
    private static final Pattern PET_NAME = Pattern.compile("^\\[Lvl \\d+] .+");

    private static ListingPriceFeature feature;
    private static final AuctionLookup LOOKUP = new AuctionLookup();
    private static final Map<String, Found> CACHE = new HashMap<>();

    private record Found(AuctionLookup.Result result, String error, long at) {}

    // the menu that is open now
    private static boolean open, bin;
    private static ItemStack stack = ItemStack.EMPTY;
    private static AuctionItem item;
    private static ListingAdvice advice;
    private static String problem;
    private static long copied;

    private ListingPriceClient() {}

    public static void register(ListingPriceFeature f) {
        feature = f;
        ClientTickEvents.END_CLIENT_TICK.register(ListingPriceClient::tick);
        HudManager.register(new HudWidget("Listing Price", f.x, f.y, f.scale, () -> f.isEnabled() && open && item != null,
                ListingPriceClient::panel).interactive()
                .where(HudWidget.Where.ANYWHERE).when(HudWidget.When.POPUP));
    }

    private static void tick(Minecraft mc) {
        if (!feature.isEnabled() || mc.player == null || !(mc.gui.screen() instanceof AbstractContainerScreen<?> menu)) { close(); return; }
        String title = Text.strip(menu.getTitle().getString());
        bin = title.equals("Create BIN Auction");
        if (!bin && !title.equals("Create Auction")) { close(); return; }
        ItemPricer.tickShared();
        LowestBinPrices.SHARED.tick();
        open = true;
        if (menu.getMenu().slots.size() <= ITEM_SLOT) return;
        ItemStack now = menu.getMenu().getSlot(ITEM_SLOT).getItem();
        if (ItemStack.matches(now, stack)) return;
        stack = now.copy();
        item = null;
        advice = null;
        problem = null;
        copied = 0;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (stack.isEmpty() || data == null || Text.skyblockId(stack).isEmpty()) return; // the menu's own button
        item = read(stack, data.copyTag());
        if (feature.debug.get()) LOGGER.info("[listing price] {} in \"{}\" read as {}", Text.name(stack), title, item);
        look(mc, item);
    }

    private static void close() {
        open = false;
        stack = ItemStack.EMPTY;
        item = null;
    }

    private static void look(Minecraft mc, AuctionItem wanted) {
        String key = wanted.toString();
        CACHE.values().removeIf(c -> System.currentTimeMillis() - c.at() > KEEP_MS);
        Found f = CACHE.get(key);
        if (f != null) { show(mc, wanted, f); return; }
        LOOKUP.find(wanted, VALUES).whenComplete((r, err) -> mc.execute(() -> {
            Throwable t = err != null && err.getCause() != null ? err.getCause() : err;
            Found got = new Found(r, t == null ? null : t.toString(), System.currentTimeMillis());
            if (t == null) CACHE.put(key, got);
            else LOGGER.warn("Auction lookup for {} failed: {}", wanted.tag(), t.toString());
            if (wanted == item) show(mc, wanted, got); // still the item in the menu
        }));
    }

    private static void show(Minecraft mc, AuctionItem wanted, Found f) {
        if (f.error() != null) { problem = f.error(); return; }
        AuctionLookup.Result r = f.result();
        String me = mc.player == null ? "" : mc.player.getUUID().toString().replace("-", "");
        ListingAdvice.Sales sales = new ListingAdvice.Sales(r.soldMedian(), r.soldCount(),
                r.soldMedian() > 0 && ListingAdvice.plain(wanted, VALUES, r.soldMedian()));
        advice = ListingAdvice.of(wanted, r.listings(), sales, VALUES, me);
        if (feature.debug.get()) {
            LOGGER.info("[listing price] {} listings, sold {} ({} of them, fits {}) -> {} {} {}", r.listings().size(),
                    r.soldMedian(), r.soldCount(), sales.fits(), advice.trust(), advice.price(), advice.notes());
            for (ListingAdvice.Listing l : r.listings()) LOGGER.info("[listing price]   {} each, missing {}: {}",
                    l.each(), l.item(), advice.alike().contains(l) ? "alike" : "not alike");
        }
        if (bin && feature.copy.get() && advice.trust() == ListingAdvice.Trust.GOOD) copy(advice.price());
    }

    private static void copy(long price) {
        Minecraft.getInstance().keyboardHandler.setClipboard(String.valueOf(price));
        copied = price;
        if (feature.chat.get()) Chat.say("Copied §6" + Text.count(price) + "§r as the price for " + Text.name(stack) + ".");
    }

    // what an upgrade adds: free or nearly free ones count as 0, ones with no price as unknown

    private static final ListingAdvice.Values VALUES = new ListingAdvice.Values() {
        @Override public double enchant(String id, int level) {
            double v = ItemBreakdown.enchantPrice(id, level);
            if (v <= 0 && id.equals("looting")) v = ItemBreakdown.enchantPrice("looting_new", level);
            if (v > 0) return v;
            // a book nobody sells: low levels come from the enchanting table, high ones are rare
            return ItemPricer.bazaar().isLoaded() && level <= 5 && !id.startsWith("ultimate_") ? 0 : -1;
        }

        @Override public double upgrade(String key, long have, long theirs) {
            if (key.startsWith("item:")) return price(key.substring(5), 1);
            long more = have - theirs;
            return switch (key) {
                case "rarity_upgrades" -> price("RECOMBOBULATOR_3000", 1);
                case "potato" -> {
                    long hot = Math.max(0, Math.min(10, have) - Math.min(10, theirs)), fuming = more - hot;
                    double a = hot == 0 ? 0 : price("HOT_POTATO_BOOK", hot), b = fuming == 0 ? 0 : price("FUMING_POTATO_BOOK", fuming);
                    yield a < 0 || b < 0 ? -1 : a + b;
                }
                case "art_of_war_count" -> price("THE_ART_OF_WAR", more);
                case "wood_singularity_count" -> price("WOOD_SINGULARITY", more);
                case "farming_for_dummies_count" -> price("FARMING_FOR_DUMMIES", more);
                case "jalapeno_count" -> price("JALAPENO_BOOK", more);
                case "mana_disintegrator_count" -> price("MANA_DISINTEGRATOR", more);
                case "tuned_transmission" -> price("TRANSMISSION_TUNER", more);
                case "polarvoid" -> price("POLARVOID_BOOK", more);
                case "artOfPeaceApplied" -> price("THE_ART_OF_PEACE", 1);
                case "ethermerge" -> price("ETHERWARP_CONDUIT", 1);
                case "divan_powder_coating" -> price("DIVAN_POWDER_COATING", 1);
                case "stats_book" -> price("BOOK_OF_STATS", 1);
                default -> -1; // stars, runes, gems...: a listing has to have at least the same
            };
        }

        private double price(String id, long n) {
            double p = ItemBreakdown.buyPrice(id);
            return p > 0 ? p * n : -1;
        }
    };

    // reading your item

    private static AuctionItem read(ItemStack s, CompoundTag tag) {
        Map<String, Integer> ench = new HashMap<>();
        CompoundTag e = tag.getCompoundOrEmpty("enchantments");
        for (String k : e.keySet()) if (e.getIntOr(k, 0) > 0) ench.put(k.toLowerCase(Locale.ROOT), e.getIntOr(k, 0));
        Map<String, String> flat = flatten(tag);
        return AuctionItem.of(siteId(tag, flat), petName(s), s.getCount(), rarity(Text.lore(s)), ench, flat);
    }

    private static String petName(ItemStack s) {
        String n = Text.name(s);
        if (PET_NAME.matcher(n).matches()) return n;
        int at = n.indexOf("[Lvl ");
        return at < 0 ? n : n.substring(at);
    }

    /** The menu may add its own lines under the item's, so the last line that is a rarity counts. */
    static int rarity(List<String> lore) {
        for (int i = lore.size() - 1; i >= 0; i--) {
            Matcher m = RARITY.matcher(lore.get(i));
            if (m.matches()) return AuctionItem.TIERS.indexOf(m.group(1).replace(' ', '_'));
        }
        return -1;
    }

    /** The price site splits up ids that Hypixel shares between pets, potions and runes. */
    private static String siteId(CompoundTag tag, Map<String, String> flat) {
        String id = tag.getStringOr("id", "");
        if (id.equals("PET")) return "PET_" + flat.getOrDefault("type", "");
        if (id.equals("POTION") && flat.containsKey("potion")) return "POTION_" + flat.get("potion");
        if (id.endsWith("RUNE")) for (String k : tag.getCompoundOrEmpty("runes").keySet()) return id + "_" + k;
        if (id.equals("ABICASE")) return id + "_" + flat.getOrDefault("model", "");
        return id;
    }

    /** The hidden data as plain key -> text, shaped like the price site's flatNbt. */
    private static Map<String, String> flatten(CompoundTag tag) {
        Map<String, String> out = new HashMap<>();
        for (String k : tag.keySet()) {
            Tag v = tag.get(k);
            if (k.equals("petInfo") && v != null) {
                try {
                    JsonObject o = JsonParser.parseString(v.asString().orElse("{}")).getAsJsonObject();
                    for (var e : o.entrySet()) if (e.getValue().isJsonPrimitive()) out.put(e.getKey(), e.getValue().getAsString());
                } catch (RuntimeException ignored) {}
            } else if (k.equals("runes") && v instanceof CompoundTag c) {
                for (String r : c.keySet()) out.put("RUNE_" + r, String.valueOf(c.getIntOr(r, 0)));
            } else if (k.equals("gems") && v instanceof CompoundTag c) {
                for (String g : c.keySet()) {
                    if (c.get(g) instanceof CompoundTag in) out.put(g, in.getStringOr("quality", ""));
                    else out.put(g, c.getStringOr(g, ""));
                }
            } else if (v instanceof ListTag l) {
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < l.size(); i++) b.append(i == 0 ? "" : " ").append(l.getStringOr(i, ""));
                out.put(k, b.toString());
            } else if (!(v instanceof CompoundTag) && v != null) {
                out.put(k, v.asString().orElseGet(() -> v.asNumber().map(String::valueOf).orElse("")));
            }
        }
        return out;
    }

    // the panel

    private static HudWidget.Content panel(boolean sample) {
        if (sample) return new Panel("Listing Price", Panel.GOLD, new ItemStack(Items.GOLD_INGOT)).box(true)
                .line("List it for", Panel.WHITE, "", Panel.WHITE, "148,998", Panel.GREEN)
                .note("Copied. Paste it with Ctrl+V.", Panel.GRAY).divider()
                .line("Cheapest like yours", Panel.LABEL, "", Panel.WHITE, "148,999", Panel.GOLD)
                .line("Next", Panel.LABEL, "", Panel.WHITE, "155,000", Panel.GOLD)
                .line("Sold for lately", Panel.LABEL, "", Panel.WHITE, "150,000", Panel.GOLD).build();
        Panel p = new Panel("Listing Price", Panel.GOLD, stack.copyWithCount(1)).box(true);
        ListingAdvice a = advice;
        int n = item.count();
        if (problem != null) {
            p.note("Could not reach the auction prices.", Panel.RED);
            double rough = LowestBinPrices.SHARED.price(Text.skyblockId(stack));
            if (rough > 0) p.line("About, without upgrades", Panel.LABEL, "", Panel.WHITE, Text.count(Math.round(rough * n)), Panel.GOLD);
            p.link("Try again", Panel.AQUA, () -> { problem = null; look(Minecraft.getInstance(), item); });
            return p.build();
        }
        if (a == null) return p.note("Looking at the auctions...", Panel.GRAY).build();

        boolean good = a.trust() == ListingAdvice.Trust.GOOD;
        if (a.price() > 0) p.line(good ? "List it for" : "Maybe around", Panel.WHITE, "", Panel.WHITE,
                Text.count(a.price()), good ? Panel.GREEN : Panel.ORANGE);
        for (String s : a.notes()) p.note(s, good ? Panel.GRAY : Panel.ORANGE);
        if (a.price() > 0) {
            if (copied == a.price()) p.note("Copied. Paste it with Ctrl+V.", Panel.GRAY);
            else p.link("Click to copy", Panel.AQUA, () -> copy(a.price()));
        }
        p.divider();
        List<ListingAdvice.Listing> alike = a.alike();
        for (int i = 0; i < Math.min(3, alike.size()); i++)
            p.line(i == 0 ? "Cheapest like yours" : "Next", Panel.LABEL, "", Panel.WHITE, Text.count(Math.round(alike.get(i).each() * n)), Panel.GOLD);
        if (alike.isEmpty() && a.cheapestAny() != null)
            p.line("Cheapest without your upgrades", Panel.LABEL, "", Panel.WHITE, Text.count(Math.round(a.cheapestAny().each() * n)), Panel.GOLD);
        if (a.upgradeValue() > 0) p.line("Your upgrades cost", Panel.LABEL, "", Panel.WHITE, Text.coins(a.upgradeValue()), Panel.GOLD);
        // the site's figure mixes every version of the item, so say so when it is far from what yours is worth
        double each = (double) a.price() / Math.max(1, n);
        boolean mixed = a.sold() > each * 1.5 || a.sold() < each / 1.5;
        if (a.sold() > 0) p.line(mixed ? "Sold lately, any upgrades" : "Sold for lately", Panel.LABEL, "", Panel.WHITE, Text.count(Math.round(a.sold() * n)), Panel.GOLD);
        p.note("Prices from SkyCofl", Panel.GRAY);
        return p.build();
    }
}

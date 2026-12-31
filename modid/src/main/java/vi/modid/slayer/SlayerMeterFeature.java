package vi.modid.slayer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Profiles;
import vi.modid.core.SafeFiles;
import vi.modid.core.Setting;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Combat > Slayers > Slayer RNG Meter: how full the meter of the slayer you are doing is, for which drop, and how far
 * the next slayer level is. Everything comes from Hypixel's own lines after a boss and from its RNG meter menu, so
 * the needed XP is only known once that menu was opened. Kept per SkyBlock profile.
 */
public class SlayerMeterFeature extends Feature {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern STORED = Pattern.compile("RNG Meter\\b.*?([\\d,]+)\\s*Stored XP", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEVEL = Pattern.compile("^\\W*(?:LVL UP!\\W*)?(\\w+) Slayer LVL (\\d+)\\b(?:.*?Next LVL in ([\\d,]+) XP)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern PICKED = Pattern.compile("You set your (.+) RNG Meter to drop (.+)!");

    public final Setting.Bool showPanel = add(new Setting.Bool("show_panel", "Show Panel (off = hidden, still counts)", true));
    public final Setting.Bool showLevel = add(new Setting.Bool("show_level", "Show Slayer Level And XP To The Next", true));
    public final Setting.Bool fullAlert = add(new Setting.Bool("full_alert", "Alert When The Next Boss Fills The Meter", true));
    public final Setting.Group layout = add(new Setting.Group("layout", "Panel Position & Size"));
    public final Setting.Slider x = inLayout(new Setting.Slider("x", "Panel X (%)", 100, 0, 100, 1));
    public final Setting.Slider y = inLayout(new Setting.Slider("y", "Panel Y (%)", 90, 0, 100, 1));
    public final Setting.Slider scale = inLayout(new Setting.Slider("scale", "Panel Size", 1.0, 0.5, 3.0, 0.1));
    public final Setting.Bool debug = add(new Setting.Bool("debug", "Log RNG Meter Chat & Menu (debug)", false));

    /** What we know of one slayer. 0 or "" = not known. */
    public static final class Meter {
        public String item = "";
        public long stored, required, lastGain, lastLevelGain, nextLevelXp;
        public int level;
        public boolean maxed;

        /** How full the meter is, 0 to 1, or -1 when the needed XP isn't known. */
        public double fraction() { return required > 0 ? Math.min(1, stored / (double) required) : -1; }

        /** Bosses like the last one until this much XP is in, or 0 when that can't be told. */
        public long bosses(long xp) { return bosses(xp, lastGain); }

        /** The same for the next slayer level: a boss gives a different amount for that than for the meter. */
        public long bossesToLevel() { return bosses(nextLevelXp, lastLevelGain); }

        private static long bosses(long xp, long gain) { return gain > 0 && xp > 0 ? (xp + gain - 1) / gain : 0; }
    }

    private final Map<String, Meter> meters = new LinkedHashMap<>();
    private Path file;

    public SlayerMeterFeature() {
        super("slayer_meter", "Slayer RNG Meter",
                "Shows how full your slayer RNG meter is, for which drop, about how many bosses are left, and your slayer "
                        + "level. Open the RNG meter menu of a slayer once so it knows how much XP the drop needs.",
                Category.COMBAT, "Slayers");
        setEnabled(true);
    }

    private <S extends Setting<?>> S inLayout(S s) { s.setGroup(layout); return add(s); }

    public void init() { Profiles.store(this::save, this::load); }

    private void load() {
        file = Profiles.file("skyhub_slayer_meter.json");
        meters.clear();
        Map<String, Meter> m = SafeFiles.readJson(file, GSON, new TypeToken<Map<String, Meter>>() {}.getType(), LOGGER);
        if (m != null) m.forEach((slayer, meter) -> { if (meter != null) { if (meter.item == null) meter.item = ""; meters.put(slayer, meter); } });
    }

    private void save() {
        if (file == null) return;
        try { SafeFiles.write(file, GSON.toJson(meters)); }
        catch (Exception e) { LOGGER.warn("Could not save {}", file, e); }
    }

    public Meter meter(SlayerType t) { return meters.computeIfAbsent(t.name(), k -> new Meter()); }

    /**
     * Reads one chat line. doing = the slayer of your quest, or null. Returns the slayer the line was about, or null
     * when it had nothing for us.
     */
    public SlayerType onChat(String line, SlayerType doing) {
        Matcher m = LEVEL.matcher(line);
        if (m.find()) {
            SlayerType t = SlayerType.named(m.group(1));
            if (t == null) return null;
            Meter meter = meter(t);
            int level = Integer.parseInt(m.group(2));
            long next = m.group(3) == null ? 0 : number(m.group(3));
            if (next > 0 && level == meter.level && meter.nextLevelXp > next) meter.lastLevelGain = meter.nextLevelXp - next;
            meter.level = level;
            meter.nextLevelXp = next;
            meter.maxed = line.contains("MAX");
            save();
            return t;
        }
        m = STORED.matcher(line);
        if (m.find()) {
            if (doing == null) return null;
            Meter meter = meter(doing);
            long now = number(m.group(1));
            if (meter.stored > 0 && now > meter.stored) meter.lastGain = now - meter.stored;
            meter.stored = now;
            save();
            return doing;
        }
        m = PICKED.matcher(line);
        if (m.find()) {
            SlayerType t = SlayerType.named(m.group(1));
            if (t == null) return null; // a dungeon floor
            Meter meter = meter(t);
            if (!meter.item.equals(m.group(2))) meter.required = 0;
            meter.item = m.group(2);
            save();
            return t;
        }
        return null;
    }

    public void onMenu(SlayerType t, String item, long stored, long required) {
        Meter meter = meter(t);
        if (meter.item.equals(item) && meter.stored == stored && meter.required == required) return;
        meter.item = item;
        meter.stored = stored;
        meter.required = required;
        save();
        if (debug.get()) LOGGER.info("[slayer meter] menu: {} '{}' {}/{}", t, item, stored, required);
    }

    private static long number(String s) { return Long.parseLong(s.replace(",", "")); }
}

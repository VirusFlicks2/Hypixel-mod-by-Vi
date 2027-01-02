package vi.modid.dungeons;

import com.google.gson.Gson;
import vi.modid.core.Profiles;
import vi.modid.core.SafeFiles;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vi.modid.core.Setting;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Party Finder helper: missing classes and your class on each group's tooltip, a chat summary when someone joins,
 * and a personal avoid list (config/skyhub_pf_avoid.txt, managed with /viavoid). Display only: never kicks anyone.
 */
public class PartyFinderFeature extends DungeonFeature {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    private static final String AUTO = "Selected";
    public static final List<String> CLASSES = List.of("Archer", "Berserk", "Healer", "Mage", "Tank");

    public final Setting.Choice myClass = add(new Setting.Choice("my_class", "My Class",
            List.of(AUTO, "Archer", "Berserk", "Healer", "Mage", "Tank"), AUTO)).alias("Any", AUTO);
    private final Map<String, Setting.Bool> alsoPlay = new LinkedHashMap<>();
    {
        for (String c : CLASSES) alsoPlay.put(c, add(new Setting.Bool("play_" + c.toLowerCase(Locale.ROOT), "I'd Also Play " + c, false)));
    }
    public final Setting.Bool fancy = add(new Setting.Bool("fancy", "Fancy Party Finder Menu", true));
    public final Setting.Slider size = add(new Setting.Slider("menu_size", "Fancy Menu Size (Shrinks To Fit Your Screen)", 2.5, 1, 4, 0.5));
    public final Setting.Bool tooltip = add(new Setting.Bool("tooltip", "Missing Classes On Group Tooltips", true));
    public final Setting.Bool joinChat = add(new Setting.Bool("join_chat", "Chat Line With Party Classes When Someone Joins", true));
    public final Setting.Bool dupeAlert = add(new Setting.Bool("dupe_alert", "Alert When Someone Joins As My Class", true));
    public final Setting.Bool avoidAlert = add(new Setting.Bool("avoid_alert", "Alert When Someone On My Avoid List Joins", true));
    public final Setting.Slider minLevel = add(new Setting.Slider("min_level", "Warn If Joiner's Class Level Is Below", 0, 0, 50, 1));

    /** lower-case name -> note */
    private final Map<String, String> avoid = new LinkedHashMap<>();
    private Path file;
    /** The class Hypixel last said you have selected, "" until it has. Kept per SkyBlock profile. */
    private String selected = "";
    private Path classFile;

    public PartyFinderFeature() {
        super("party_finder", "Party Finder Helper (beta)",
                "A new look for the Party Finder menu, missing classes on each group, a party summary when someone joins, and warns about "
                        + "duplicate classes, low class levels and players on your avoid list (/viavoid add <name> [note]).",
                "Party");
    }

    /** How well a group suits you: your class is free, another one you'd play is, or neither. */
    public enum Fit { MINE, OTHER, NONE }

    /** The class that comes first: the one you have selected on Hypixel, unless you set one by hand. "" if unknown. */
    public String mine() { return myClass.get().equals(AUTO) ? selected : myClass.get(); }

    /** The checked classes, without the one that comes first. */
    public List<String> others() {
        return CLASSES.stream().filter(c -> alsoPlay.get(c).get() && !c.equals(mine())).toList();
    }

    /** With no class known and none checked, every group suits you. */
    public Fit fit(Collection<String> taken) {
        String mine = mine();
        if (mine.isEmpty() ? others().isEmpty() : !taken.contains(mine)) return Fit.MINE;
        return others().stream().allMatch(taken::contains) ? Fit.NONE : Fit.OTHER;
    }

    /** "Mage is taken, but you can play Tank", or "" with no class known and none checked. */
    public String fitText(Collection<String> taken) {
        String mine = mine(), free = String.join(" or ", others().stream().filter(c -> !taken.contains(c)).toList());
        if (mine.isEmpty() && others().isEmpty()) return "";
        return switch (fit(taken)) {
            case MINE -> mine + " is free";
            case OTHER -> (mine.isEmpty() ? "You can play " : mine + " is taken, but you can play ") + free;
            case NONE -> others().isEmpty() ? mine + " is taken" : "All your classes are taken";
        };
    }

    public void setSelected(String cls) {
        if (!CLASSES.contains(cls) || cls.equals(selected)) return;
        selected = cls;
        saveClass();
    }

    private void loadClass() {
        classFile = Profiles.file("skyhub_dungeon_class.json");
        String saved = SafeFiles.readJson(classFile, new Gson(), String.class, LOGGER);
        selected = saved != null && CLASSES.contains(saved) ? saved : "";
    }

    private void saveClass() {
        if (classFile == null || selected.isEmpty()) return;
        try { SafeFiles.write(classFile, new Gson().toJson(selected)); }
        catch (Exception e) { LOGGER.warn("Could not save {}", classFile, e); }
    }

    public void init(Path configDir) {
        Profiles.store(this::saveClass, this::loadClass);
        file = configDir.resolve("skyhub_pf_avoid.txt");
        avoid.clear();
        if (!Files.exists(file)) return;
        try {
            // lenient decoding: one odd character must not lose the whole list
            for (String line : new String(Files.readAllBytes(file), StandardCharsets.UTF_8).split("\\R")) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                int sp = t.indexOf(' ');
                String name = sp < 0 ? t : t.substring(0, sp);
                avoid.put(name.toLowerCase(Locale.ROOT), sp < 0 ? "" : t.substring(sp + 1).trim());
            }
        } catch (Exception e) {
            LOGGER.warn("Could not read {}", file, e);
            SafeFiles.backUp(file, LOGGER);
        }
    }

    private void save() {
        if (file == null) return;
        List<String> out = new ArrayList<>();
        out.add("# Party Finder avoid list for Lodestone. One player per line: name, then an optional note.");
        for (var e : avoid.entrySet()) out.add(e.getValue().isEmpty() ? e.getKey() : e.getKey() + " " + e.getValue());
        try { SafeFiles.write(file, String.join("\n", out) + "\n"); }
        catch (Exception e) { LOGGER.warn("Could not save {}", file, e); }
    }

    /** null if not on the list, else the note ("" when none). */
    public String avoidNote(String name) { return avoid.get(name.toLowerCase(Locale.ROOT)); }

    public void addAvoid(String name, String note) { avoid.put(name.toLowerCase(Locale.ROOT), note == null ? "" : note.trim()); save(); }

    public boolean removeAvoid(String name) {
        boolean had = avoid.remove(name.toLowerCase(Locale.ROOT)) != null;
        if (had) save();
        return had;
    }

    public Map<String, String> avoidList() { return avoid; }
}

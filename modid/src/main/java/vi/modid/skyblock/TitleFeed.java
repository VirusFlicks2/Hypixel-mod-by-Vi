package vi.modid.skyblock;

import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Hands the titles and subtitles Hypixel sends to our readers, as plain text. Reads only. */
public final class TitleFeed {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyhub");
    private static final List<Consumer<String>> READERS = new CopyOnWriteArrayList<>();

    private TitleFeed() {}

    public static void register(Consumer<String> reader) { READERS.add(reader); }

    /** From TitleMixin. */
    public static void title(Component text) {
        String plain = Text.strip(text.getString());
        if (plain.isEmpty() || plain.length() > 200) return;
        for (Consumer<String> r : READERS) {
            try { r.accept(plain); }
            catch (RuntimeException e) { LOGGER.warn("[title feed] a reader failed on '{}'", plain, e); }
        }
    }
}

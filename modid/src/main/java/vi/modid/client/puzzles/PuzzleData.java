package vi.modid.client.puzzles;

import com.google.gson.Gson;
import vi.modid.client.SkyHubClient;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;

/** Reads the solution lists in assets/modbyvi/dungeons/puzzles (from Odin, see dungeons/ODIN_LICENSE.txt). */
final class PuzzleData {
    private PuzzleData() {}

    static <T> T load(String file, Type type, T ifMissing) {
        try (InputStream in = PuzzleData.class.getResourceAsStream("/assets/modbyvi/dungeons/puzzles/" + file)) {
            return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), type);
        } catch (Exception e) {
            SkyHubClient.LOGGER.warn("[dungeon] could not read {}", file, e);
            return ifMissing;
        }
    }
}

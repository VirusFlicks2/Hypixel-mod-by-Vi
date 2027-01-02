package vi.modid.tracker;

import java.util.UUID;

/**
 * Tells one start of the game from the next. Files with a Session keep the ID they were last loaded under, so the
 * Session starts again when the game was opened again, and carries on after a warp, a relog or a profile switch.
 */
public final class GameLaunch {
    public static final String ID = UUID.randomUUID().toString();

    private GameLaunch() {}
}

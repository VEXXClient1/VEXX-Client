package dev.vexx.client.modules;

import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.PlayerActions;

/** A module that acts on the game every tick through {@link PlayerActions}. */
public interface Tickable {
    void tick(GameSnapshot game, PlayerActions actions);

    /** Called once when the module stops being active (switched off, or no longer allowed here). Undo any changes. */
    default void deactivated(GameSnapshot game, PlayerActions actions) {}
}

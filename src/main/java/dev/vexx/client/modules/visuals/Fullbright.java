package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;

/**
 * Keeps a client-side night vision effect on the player. This class only decides what to do; the game layer
 * performs the add/remove. It never removes an effect it did not add itself (for example a real potion).
 */
public final class Fullbright extends Module {
    public enum Action { NONE, ADD, REMOVE }

    private boolean applied;

    public Fullbright() {
        super("fullbright", "Fullbright", "See clearly in the dark, in caves and at night.", Restriction.NONE, Category.VISUALS);
    }

    /** Call once per tick with whether the player currently has night vision. */
    public Action update(boolean playerHasEffect) {
        if (isEnabled()) {
            if (playerHasEffect) return Action.NONE;
            applied = true;
            return Action.ADD;
        }
        if (applied) {
            applied = false;
            return playerHasEffect ? Action.REMOVE : Action.NONE;
        }
        return Action.NONE;
    }
}

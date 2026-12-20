package dev.vexx.client.modules.movement;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.PlayerActions;
import dev.vexx.client.modules.Tickable;

/** Lets you walk up blocks without jumping. */
public final class Step extends Module implements Tickable {
    private final Setting.Num height = add(new Setting.Num("Height", "How many blocks you can step up.", 1.0, 0.6, 2.5, 0.1));

    public Step() {
        super("step", "Step", "Walk up blocks without jumping. Singleplayer and permitted servers only.",
                Restriction.PERMITTED_ONLY, Category.MOVEMENT);
    }

    @Override public void tick(GameSnapshot g, PlayerActions a) { a.setStepHeight(height.getFloat()); }

    @Override public void deactivated(GameSnapshot g, PlayerActions a) { a.setStepHeight(Float.NaN); }
}

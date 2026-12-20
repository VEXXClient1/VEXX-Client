package dev.vexx.client.modules.movement;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.PlayerActions;
import dev.vexx.client.modules.Tickable;

/** Creative-style flight (double-tap jump to fly). Singleplayer only. */
public final class Flight extends Module implements Tickable {
    private final Setting.Num speed = add(new Setting.Num("Speed", "Flying speed multiplier.", 2.0, 0.5, 10, 0.5));

    public Flight() {
        super("flight", "Flight", "Lets you fly like in creative mode. Singleplayer only.", Restriction.SINGLEPLAYER_ONLY, Category.MOVEMENT);
    }

    @Override public void tick(GameSnapshot g, PlayerActions a) { a.setFlightAllowed(true, 0.05f * speed.getFloat()); }

    @Override public void deactivated(GameSnapshot g, PlayerActions a) { a.setFlightAllowed(g.player().creative(), 0.05f); }
}

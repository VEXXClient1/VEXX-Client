package dev.vexx.client.modules.movement;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.PlayerActions;
import dev.vexx.client.modules.Tickable;

/** Sprints automatically while you walk forward. */
public final class Sprint extends Module implements Tickable {
    public Sprint() {
        super("sprint", "Sprint", "Sprints automatically while you move forward.", Restriction.NONE, Category.MOVEMENT);
    }

    @Override public void tick(GameSnapshot g, PlayerActions a) {
        var p = g.player();
        if (p.keys().forward() && !p.sneaking() && (p.food() > 6 || p.creative())) a.setSprinting(true);
    }
}

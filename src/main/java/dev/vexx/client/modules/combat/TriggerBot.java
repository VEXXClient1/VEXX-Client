package dev.vexx.client.modules.combat;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.PlayerActions;
import dev.vexx.client.game.Target;
import dev.vexx.client.modules.Tickable;

/** Attacks when your crosshair is on a target and your weapon is charged. */
public final class TriggerBot extends Module implements Tickable {
    private final KindFilter filter = new KindFilter(true, true, false);
    private final Setting.Num reach = add(new Setting.Num("Reach", "Only attack targets this close. The game's own reach still applies.", 3.0, 2, 5, 0.1));
    private final Setting.Num charge = add(new Setting.Num("Weapon charge", "Attack only when the weapon is this charged, in percent.", 90, 0, 100, 5));
    private final Setting.Num delay = add(new Setting.Num("Minimum delay", "Shortest time between attacks, in milliseconds.", 100, 0, 1000, 10));
    private long lastAttack = Long.MIN_VALUE / 2;

    public TriggerBot() {
        super("trigger_bot", "Trigger Bot", "Attacks when your crosshair is on a target. Singleplayer and permitted servers only.",
                Restriction.PERMITTED_ONLY, Category.COMBAT);
        for (Setting<?> s : filter.all()) add(s);
    }

    @Override public void tick(GameSnapshot g, PlayerActions a) {
        Target t = g.player().crosshairTarget();
        if (t == null || !filter.matches(t) || g.distanceTo(t) > reach.get()) return;
        if (g.player().attackCooldown() * 100f < charge.getFloat() || g.nowMs() - lastAttack < delay.get()) return;
        a.attack(t.id());
        a.swing();
        lastAttack = g.nowMs();
    }
}

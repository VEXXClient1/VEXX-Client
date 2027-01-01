package dev.vexx.client.modules.combat;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.PlayerActions;
import dev.vexx.client.game.Target;
import dev.vexx.client.modules.Tickable;
import java.util.Random;

/** Clicks for you at a steady rate while you hold the attack button. */
public final class AutoClicker extends Module implements Tickable {
    private final Setting.Num cps = add(new Setting.Num("CPS", "Clicks per second.", 8, 1, 20, 1));
    private final Setting.Num jitter = add(new Setting.Num("Variation", "Random variation in timing, in percent.", 15, 0, 50, 1));
    private final Setting.Bool needCharge = add(new Setting.Bool("Wait for charge", "Only hit when the weapon is charged.", true));
    private final Random random = new Random();
    private long next;
    private int clicks;

    /** Clicks made since the game started, for the tests. */
    public int clicks() { return clicks; }

    public AutoClicker() {
        super("auto_clicker", "Auto Clicker", "Clicks for you while you hold attack. Singleplayer and permitted servers only.",
                Restriction.PERMITTED_ONLY, Category.COMBAT);
    }

    @Override public void tick(GameSnapshot g, PlayerActions a) {
        if (!g.player().keys().attack()) {
            next = 0;
            return;
        }
        long now = g.nowMs();
        if (next == 0) next = now;
        if (now < next) return;
        Target t = g.player().crosshairTarget();
        if (t != null && (!needCharge.get() || g.player().attackCooldown() >= 0.9f)) a.attack(t.id());
        a.swing();
        clicks++;
        double base = 1000.0 / cps.get();
        double j = jitter.get() / 100.0;
        // Count from when this click was due, not from the tick that noticed it, or ticks of 50 ms slow the rate down.
        next = Math.max(next, now - 49) + Math.round(base * (1.0 + (random.nextDouble() * 2 - 1) * j));
    }
}

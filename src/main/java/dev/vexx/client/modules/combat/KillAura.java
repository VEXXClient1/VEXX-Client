package dev.vexx.client.modules.combat;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.PlayerActions;
import dev.vexx.client.game.Target;
import dev.vexx.client.modules.Tickable;

/** Attacks the nearest target in reach whenever your weapon is charged. */
public final class KillAura extends Module implements Tickable {
    private final KindFilter filter = new KindFilter(false, true, false);
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest target, in blocks.", 3.5, 2, 6, 0.1));
    private final Setting.Num charge = add(new Setting.Num("Weapon charge", "Attack only when the weapon is this charged, in percent.", 90, 0, 100, 5));
    private final Setting.Bool face = add(new Setting.Bool("Face target", "Turn to look at the target before hitting.", true));

    public KillAura() {
        super("kill_aura", "Kill Aura", "Automatically attacks the nearest target in reach. Singleplayer and permitted servers only.",
                Restriction.PERMITTED_ONLY, Category.COMBAT);
        for (Setting<?> s : filter.all()) add(s);
    }

    @Override public void tick(GameSnapshot g, PlayerActions a) {
        Target t = Targeting.nearest(g, filter, range.get());
        if (t == null) return;
        if (face.get()) {
            float[] want = AimMath.anglesTo(g.camX(), g.camY(), g.camZ(), t.x(), Targeting.aimY(t), t.z());
            a.setRotation(want[0], want[1]);
        }
        if (g.player().attackCooldown() * 100f < charge.getFloat()) return;
        a.attack(t.id());
        a.swing();
    }
}

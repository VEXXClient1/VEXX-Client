package dev.vexx.client.modules.combat;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.PlayerActions;
import dev.vexx.client.game.Target;
import dev.vexx.client.modules.Tickable;

/** Gently turns your view toward the target nearest your crosshair. Singleplayer or permitted servers only. */
public final class AimAssist extends Module implements Tickable {
    private final KindFilter filter = new KindFilter(true, true, false);
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest target, in blocks.", 4.5, 2, 8, 0.1));
    private final Setting.Num speed = add(new Setting.Num("Speed", "Most degrees turned per tick.", 5, 0.5, 20, 0.5));
    private final Setting.Num cone = add(new Setting.Num("View cone", "Only targets within this many degrees of your crosshair.", 45, 5, 180, 5));
    private final Setting.Bool onlyAttacking = add(new Setting.Bool("Only while attacking", "Assist only while the attack button is held.", true));

    public AimAssist() {
        super("aim_assist", "Aim Assist", "Smoothly turns your aim toward nearby targets. Singleplayer and permitted servers only.",
                Restriction.PERMITTED_ONLY, Category.COMBAT);
        for (Setting<?> s : filter.all()) add(s);
    }

    @Override public void tick(GameSnapshot g, PlayerActions a) {
        if (onlyAttacking.get() && !g.player().keys().attack()) return;
        Target t = Targeting.nearestToCrosshair(g, filter, range.get(), cone.get());
        if (t == null) return;
        float[] want = AimMath.anglesTo(g.camX(), g.camY(), g.camZ(), t.x(), Targeting.aimY(t), t.z());
        float step = speed.getFloat();
        a.setRotation(AimMath.approach(g.yaw(), want[0], step), AimMath.approach(g.pitch(), want[1], step * 0.6f));
    }
}

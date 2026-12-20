package dev.vexx.client.modules.combat;

import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Target;

public final class Targeting {
    private Targeting() {}

    /** Where to aim on a target: upper chest, so hits land reliably. */
    public static double aimY(Target t) { return t.y() + t.height() * 0.85; }

    /** The matching target closest to where you are already looking, within range and a view cone. */
    public static Target nearestToCrosshair(GameSnapshot g, KindFilter f, double range, double maxAngle) {
        Target best = null;
        double bestAngle = Double.MAX_VALUE;
        for (Target t : g.targets()) {
            if (!f.matches(t) || g.distanceTo(t) > range) continue;
            float[] want = AimMath.anglesTo(g.camX(), g.camY(), g.camZ(), t.x(), aimY(t), t.z());
            float angle = AimMath.between(g.yaw(), g.pitch(), want[0], want[1]);
            if (angle <= maxAngle && angle < bestAngle) {
                bestAngle = angle;
                best = t;
            }
        }
        return best;
    }

    public static Target nearest(GameSnapshot g, KindFilter f, double range) {
        Target best = null;
        double bestD = Double.MAX_VALUE;
        for (Target t : g.targets()) {
            double d = g.distanceTo(t);
            if (f.matches(t) && d <= range && d < bestD) {
                bestD = d;
                best = t;
            }
        }
        return best;
    }
}

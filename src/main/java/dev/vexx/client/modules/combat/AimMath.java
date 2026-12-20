package dev.vexx.client.modules.combat;

/** Angle maths in Minecraft's convention: yaw 0 faces +Z, 90 faces -X; positive pitch looks down. */
public final class AimMath {
    private AimMath() {}

    public static float wrap(float degrees) {
        float d = degrees % 360f;
        if (d >= 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    /** {yaw, pitch} that looks from (fx, fy, fz) at (tx, ty, tz). */
    public static float[] anglesTo(double fx, double fy, double fz, double tx, double ty, double tz) {
        double dx = tx - fx, dy = ty - fy, dz = tz - fz;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        return new float[]{yaw, pitch};
    }

    /** Moves cur toward target by at most maxStep degrees, taking the short way round. */
    public static float approach(float cur, float target, float maxStep) {
        float d = wrap(target - cur);
        if (Math.abs(d) <= maxStep) return cur + d;
        return cur + Math.signum(d) * maxStep;
    }

    /** Rough angular distance between two look directions, in degrees. */
    public static float between(float yaw1, float pitch1, float yaw2, float pitch2) {
        float dy = wrap(yaw1 - yaw2), dp = pitch1 - pitch2;
        return (float) Math.sqrt(dy * dy + dp * dp);
    }
}

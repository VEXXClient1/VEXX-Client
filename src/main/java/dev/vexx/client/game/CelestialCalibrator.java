package dev.vexx.client.game;

/**
 * Moves the sun, moon and star angles to a different time of day without knowing the game's angle unit.
 *
 * Minecraft 1.21.11 computes those angles from its own timeline. Whether they are radians, degrees or a fraction of a
 * turn could not be checked without running the game, so this learns the rate from the game's own values: it watches
 * how far the angle moves per tick while the clock runs, then shifts by that rate times the time difference. Until it
 * has seen the clock move it leaves the angle alone. It assumes the angle is linear in time, which is not verified.
 */
public final class CelestialCalibrator {
    private boolean have;
    private long lastTick;
    private float lastAngle;
    private double slope;       // angle units per tick
    private boolean calibrated;

    /** Feed the game's own (unmodified) angle with the real time of day. */
    public void observe(long realTick, float angle) {
        if (have) {
            long dt = realTick - lastTick;
            if (dt >= 20 && dt <= 600) {
                double s = (angle - lastAngle) / (double) dt;
                // A wrap-around or a time jump gives a nonsense slope; the sun only ever moves one way and slowly.
                if (s > 0 && s < 1.0) {
                    slope = calibrated ? slope + (s - slope) * 0.5 : s;
                    calibrated = true;
                }
                lastTick = realTick;
                lastAngle = angle;
            } else if (dt < 0 || dt > 600) {
                lastTick = realTick;
                lastAngle = angle;
            }
        } else {
            have = true;
            lastTick = realTick;
            lastAngle = angle;
        }
    }

    public boolean isCalibrated() { return calibrated; }

    /** The angle at {@code fakeTick}, given the game's angle at {@code realTick}. Unchanged until calibrated. */
    public float shifted(float angle, long realTick, long fakeTick) {
        if (!calibrated) return angle;
        long diff = Math.floorMod(fakeTick - realTick + 12000L, 24000L) - 12000L; // shortest way round, in ticks
        return (float) (angle + slope * diff);
    }

    public void reset() { have = false; calibrated = false; }
}

package dev.vexx.client.game;

/**
 * The sun, moon and star angles Minecraft 1.21.11 uses, in radians, as a function of the time of day.
 *
 * This formula was not guessed: the in-game test read the game's own angles at eleven known times (see STATUS.md) and
 * this reproduces them. The sun is at 0 at tick 6000 (noon) and pi at 18000 (midnight), the moon is always the sun plus
 * pi, and the star field turns with the sun. The curve is not linear: vanilla eases the sun at dawn and dusk.
 */
public final class CelestialMath {
    private CelestialMath() {}

    /** Sun angle in radians for a time of day in ticks (any value; it wraps every 24000). */
    public static float sun(double ticks) {
        double p = ticks / 24000.0 - 0.25;
        p -= Math.floor(p);
        double eased = 1.0 - (Math.cos(p * Math.PI) + 1.0) / 2.0;
        double f = p + (eased - p) / 3.0;
        return (float) (f * 2.0 * Math.PI);
    }

    public static float moon(double ticks) { return sun(ticks) + (float) Math.PI; }

    public static float star(double ticks) { return sun(ticks); }
}

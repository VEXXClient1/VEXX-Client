package dev.vexx.client.visual;

import dev.vexx.client.game.CelestialCalibrator;
import dev.vexx.client.modules.visuals.CustomSkies;
import dev.vexx.client.modules.visuals.TimeChanger;
import dev.vexx.client.util.ColorUtil;

/**
 * The one place the game layer asks about sky colours, star brightness and celestial angles.
 * It combines Sky Mod (a colour preset) and Time Changer (a fixed time of day) and holds no Minecraft types,
 * so it is tested here. The mixins only pass the game's own values in and write the answer back.
 */
public final class SkyDirector {
    private final CustomSkies skies;
    private final TimeChanger time;
    private final CelestialCalibrator sun = new CelestialCalibrator(), moon = new CelestialCalibrator(), star = new CelestialCalibrator();

    public SkyDirector(CustomSkies skies, TimeChanger time) {
        this.skies = skies;
        this.time = time;
    }

    /** True when something here wants to change the sky this frame. */
    public boolean active() { return skies.isEnabled() || time.isEnabled(); }

    /** The time of day the sky should show. */
    public long dayTicks(long real) { return time.apply(real); }

    // The Time Changer alone has no colours of its own, so it borrows the Clear day curve, which follows the clock.
    private SkyPreset.Sample clock(long real) { return SkyPreset.CLEAR_DAY.sample(dayTicks(real)); }

    private int timeOnly(int vanilla, int custom) { return ColorUtil.withAlpha(custom, ColorUtil.a(vanilla)); }

    public int zenith(int vanilla, long real, long now) {
        if (skies.isEnabled()) return skies.zenith(vanilla, dayTicks(real), now);
        return time.isEnabled() ? timeOnly(vanilla, clock(real).zenith()) : vanilla;
    }

    public int horizon(int vanilla, long real, long now) {
        if (skies.isEnabled()) return skies.horizon(vanilla, dayTicks(real), now);
        return time.isEnabled() ? timeOnly(vanilla, clock(real).horizon()) : vanilla;
    }

    public int cloud(int vanilla, long real, long now) {
        if (skies.isEnabled()) return skies.cloud(vanilla, dayTicks(real), now);
        return time.isEnabled() ? timeOnly(vanilla, clock(real).cloud()) : vanilla;
    }

    public int sunriseSunset(int vanilla, long real, long now) {
        if (skies.isEnabled()) return skies.sunriseSunset(vanilla, dayTicks(real), now);
        if (!time.isEnabled()) return vanilla;
        // Glow strength follows the fake clock: strong near sunrise and sunset, none at noon or midnight.
        SkyPreset.Sample s = clock(real);
        int a = Math.round(255 * Math.max(0f, Math.min(1f, s.glowAmount())));
        return ColorUtil.withAlpha(SkyPreset.CLEAR_DAY.glow(), a);
    }

    /** Star brightness: with a fixed time it follows that time (the game's own brightest is 0.5). */
    public float starBrightness(float vanilla, long real) {
        return time.isEnabled() ? 0.5f * (1f - clock(real).daylight()) : vanilla;
    }

    /** The observe calls must see the game's own values, so call this before the angles are overwritten. */
    public volatile float rawSun, rawMoon, rawStar;
    public volatile long rawTick;

    public void observeAngles(long real, float sunAngle, float moonAngle, float starAngle) {
        rawSun = sunAngle; rawMoon = moonAngle; rawStar = starAngle; rawTick = real;
        sun.observe(real, sunAngle);
        moon.observe(real, moonAngle);
        star.observe(real, starAngle);
    }

    public float sunAngle(float vanilla, long real) { return time.isEnabled() ? sun.shifted(vanilla, real, time.apply(real)) : vanilla; }
    public float moonAngle(float vanilla, long real) { return time.isEnabled() ? moon.shifted(vanilla, real, time.apply(real)) : vanilla; }
    public float starAngle(float vanilla, long real) { return time.isEnabled() ? star.shifted(vanilla, real, time.apply(real)) : vanilla; }

    /** True once the angle unit has been learned, so the sun and moon really move with Time Changer. */
    public boolean anglesCalibrated() { return sun.isCalibrated(); }
}

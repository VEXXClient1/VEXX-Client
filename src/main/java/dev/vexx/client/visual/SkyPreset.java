package dev.vexx.client.visual;

import dev.vexx.client.util.ColorUtil;
import java.util.List;

/**
 * A sky colour scheme. {@link #sample(long, float)} turns the world time (and a running clock for animated
 * presets) into the zenith, horizon and cloud colours. Pure maths: the Sky Mod module feeds the result to the
 * renderer and blends between presets with {@link dev.vexx.client.util.Smooth.Colour}.
 *
 * Two kinds of preset exist. The classic ones follow the time of day, including a sunrise/sunset glow. The four
 * scene presets (Sunset, Aurora, Nebula, Lightning) animate slowly and keep their own mood, but also follow the
 * time of day: Aurora and Nebula are strongest at night, Sunset at dawn and dusk, Lightning by day. Every colour is muted on purpose: no neon.
 */
public record SkyPreset(String name, int dayZenith, int dayHorizon, int nightZenith, int nightHorizon,
                        int glow, float glowStrength, int dayCloud, int nightCloud,
                        Style style, float lockedDaylight, String description) {

    /** How a preset animates. NONE means it simply follows the time of day. */
    public enum Style { NONE, SUNSET, AURORA, NEBULA, LIGHTNING }

    /**
     * @param daylight   0 (night) to 1 (day)
     * @param glowAmount 0 to 1, peaks at sunrise and sunset
     * @param flash      0 to 1, a lightning strike happening right now (only the Lightning preset ever sets it)
     * @param flashColor the colour the sky is pushed toward while {@code flash} is above zero
     */
    public record Sample(int zenith, int horizon, int cloud, float daylight, float glowAmount, float flash, int flashColor) {}

    /** The classic constructor: a preset that follows the time of day. */
    public SkyPreset(String name, int dayZenith, int dayHorizon, int nightZenith, int nightHorizon,
                     int glow, float glowStrength, int dayCloud, int nightCloud) {
        this(name, dayZenith, dayHorizon, nightZenith, nightHorizon, glow, glowStrength, dayCloud, nightCloud,
                Style.NONE, -1f, "Follows the time of day, with a glow at sunrise and sunset.");
    }

    // ---- scene presets (hold one look, animate slowly) ----

    public static final SkyPreset SUNSET = new SkyPreset("Sunset",
            0xFF2E2A5E, 0xFFE07B3F, 0xFF2E2A5E, 0xFFE07B3F, 0xFFC4577A, 1.0f, 0xFFF2B27A, 0xFFF2B27A,
            Style.SUNSET, 1f, "Golden hour: indigo overhead, burning orange and rose, strongest at dawn and dusk, hazy blue at noon.");

    public static final SkyPreset AURORA = new SkyPreset("Aurora",
            0xFF06262B, 0xFF14503F, 0xFF06262B, 0xFF14503F, 0xFF3FA98A, 0.8f, 0xFF1F3A44, 0xFF1F3A44,
            Style.AURORA, 1f, "Jade and violet polar light drifting across the sky, brightest at night and pale at noon.");

    public static final SkyPreset NEBULA = new SkyPreset("Nebula",
            0xFF1B0B45, 0xFF3A1A6E, 0xFF1B0B45, 0xFF3A1A6E, 0xFF8A3E96, 0.7f, 0xFF3A2766, 0xFF3A2766,
            Style.NEBULA, 1f, "Deep space: indigo with slow magenta and blue clouds of colour, strongest at night.");

    public static final SkyPreset LIGHTNING = new SkyPreset("Lightning",
            0xFF3A4556, 0xFF7A879A, 0xFF3A4556, 0xFF7A879A, 0xFF8FA2C4, 0.5f, 0xFF98A3B5, 0xFF98A3B5,
            Style.LIGHTNING, 1f, "A heavy storm that darkens toward night. Distant strikes light the whole sky for a moment (can be turned off).");

    // ---- classic presets (follow the time of day) ----

    public static final SkyPreset AMETHYST_DUSK = new SkyPreset("Amethyst dusk",
            0xFF5B3FA8, 0xFFB48CF0, 0xFF07030F, 0xFF2A1250, 0xFFFF7AC8, 0.9f, 0xFFE6D8FF, 0xFF3A2466);

    public static final SkyPreset VOID = new SkyPreset("Void",
            0xFF14101F, 0xFF2B2140, 0xFF000000, 0xFF0B0714, 0xFF6A2BD9, 0.5f, 0xFF2E2745, 0xFF120D1E);

    public static final SkyPreset NEON_NIGHT = new SkyPreset("Neon night",
            0xFF1B1243, 0xFF7A3CFF, 0xFF03010A, 0xFF3B0F7A, 0xFFFF2E93, 1.0f, 0xFFB58CFF, 0xFF2B1260);

    public static final SkyPreset SMOKE = new SkyPreset("Smoke",
            0xFF3A3A44, 0xFF8A8A98, 0xFF050507, 0xFF1A1A22, 0xFFB09AD8, 0.6f, 0xFFC8C8D4, 0xFF2A2A34);

    public static final SkyPreset CLEAR_DAY = new SkyPreset("Clear day",
            0xFF4E8FE0, 0xFFBFDDF7, 0xFF050914, 0xFF121B33, 0xFFFF9F5A, 0.8f, 0xFFFFFFFF, 0xFF2A3350);

    /** The four scene presets first, then the classics. */
    public static final List<SkyPreset> ALL = List.of(SUNSET, AURORA, NEBULA, LIGHTNING,
            AMETHYST_DUSK, VOID, NEON_NIGHT, SMOKE, CLEAR_DAY);

    public static SkyPreset byName(String name) {
        for (SkyPreset p : ALL) if (p.name.equals(name)) return p;
        return AMETHYST_DUSK;
    }

    public static String[] names() {
        return ALL.stream().map(SkyPreset::name).toArray(String[]::new);
    }

    /** True for the presets that hold one look instead of following the clock. */
    public boolean isScene() { return style != Style.NONE; }

    /** @param dayTicks Minecraft time of day: 0 sunrise, 6000 noon, 12000 sunset, 18000 midnight (wraps every 24000). */
    public Sample sample(long dayTicks) { return sample(dayTicks, 0f); }

    /**
     * @param dayTicks as above; ignored by scene presets
     * @param seconds  a running clock that drives the slow animation of scene presets; ignored by classics
     */
    public Sample sample(long dayTicks, float seconds) {
        if (style != Style.NONE) return scene(dayTicks, seconds);

        double t = ((dayTicks % 24000L) + 24000L) % 24000L;
        double sunHeight = Math.sin(t / 24000.0 * 2.0 * Math.PI);
        float day = smoothstep(-0.15f, 0.25f, (float) sunHeight);
        float gl = (float) Math.exp(-Math.pow(sunHeight / 0.2, 2)) * glowStrength;

        int zenith = ColorUtil.lerp(nightZenith, dayZenith, day);
        zenith = ColorUtil.lerp(zenith, glow, gl * 0.18f);
        int horizon = ColorUtil.lerp(nightHorizon, dayHorizon, day);
        horizon = ColorUtil.lerp(horizon, glow, gl);
        int cloud = ColorUtil.lerp(nightCloud, dayCloud, day);
        cloud = ColorUtil.lerp(cloud, glow, gl * 0.5f);
        return new Sample(zenith, horizon, cloud, day, gl, 0f, 0);
    }

    // ---- scene animation ----

    private static final int AURORA_GREEN = 0xFF3FA98A, AURORA_VIOLET = 0xFF6B54B5;
    private static final int NEBULA_MAGENTA = 0xFF8A3E96, NEBULA_BLUE = 0xFF2F5BB0;
    private static final int SUNSET_INDIGO = 0xFF4A3470, SUNSET_ROSE = 0xFFC4577A;
    private static final int STORM_DARK = 0xFF2A3342, FLASH_COLOUR = 0xFFDDE6FF;

    /** A slow wave between 0 and 1. {@code period} is in seconds, {@code phase} shifts it. */
    private static float wave(float seconds, float period, float phase) {
        return 0.5f + 0.5f * (float) Math.sin(seconds * (2.0 * Math.PI / period) + phase);
    }

    private Sample scene(long dayTicks, float seconds) {
        int zenith = dayZenith, horizon = dayHorizon, cloud = dayCloud;
        float glowAmount = glowStrength, flash = 0f;
        switch (style) {
            case AURORA -> {
                float a = wave(seconds, 20f, 0f), b = wave(seconds, 33f, 2.1f), c = wave(seconds, 13f, 4f);
                zenith = ColorUtil.lerp(ColorUtil.lerp(dayZenith, AURORA_VIOLET, 0.30f * b), AURORA_GREEN, 0.05f + 0.15f * a); // dark overhead, the colour sits low
                horizon = ColorUtil.lerp(ColorUtil.lerp(dayHorizon, AURORA_GREEN, 0.50f + 0.40f * a), AURORA_VIOLET, 0.25f * c);
                cloud = ColorUtil.lerp(dayCloud, AURORA_GREEN, 0.25f * a);
                glowAmount = 0.4f + 0.4f * a;
            }
            case NEBULA -> {
                float a = wave(seconds, 30f, 0f), b = wave(seconds, 48f, 1.3f), c = wave(seconds, 22f, 3.1f);
                zenith = ColorUtil.lerp(ColorUtil.lerp(dayZenith, NEBULA_BLUE, 0.28f * a), NEBULA_MAGENTA, 0.22f * b);
                horizon = ColorUtil.lerp(ColorUtil.lerp(dayHorizon, NEBULA_MAGENTA, 0.45f + 0.35f * b), NEBULA_BLUE, 0.25f * c);
                cloud = ColorUtil.lerp(dayCloud, NEBULA_MAGENTA, 0.30f * b);
                glowAmount = 0.4f + 0.3f * b;
            }
            case SUNSET -> {
                float breath = wave(seconds, 25f, 0f);
                zenith = ColorUtil.lerp(dayZenith, SUNSET_INDIGO, 0.30f * breath);
                horizon = ColorUtil.lerp(dayHorizon, SUNSET_ROSE, 0.35f + 0.30f * breath);
                glowAmount = 0.85f + 0.15f * breath;
            }
            case LIGHTNING -> {
                float roll = wave(seconds, 16f, 0f);
                zenith = ColorUtil.lerp(dayZenith, STORM_DARK, 0.40f * roll);
                horizon = ColorUtil.lerp(dayHorizon, STORM_DARK, 0.20f * roll);
                flash = flash(seconds);
            }
            default -> { }
        }
        // Time of day: the scene look is blended with a daytime and a night-time version of the same mood.
        double t = ((dayTicks % 24000L) + 24000L) % 24000L;
        double sunHeight = Math.sin(t / 24000.0 * 2.0 * Math.PI);
        float day = smoothstep(-0.15f, 0.25f, (float) sunHeight);
        float twilight = (float) Math.exp(-Math.pow(sunHeight / 0.2, 2));
        float w; // how much of the scene look is kept
        int[] dl, nl; // daytime and night-time versions (zenith, horizon, cloud)
        switch (style) {
            case SUNSET -> { dl = SUNSET_DAY; nl = SUNSET_NIGHT; w = 0.45f + 0.55f * twilight; }
            case AURORA -> { dl = AURORA_DAY; nl = null; w = 0.35f + 0.65f * (1f - day); }
            case NEBULA -> { dl = NEBULA_DAY; nl = null; w = 0.35f + 0.65f * (1f - day); }
            default -> { dl = null; nl = STORM_NIGHT; w = 0.4f + 0.6f * day; } // Lightning: the storm look by day, a darker one at night
        }
        int[] sc = {zenith, horizon, cloud};
        int[] out = new int[3];
        for (int i = 0; i < 3; i++) {
            int base;
            if (dl == null) base = nl[i];                               // Lightning: night is the base, day is the scene itself
            else if (nl == null) base = dl[i];                          // Aurora/Nebula: day base, night is the scene itself
            else base = ColorUtil.lerp(nl[i], dl[i], day);              // Sunset: three-way
            out[i] = ColorUtil.lerp(base, sc[i], w);
        }
        return new Sample(out[0], out[1], out[2], day, glowAmount, flash, FLASH_COLOUR);
    }

    // daytime / night-time versions of each scene (zenith, horizon, cloud), all muted
    private static final int[] SUNSET_DAY = {0xFF4F78B8, 0xFFE8B880, 0xFFF4DDBA};
    private static final int[] SUNSET_NIGHT = {0xFF0E0C24, 0xFF4A2650, 0xFF4A3A60};
    private static final int[] AURORA_DAY = {0xFF3D7A86, 0xFF9CCFC0, 0xFFD8EEE8};
    private static final int[] NEBULA_DAY = {0xFF4A56A8, 0xFFB48CC8, 0xFFE0D0F0};
    private static final int[] STORM_NIGHT = {0xFF0C1018, 0xFF2A3140, 0xFF3A4252};

    // ---- lightning schedule ----

    /** Length of one strike window in seconds. At most one strike (a short double flash) happens per window. */
    static final double STRIKE_WINDOW = 5.5;

    /**
     * Brightness (0 to 1) of the lightning at a moment in time. Deterministic, so every call for the same moment
     * agrees. A strike is a quick rise, a fast fade and a weaker second flash; strikes are always at least 2.5
     * seconds apart, so there are never more than two flashes in any one second (the common limit for
     * photosensitive viewers) and roughly one window in four is quiet.
     */
    public static float flash(double seconds) {
        long idx = (long) Math.floor(seconds / STRIKE_WINDOW);
        float best = 0f;
        for (long w = idx - 1; w <= idx; w++) {
            long h = mix(w * 0x9E3779B97F4A7C15L + 0x1234ABCDL);
            if (unit(h) > 0.72) continue; // a quiet window
            double offset = 0.4 + unit(mix(h)) * 3.0;
            best = Math.max(best, bolt(seconds - (w * STRIKE_WINDOW + offset)));
        }
        return best;
    }

    private static float bolt(double dt) {
        if (dt < 0) return 0f;
        float main = dt < 0.03 ? (float) (dt / 0.03) : (float) Math.exp(-(dt - 0.03) / 0.09);
        double d2 = dt - 0.26;
        float second = d2 < 0 ? 0f : 0.6f * (d2 < 0.03 ? (float) (d2 / 0.03) : (float) Math.exp(-(d2 - 0.03) / 0.16));
        return Math.min(1f, Math.max(main, second));
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static double unit(long h) { return (h >>> 11) * (1.0 / (1L << 53)); }

    private static float smoothstep(float e0, float e1, float x) {
        float t = ColorUtil.clamp01((x - e0) / (e1 - e0));
        return t * t * (3f - 2f * t);
    }
}

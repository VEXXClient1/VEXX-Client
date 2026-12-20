import dev.vexx.client.core.PlayEnvironment;
import dev.vexx.client.game.CelestialCalibrator;
import dev.vexx.client.modules.ModuleRegistry;
import dev.vexx.client.modules.visuals.CustomSkies;
import dev.vexx.client.modules.visuals.TimeChanger;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.SkyDirector;

/** Time Changer, the sky director that combines it with Sky Mod, the angle calibrator, and Custom Models' replace rule. */
public class TimeTest {
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }
    static int lum(int c) { return ColorUtil.r(c) + ColorUtil.g(c) + ColorUtil.b(c); }
    static final int VANILLA = 0xFF78A7FF;

    public static void main(String[] a) {
        CustomSkies skies = new CustomSkies();
        TimeChanger time = new TimeChanger();
        SkyDirector d = new SkyDirector(skies, time);
        long real = 3000, now = System.nanoTime();

        check("both modules off: nothing is active", !d.active());
        check("both off: colours pass through", d.zenith(VANILLA, real, now) == VANILLA && d.horizon(VANILLA, real, now) == VANILLA
                && d.cloud(VANILLA, real, now) == VANILLA && d.sunriseSunset(0x80FFAA33, real, now) == 0x80FFAA33);
        check("both off: stars and angles pass through", d.starBrightness(0.3f, real) == 0.3f && d.sunAngle(12f, real) == 12f);

        time.setEnabled(true);
        check("time changer on: active", d.active());
        time.time.set(6000.0);
        int noon = d.zenith(VANILLA, real, now);
        float noonStars = d.starBrightness(0f, real);
        time.time.set(18000.0);
        int midnight = d.zenith(VANILLA, real, now);
        float midStars = d.starBrightness(0f, real);
        check("noon sky is much brighter than midnight sky", lum(noon) > lum(midnight) + 200);
        check("stars are out at midnight and gone at noon", midStars > 0.4f && noonStars < 0.02f);
        check("the game's alpha is kept", ColorUtil.a(noon) == 255 && ColorUtil.a(d.zenith(0x80102030, real, now)) == 0x80);
        check("the horizon follows the fixed time too", lum(d.horizon(VANILLA, real, now)) < lum(VANILLA));
        time.time.set(6000.0);
        int dayHorizon = lum(d.horizon(VANILLA, real, now));
        time.time.set(18000.0);
        check("horizon: day brighter than night", dayHorizon > lum(d.horizon(VANILLA, real, now)) + 100);
        time.time.set(12000.0); // sunset
        int dusk = ColorUtil.a(d.sunriseSunset(0, real, now));
        time.time.set(6000.0);
        int noonGlow = ColorUtil.a(d.sunriseSunset(0, real, now));
        check("sunset glow is strong at dusk and absent at noon", dusk > 100 && noonGlow < 10);
        check("real time does not matter while the time is fixed", d.zenith(VANILLA, 0, now) == d.zenith(VANILLA, 15000, now));

        time.setEnabled(false);
        skies.setEnabled(true);
        skies.preset.set("Sunset");
        int viaDirector = d.zenith(VANILLA, real, now);
        check("sky mod alone: the director gives the sky mod's colour", viaDirector != VANILLA && ColorUtil.a(viaDirector) == 255);
        time.setEnabled(true);
        time.time.set(18000.0);
        skies.preset.set("Clear day");
        long t0 = System.nanoTime();
        int clearNight = 0;
        for (int i = 0; i < 400; i++) clearNight = d.zenith(VANILLA, real, t0 += 50_000_000L); // 20 s at 20 fps, past the colour transition
        time.time.set(6000.0);
        int clearNoon = 0;
        for (int i = 0; i < 400; i++) clearNoon = d.zenith(VANILLA, real, t0 += 50_000_000L);
        check("sky mod classic preset follows Time Changer's time", lum(clearNoon) > lum(clearNight) + 150);
        time.setEnabled(false);
        skies.setEnabled(false);

        // ---- calibrator ----
        for (double unit : new double[]{360.0, 2 * Math.PI, 1.0}) {
            CelestialCalibrator c = new CelestialCalibrator();
            double perTick = unit / 24000.0;
            for (long t = 5000; t <= 5400; t += 20) c.observe(t, (float) (perTick * t));
            long r = 5400;
            float truth = (float) (perTick * 9000);
            float got = c.shifted((float) (perTick * r), r, 9000);
            check("calibrator learns a full turn of " + (unit == 1.0 ? "1" : unit > 7 ? "360" : "2pi") + " and shifts to the right angle",
                    c.isCalibrated() && Math.abs(got - truth) < unit * 0.002);
        }
        CelestialCalibrator u = new CelestialCalibrator();
        check("not calibrated: the angle is left alone", u.shifted(5f, 100, 6000) == 5f && !u.isCalibrated());
        u.observe(1000, 1f); u.observe(1000, 1f); u.observe(1005, 1f);
        check("a frozen clock never calibrates", !u.isCalibrated());
        CelestialCalibrator w = new CelestialCalibrator();
        w.observe(1000, 10f); w.observe(1100, 3f); // angle went backwards: wrap or jump
        check("an angle that jumps backwards is ignored", !w.isCalibrated());
        CelestialCalibrator s = new CelestialCalibrator();
        for (long t = 100; t <= 500; t += 20) s.observe(t, (float) (0.015 * t));
        float fwd = s.shifted(0.015f * 500, 500, 500 + 11000), back = s.shifted(0.015f * 500, 500, 500 - 11000);
        check("it shifts the short way round the clock", Math.abs(fwd - (0.015f * 500 + 0.015f * 11000)) < 0.05f && Math.abs(back - (0.015f * 500 - 0.015f * 11000)) < 0.05f);
        long wrapReal = 23000, wrapFake = 1000;
        check("past midnight wraps correctly (+2000 ticks, not -22000)", Math.abs(s.shifted(10f, wrapReal, wrapFake) - (10f + 0.015f * 2000)) < 0.05f);

        // ---- director angles end to end ----
        SkyDirector d2 = new SkyDirector(skies, time);
        for (long t = 5000; t <= 5400; t += 20) d2.observeAngles(t, 0.02f * t, 0.02f * t + 1f, 0.02f * t + 2f);
        check("angles are not touched while Time Changer is off", d2.sunAngle(7f, 5400) == 7f);
        time.setEnabled(true);
        time.time.set(8000.0);
        check("sun angle moves to the fixed time once calibrated", d2.anglesCalibrated() && Math.abs(d2.sunAngle(0.02f * 5400, 5400) - 0.02f * 8000) < 0.05f);
        check("moon and star angles shift the same amount", Math.abs(d2.moonAngle(0.02f * 5400 + 1f, 5400) - (0.02f * 8000 + 1f)) < 0.05f
                && Math.abs(d2.starAngle(0.02f * 5400 + 2f, 5400) - (0.02f * 8000 + 2f)) < 0.05f);
        time.setEnabled(false);

        // ---- Custom Models replaces vanilla players only when it should ----
        ModuleRegistry reg = new ModuleRegistry();
        PlayEnvironment single = new PlayEnvironment() { public boolean isSingleplayer() { return true; } public boolean isExplicitlyPermitted() { return false; } };
        PlayEnvironment server = new PlayEnvironment() { public boolean isSingleplayer() { return false; } public boolean isExplicitlyPermitted() { return false; } };
        PlayEnvironment permitted = new PlayEnvironment() { public boolean isSingleplayer() { return false; } public boolean isExplicitlyPermitted() { return true; } };
        check("custom models off: vanilla players are never hidden", !reg.customModels.isActive(single));
        reg.customModels.setEnabled(true);
        check("on in singleplayer: replaces a nearby player", reg.customModels.isActive(single) && reg.customModels.replaces(10));
        check("on, far outside its range: the player keeps the normal look", !reg.customModels.replaces(500));
        check("on a normal server: nothing is hidden", !reg.customModels.isActive(server));
        check("on a permitted server: replaces again", reg.customModels.isActive(permitted));

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails != 0) System.exit(1);
    }
}

import dev.vexx.client.core.PlayEnvironment;
import dev.vexx.client.game.CelestialMath;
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

        // ---- celestial angles: values measured from the real 1.21.11 game ----
        double[][] measured = {{0, 4.9283056}, {1000, 5.1931524}, {3000, 5.679277}, {6000, 0.0}, {9000, 0.60390866}, {12000, 1.3548797},
                {13000, 1.6322974}, {14000, 1.9205633}, {18000, 3.1415927}, {22000, 4.3626223}, {23000, 4.650888}};
        double worst = 0;
        for (double[] m : measured) {
            double got = CelestialMath.sun(m[0]);
            double err = Math.abs(got - m[1]);
            if (m[0] == 6000) err = Math.min(err, Math.abs(got - 2 * Math.PI));
            worst = Math.max(worst, err);
        }
        check("sun angle formula matches all 11 values read from the real game (worst error " + String.format("%.4f", worst) + " rad)", worst < 0.01);
        check("moon is the sun plus pi, and stars follow the sun", Math.abs(CelestialMath.moon(3000) - CelestialMath.sun(3000) - Math.PI) < 1e-4 && CelestialMath.star(7000) == CelestialMath.sun(7000));
        SkyDirector d2 = new SkyDirector(skies, time);
        check("angles are not touched while Time Changer is off", d2.sunAngle(7f, 5400) == 7f);
        time.setEnabled(true);
        time.time.set(18000.0);
        check("Time Changer midnight puts the sun straight down and the moon straight up", Math.abs(d2.sunAngle(0f, 5400) - Math.PI) < 0.01 && Math.abs(Math.cos(d2.moonAngle(0f, 5400)) - 1.0) < 0.01);
        time.time.set(6000.0);
        check("Time Changer noon puts the sun straight up", Math.cos(d2.sunAngle(1f, 5400)) > 0.999);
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

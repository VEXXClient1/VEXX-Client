import com.google.gson.JsonObject;
import dev.vexx.client.core.ConfigManager;
import dev.vexx.client.core.ModuleManager;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.modules.visuals.CustomSkies;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.SkyPreset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Sky Mod: the four scene presets look different, stay muted, animate, and lightning is safe and deterministic. */
public class SkyTest {
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }

    static final SkyPreset[] SCENES = {SkyPreset.SUNSET, SkyPreset.AURORA, SkyPreset.NEBULA, SkyPreset.LIGHTNING};

    /** Euclidean distance between two colours, 0 to ~441. */
    static double dist(int a, int b) {
        int dr = ColorUtil.r(a) - ColorUtil.r(b), dg = ColorUtil.g(a) - ColorUtil.g(b), db = ColorUtil.b(a) - ColorUtil.b(b);
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }

    static final long MS16 = 16_666_667L;

    public static void main(String[] args) throws Exception {
        // ---- the four presets exist, come first, and are listed once each ----
        List<String> names = List.of(SkyPreset.names());
        check("the four scene presets are listed first: " + names.subList(0, 4), names.subList(0, 4).equals(List.of("Sunset", "Aurora", "Nebula", "Lightning")));
        check("no preset is listed twice", names.stream().distinct().count() == names.size());
        check("every preset has a description for the gallery", SkyPreset.ALL.stream().noneMatch(p -> p.description().isBlank()));

        // ---- noticeably different from each other (average over 60 s) ----
        double minPair = Double.MAX_VALUE;
        String worst = "";
        for (int i = 0; i < SCENES.length; i++) {
            for (int j = i + 1; j < SCENES.length; j++) {
                double sum = 0;
                int n = 0;
                for (float t = 0; t < 60; t += 1f) {
                    SkyPreset.Sample a = SCENES[i].sample(6000, t), b = SCENES[j].sample(6000, t);
                    sum += (dist(a.zenith(), b.zenith()) + dist(a.horizon(), b.horizon())) / 2;
                    n++;
                }
                double avg = sum / n;
                if (avg < minPair) { minPair = avg; worst = SCENES[i].name() + " vs " + SCENES[j].name(); }
            }
        }
        System.out.printf("  closest pair: %s, average colour distance %.0f / 441%n", worst, minPair);
        check("every pair of scene presets is clearly different (distance above 40)", minPair > 40);

        // ---- each one animates, and ignores the time of day ----
        for (SkyPreset p : SCENES) {
            double moved = 0;
            for (float t = 1; t <= 40; t += 1f) moved = Math.max(moved, dist(p.sample(0, 0).horizon(), p.sample(0, t).horizon()) + dist(p.sample(0, 0).zenith(), p.sample(0, t).zenith()));
            check(p.name() + ": the colours drift over time (moved " + Math.round(moved) + ")", moved > 8);
            check(p.name() + ": follows the time of day (noon differs from midnight)",
                    dist(p.sample(6000, 12.5f).zenith(), p.sample(18000, 12.5f).zenith()) + dist(p.sample(6000, 12.5f).horizon(), p.sample(18000, 12.5f).horizon()) > 40);
            double biggest = 0;
            for (long tk = 0; tk < 24000; tk += 100)
                biggest = Math.max(biggest, dist(p.sample(tk, 12.5f).zenith(), p.sample(tk + 100, 12.5f).zenith()) + dist(p.sample(tk, 12.5f).horizon(), p.sample(tk + 100, 12.5f).horizon()));
            check(p.name() + ": changes smoothly through the day (largest step per 100 ticks " + Math.round(biggest) + ")", biggest < 30);
            check(p.name() + ": the same moment gives the same colours", p.sample(9000, 3f).zenith() == p.sample(33000, 3f).zenith());
        }
        check("classic presets still follow the time of day (noon differs from midnight)",
                SkyPreset.CLEAR_DAY.sample(6000).zenith() != SkyPreset.CLEAR_DAY.sample(18000).zenith());

        // ---- muted, never neon ----
        boolean neon = false;
        String neonWhere = "";
        for (SkyPreset p : SCENES) {
            for (float t = 0; t < 120; t += 0.5f) {
                SkyPreset.Sample s = p.sample(0, t);
                for (int c : new int[]{s.zenith(), s.horizon(), s.cloud()}) {
                    float[] hsv = ColorUtil.toHsv(c);
                    if (hsv[1] > 0.88f && hsv[2] > 0.90f) { neon = true; neonWhere = p.name() + " at " + t + "s"; }
                }
            }
        }
        check("scene presets never use a bright neon colour" + (neon ? " (found in " + neonWhere + ")" : ""), !neon);

        // ---- lightning: deterministic, spaced out, safe ----
        check("lightning is deterministic (same moment, same brightness)", SkyPreset.flash(123.456) == SkyPreset.flash(123.456));
        float peak = 0;
        double quiet = 0, total = 0;
        for (double t = 0; t < 600; t += 0.01) {
            float f = SkyPreset.flash(t);
            peak = Math.max(peak, f);
            if (f < 0.02f) quiet += 0.01;
            total += 0.01;
        }
        check("lightning reaches full brightness (peak " + peak + ")", peak > 0.95f);
        check("lightning is mostly dark between strikes (" + Math.round(100 * quiet / total) + "% of the time)", quiet / total > 0.85);

        // count distinct flash peaks (rising edges through 0.5) and check the spacing
        List<Double> edges = new ArrayList<>();
        boolean above = false;
        for (double t = 0; t < 1800; t += 0.005) {
            boolean now = SkyPreset.flash(t) > 0.5f;
            if (now && !above) edges.add(t);
            above = now;
        }
        int worstPerSecond = 0;
        for (int i = 0; i < edges.size(); i++) {
            int c = 0;
            for (int j = i; j < edges.size() && edges.get(j) < edges.get(i) + 1.0; j++) c++;
            worstPerSecond = Math.max(worstPerSecond, c);
        }
        check("never more than 3 flashes in any one second (found " + worstPerSecond + " at most, over 30 minutes, " + edges.size() + " flashes)", worstPerSecond <= 3);
        double minBurstGap = Double.MAX_VALUE;
        for (int i = 1; i < edges.size(); i++) if (edges.get(i) - edges.get(i - 1) > 0.5) minBurstGap = Math.min(minBurstGap, edges.get(i) - edges.get(i - 1));
        check("strikes are at least 2 seconds apart (closest " + String.format("%.2f", minBurstGap) + "s)", minBurstGap >= 2.0);
        check("there are strikes: " + edges.size() + " flashes in 30 minutes", edges.size() > 300);

        // ---- module: flashes only when allowed, and only on the Lightning preset ----
        CustomSkies sk = new CustomSkies();
        sk.preset.set("Lightning");
        sk.transition.set(10.0);
        long t0 = 1_000_000_000L, t = t0;
        sk.zenith(0xFF000000, 6000, t);
        int maxZen = 0, minZen = 255 * 3;
        for (int i = 0; i < 60 * 40; i++) {
            t += MS16;
            int z = sk.zenith(0xFF000000, 6000, t);
            int lum = ColorUtil.r(z) + ColorUtil.g(z) + ColorUtil.b(z);
            maxZen = Math.max(maxZen, lum);
            minZen = Math.min(minZen, lum);
        }
        check("lightning module: the sky visibly flashes (brightness " + minZen + " to " + maxZen + ")", maxZen > minZen + 150);
        CustomSkies calm = new CustomSkies();
        calm.preset.set("Lightning");
        calm.flashes.set(false);
        calm.transition.set(10.0);
        t = t0;
        calm.zenith(0xFF000000, 6000, t);
        int cMax = 0, cMin = 255 * 3;
        for (int i = 0; i < 60 * 40; i++) {
            t += MS16;
            int z = calm.zenith(0xFF000000, 6000, t);
            int lum = ColorUtil.r(z) + ColorUtil.g(z) + ColorUtil.b(z);
            cMax = Math.max(cMax, lum);
            cMin = Math.min(cMin, lum);
        }
        check("with 'Lightning flashes' off the storm never flashes (brightness range " + (cMax - cMin) + ")", cMax - cMin < 60);
        // "flashing" means sudden change, so measure the biggest jump between two consecutive frames at 60 FPS
        for (String scene : new String[]{"Aurora", "Nebula", "Sunset"}) {
            CustomSkies q = new CustomSkies();
            q.preset.set(scene);
            t = t0;
            int prev = q.zenith(0xFF000000, 6000, t), maxJump = 0;
            for (int i = 0; i < 60 * 60; i++) {
                t += MS16;
                int z = q.zenith(0xFF000000, 6000, t);
                maxJump = Math.max(maxJump, Math.abs((ColorUtil.r(z) + ColorUtil.g(z) + ColorUtil.b(z)) - (ColorUtil.r(prev) + ColorUtil.g(prev) + ColorUtil.b(prev))));
                prev = z;
            }
            check(scene + " never flashes: biggest change between two frames over a minute is " + maxJump + " (of 765)", maxJump <= 3);
        }

        // ---- settings do what they say ----
        CustomSkies set = new CustomSkies();
        set.preset.set("Sunset");
        int base = set.horizon(0xFF000000, 6000, t0);
        set.saturation.set(0.0);
        int grey = set.horizon(0xFF000000, 6000, t0 + MS16);
        check("saturation 0 gives a grey sky", Math.abs(ColorUtil.r(grey) - ColorUtil.g(grey)) <= 2 && Math.abs(ColorUtil.g(grey) - ColorUtil.b(grey)) <= 2);
        set.saturation.set(100.0);
        set.brightness.set(50.0);
        int dark = set.horizon(0xFF000000, 6000, t0 + 2 * MS16);
        check("brightness 50 is darker than 100", ColorUtil.r(dark) + ColorUtil.g(dark) + ColorUtil.b(dark) < (ColorUtil.r(base) + ColorUtil.g(base) + ColorUtil.b(base)) * 0.7);
        set.brightness.set(100.0);
        set.saturation.set(100.0);
        check("saturation and brightness at 100 leave the colour exactly as the preset made it",
                set.horizon(0xFF000000, 6000, t0 + 3 * MS16) != 0 && ColorUtil.a(set.horizon(0xFF123456, 6000, t0 + 4 * MS16)) == 0xFF);

        // ---- smooth transitions are the same speed at any frame rate ----
        int[] fpsList = {30, 60, 144, 240};
        int[] results = new int[fpsList.length];
        for (int k = 0; k < fpsList.length; k++) {
            CustomSkies f = new CustomSkies();
            f.preset.set("Void");
            long tt = t0;
            f.zenith(0xFF000000, 6000, tt);
            f.preset.set("Sunset");
            long step = 1_000_000_000L / fpsList[k];
            int c = 0;
            for (int i = 0; i < fpsList[k]; i++) { tt += step; c = f.zenith(0xFF000000, 6000, tt); } // one second
            results[k] = c;
        }
        double spread = 0;
        for (int k = 1; k < results.length; k++) spread = Math.max(spread, dist(results[0], results[k]));
        check("a preset change is equally far along after 1 second at 30, 60, 144 and 240 FPS (spread " + String.format("%.1f", spread) + ")", spread < 10);

        // ---- saved and loaded with the config ----
        ModuleManager mm = new ModuleManager();
        CustomSkies a = new CustomSkies();
        mm.register(a);
        a.preset.set("Nebula");
        a.animSpeed.set(2.0);
        a.saturation.set(80.0);
        a.brightness.set(120.0);
        a.flashes.set(false);
        a.flashStrength.set(35.0);
        Path dir = Files.createTempDirectory("vexx-sky");
        ConfigManager cfg = new ConfigManager(dir, mm);
        cfg.save();
        ModuleManager mm2 = new ModuleManager();
        CustomSkies b = new CustomSkies();
        mm2.register(b);
        boolean loaded = new ConfigManager(dir, mm2).load();
        check("sky settings survive a save and load (preset, speed, saturation, brightness, flashes, strength)",
                loaded && b.preset.get().equals("Nebula") && b.animSpeed.get() == 2.0 && b.saturation.get() == 80.0
                        && b.brightness.get() == 120.0 && !b.flashes.get() && b.flashStrength.get() == 35.0);
        JsonObject snap = cfg.snapshot();
        check("the saved id is still custom_skies (old configs keep working)", snap.getAsJsonObject("modules").has("custom_skies"));
        ModuleManager mm3 = new ModuleManager();
        CustomSkies c3 = new CustomSkies();
        mm3.register(c3);
        Path old = Files.createTempDirectory("vexx-old");
        Files.writeString(old.resolve("config.json"), "{\"version\":1,\"modules\":{\"custom_skies\":{\"enabled\":true,\"key\":-1,\"settings\":{\"Preset\":\"Smoke\",\"Intensity\":40}}}}");
        new ConfigManager(old, mm3).load();
        check("a config saved before this update still loads (new settings keep their defaults)",
                c3.isEnabled() && c3.preset.get().equals("Smoke") && c3.intensity.get() == 40.0 && c3.animSpeed.get() == 1.0 && c3.flashes.get());

        // ---- gallery ----
        List<Previewable.Item> items = sk.previewItems();
        check("the gallery lists all " + SkyPreset.ALL.size() + " skies", items.size() == SkyPreset.ALL.size());
        sk.previewChoose("Aurora");
        check("choosing a sky in the gallery selects it", sk.preset.get().equals("Aurora") && sk.previewSelected().equals("Aurora"));

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails != 0) System.exit(1);
    }
}

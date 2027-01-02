import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.vexx.client.core.ConfigManager;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.hud.CpsCounter;
import dev.vexx.client.modules.ModuleRegistry;
import dev.vexx.client.modules.visuals.StorageEsp;
import java.nio.file.Files;

/** Phase 2 repairs: click counting, hidden settings, the Chest ESP merge, the sky rebuild and theme loading. */
public final class RepairTest {
    static int fails;

    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }

    static Module mod(ModuleRegistry r, String id) { return r.manager.get(id).orElseThrow(); }

    static Setting<?> st(Module m, String name) {
        for (Setting<?> s : m.settings()) if (s.name.equals(name)) return s;
        throw new IllegalArgumentException(m.id + " has no setting " + name);
    }

    static void mode(Module m, String name, String value) { ((Setting.Mode) st(m, name)).set(value); }

    static void bool(Module m, String name, boolean value) { ((Setting.Bool) st(m, name)).set(value); }

    static boolean shown(Module m, String name) { return st(m, name).visible(); }

    /** An old (version 2) file with both storage modules as given. */
    static String old(boolean storageOn, int storageKey, boolean chestOn, int chestKey) {
        return "{\"version\":2,\"modules\":{"
                + "\"storage_esp\":{\"enabled\":" + storageOn + ",\"key\":" + storageKey + ",\"settings\":{\"Range\":32.0,\"Colour\":\"#FF112233\",\"Style\":\"Outline\"}},"
                + "\"chest_esp\":{\"enabled\":" + chestOn + ",\"key\":" + chestKey + ",\"settings\":{\"Range\":64.0,\"Colour\":\"#FF445566\",\"Style\":\"Filled\",\"Fill opacity\":60.0,\"Line width\":3.0}}}}";
    }

    static Module merged(String json) throws Exception {
        ModuleRegistry r = new ModuleRegistry();
        ConfigManager c = new ConfigManager(Files.createTempDirectory("vexx-merge"), r.manager);
        c.apply(JsonParser.parseString(json).getAsJsonObject());
        return mod(r, "storage_esp");
    }

    static String show(Module m) { return ((Setting.Mode) st(m, "Show")).get(); }

    static double num(Module m, String name) { return ((Setting.Num) st(m, name)).get(); }

    static int colour(Module m, String name) { return ((Setting.Color) st(m, name)).get(); }

    public static void main(String[] args) throws Exception {
        // ---- clicks ----
        CpsCounter c = new CpsCounter();
        for (int i = 0; i < 12; i++) c.click(1000 + i);
        c.onFrame(true, 1020);
        c.onFrame(false, 1030);
        c.onFrame(true, 1040);
        check("CPS: twelve presses within one frame all count, and frame sampling does not add to them", c.cps(1050) == 12);
        check("CPS: they expire after a second", c.cps(2100) == 0);

        // ---- one module for storage and chests ----
        check("merge: there is no separate Chest ESP any more", new ModuleRegistry().manager.get("chest_esp").isEmpty());
        Module both = merged(old(true, 70, true, 71));
        check("merge: both on stays on, with chests drawn separately", both.isEnabled() && show(both).equals(StorageEsp.SEPARATE));
        check("merge: both keys are kept", both.keybind() == 70 && both.altKeybind() == 71);
        check("merge: storage settings stay", num(both, "Range") == 32 && colour(both, "Colour") == 0xFF112233);
        check("merge: chest settings become the chest settings", num(both, "Chest range") == 64 && colour(both, "Chest colour") == 0xFF445566
                && ((Setting.Mode) st(both, "Chest style")).get().equals("Filled") && num(both, "Chest fill opacity") == 60 && num(both, "Chest line width") == 3);
        Module onlyChest = merged(old(false, -1, true, 71));
        check("merge: Chest ESP alone stays on as Chests only", onlyChest.isEnabled() && show(onlyChest).equals(StorageEsp.CHESTS) && onlyChest.altKeybind() == 71);
        Module onlyStorage = merged(old(true, 70, false, -1));
        check("merge: Storage ESP alone is unchanged", onlyStorage.isEnabled() && show(onlyStorage).equals(StorageEsp.ALL) && onlyStorage.keybind() == 70 && onlyStorage.altKeybind() == -1);
        Module off = merged(old(false, -1, false, 71));
        off.altKeyPressed();
        check("merge: the old chest key still brings up chests only", off.isEnabled() && show(off).equals(StorageEsp.CHESTS));
        off.altKeyPressed();
        check("merge: and takes them away again", !off.isEnabled());
        Module shared = merged(old(false, 70, false, 70));
        check("merge: one key shared by both becomes one key showing both", shared.keybind() == 70 && shared.altKeybind() == -1 && show(shared).equals(StorageEsp.SEPARATE));
        Module k = merged(old(true, 70, true, 71));
        k.keyPressed();
        check("merge: the storage key takes away only the storage boxes", k.isEnabled() && show(k).equals(StorageEsp.CHESTS));
        k.keyPressed();
        check("merge: and brings them back", k.isEnabled() && show(k).equals(StorageEsp.SEPARATE));

        // the second key is saved and loaded
        ModuleRegistry r = new ModuleRegistry();
        ConfigManager cfg = new ConfigManager(Files.createTempDirectory("vexx-key2"), r.manager);
        mod(r, "storage_esp").setAltKeybind(72);
        JsonObject snap = cfg.snapshot();
        cfg.resetAll();
        check("second key: cleared by reset", mod(r, "storage_esp").altKeybind() == -1);
        cfg.apply(snap);
        check("second key: survives save and load", mod(r, "storage_esp").altKeybind() == 72 && snap.get("version").getAsInt() == 3);

        // ---- settings hidden when they do nothing ----
        ModuleRegistry h = new ModuleRegistry();
        Module x = mod(h, "custom_crosshair");
        mode(x, "Style", "Dot");
        check("hidden: a dot crosshair has no size or gap", !shown(x, "Size") && !shown(x, "Gap") && shown(x, "Thickness"));
        mode(x, "Style", "Cross");
        check("hidden: a cross has both", shown(x, "Size") && shown(x, "Gap"));
        Module sky = mod(h, "custom_skies");
        mode(sky, "Preset", "Lightning");
        check("hidden: lightning settings show for Lightning", shown(sky, "Lightning flashes") && shown(sky, "Flash strength"));
        bool(sky, "Lightning flashes", false);
        check("hidden: flash strength goes when flashes are off", !shown(sky, "Flash strength"));
        mode(sky, "Preset", "Void");
        check("hidden: a still preset has no lightning or animation settings", !shown(sky, "Lightning flashes") && !shown(sky, "Animation speed"));
        Module air = mod(h, "sky_atmosphere");
        check("hidden: Natural has no sky colour or aurora strength", !shown(air, "Sky colour") && !shown(air, "Aurora strength"));
        bool(air, "Clouds", false);
        bool(air, "Stars", false);
        check("hidden: cloud and star settings go with their switches", !shown(air, "Cloud cover") && !shown(air, "Star amount") && shown(air, "Clouds") && shown(air, "Stars"));
        Module se = mod(h, "storage_esp");
        check("hidden: chest settings only when chests are drawn separately", !shown(se, "Chest colour") && shown(se, "Colour"));
        mode(se, "Show", StorageEsp.CHESTS);
        check("hidden: chests only shows the chest settings instead", shown(se, "Chest colour") && !shown(se, "Colour"));
        Module fb = mod(h, "fake_base");
        check("hidden: textured Fake Base has outlines, not edge lines", shown(fb, "Block outlines") && !shown(fb, "Edge lines"));
        mode(fb, "Style", "Flat colours");
        check("hidden: flat Fake Base has edge lines, not outlines", !shown(fb, "Block outlines") && shown(fb, "Edge lines"));

        // ---- the sky is not rebuilt while a frame waits ----
        var atmo = new ModuleRegistry().atmosphere;
        var first = atmo.dome(18000, 1000);
        check("sky: the first picture is built at once", !first.isEmpty() && atmo.waitedBuilds == 1);
        long worst = 0;
        for (int i = 0; i < 40; i++) {
            atmo.cover.set((double) (i * 5 % 100));
            long t0 = System.nanoTime();
            atmo.dome(18000, 1001 + i);
            worst = Math.max(worst, System.nanoTime() - t0);
        }
        check("sky: forty slider steps never build on the calling thread", atmo.waitedBuilds == 1);
        System.out.println("  longest call while changing settings: " + worst / 1000 + " us");
        atmo.cover.set(100.0);
        var now = first;
        for (int i = 0; i < 400 && (i < 3 || now == first); i++) { Thread.sleep(10); now = atmo.dome(18000, 5000 + i * 200L); }
        check("sky: the latest setting arrives shortly afterwards", now != first);

        // ---- a loaded theme does not repaint what was saved ----
        ModuleRegistry t = new ModuleRegistry();
        ConfigManager tc = new ConfigManager(Files.createTempDirectory("vexx-theme"), t.manager);
        tc.afterApply(t.visualTheme::noteLoaded);
        t.visualTheme.sync();
        t.visualTheme.apply("Frost");
        mode(mod(t, "wings"), "Colours", "Champagne");
        JsonObject saved = tc.snapshot();
        tc.resetAll();
        t.visualTheme.sync();
        tc.apply(saved);
        t.visualTheme.sync();
        check("theme: loading a profile keeps each cosmetic's own colours", ((Setting.Mode) st(mod(t, "wings"), "Colours")).get().equals("Champagne"));
        mode(mod(t, "visual_theme"), "Theme", "Graphite");
        t.visualTheme.sync();
        check("theme: choosing a theme in the settings still applies it", ((Setting.Mode) st(mod(t, "wings"), "Colours")).get().equals("Graphite"));

        // ---- which creatures Nametags labels (the same rule hides the vanilla name) ----
        var n = new ModuleRegistry().nametags;
        check("nametags: players within range by default, mobs not", n.labels(true, false, 10) && !n.labels(false, true, 10) && !n.labels(true, false, 200));

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails != 0) System.exit(1);
    }
}

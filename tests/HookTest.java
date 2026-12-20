import dev.vexx.client.core.HookStatus;
import dev.vexx.client.core.Module;
import dev.vexx.client.gui.ClickGui;
import dev.vexx.client.modules.ModuleRegistry;
import dev.vexx.client.visual.SkyPreset;
import java.util.concurrent.atomic.AtomicLong;

/** Hook self-checks: a module whose game hook never runs says so, and the sky logic serves each 1.21.11 value. */
public class HookTest {
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }

    static boolean showsNote(Preview2D pv) {
        StringBuilder all = new StringBuilder();
        for (var t : pv.texts) all.append(t.s()).append(' ');
        return all.toString().contains("Not") && all.toString().contains("connected");
    }

    public static void main(String[] args) throws Exception {
        String logo = args[0];

        // ---- the tracker, with a fake clock ----
        AtomicLong now = new AtomicLong(10_000);
        HookStatus h = new HookStatus(now::get);
        check("nothing waiting: pending, never missing", h.state("sky") == HookStatus.State.PENDING);
        h.expect("sky");
        check("just asked for: still pending", h.state("sky") == HookStatus.State.PENDING);
        now.addAndGet(HookStatus.GRACE_MS - 1);
        check("just inside the grace period: still pending", h.state("sky") == HookStatus.State.PENDING);
        now.addAndGet(1);
        check("grace period over and the hook never ran: MISSING", h.state("sky") == HookStatus.State.MISSING);
        h.hit("sky");
        check("the hook runs once: OK from then on", h.state("sky") == HookStatus.State.OK);
        now.addAndGet(60_000);
        check("OK stays OK", h.state("sky") == HookStatus.State.OK);
        check("hooks are independent of each other", h.state("fov") == HookStatus.State.PENDING);
        h.expect("fov");
        now.addAndGet(5000);
        h.clearExpectation("fov");
        check("switching the module off clears a wait (no false alarm later)", h.state("fov") == HookStatus.State.PENDING);
        h.expect("fov");
        now.addAndGet(HookStatus.GRACE_MS - 10);
        check("and the wait restarts from zero when it is switched on again", h.state("fov") == HookStatus.State.PENDING);

        // ---- registry keeps expectations in step with what is on ----
        ModuleRegistry reg = new ModuleRegistry();
        AtomicLong clk = new AtomicLong(1000);
        HookStatus hs = new HookStatus(clk::get);
        reg.updateHooks(hs, true);
        clk.addAndGet(10_000);
        check("all hook modules off: nothing is ever reported missing",
                hs.state(HookStatus.SKY) != HookStatus.State.MISSING && hs.state(HookStatus.FOV) != HookStatus.State.MISSING
                        && hs.state(HookStatus.TIME) != HookStatus.State.MISSING && hs.state(HookStatus.CROSSHAIR) != HookStatus.State.MISSING);
        reg.skies.setEnabled(true);
        reg.updateHooks(hs, true);
        clk.addAndGet(HookStatus.GRACE_MS);
        check("Sky Mod on and its hook never ran: sky is MISSING, the others are not",
                hs.state(HookStatus.SKY) == HookStatus.State.MISSING && hs.state(HookStatus.FOV) != HookStatus.State.MISSING);
        reg.updateHooks(hs, false);
        check("leaving the world clears the wait", hs.state(HookStatus.SKY) == HookStatus.State.PENDING);
        reg.manager.get("zoom").orElseThrow().setEnabled(true);
        reg.manager.get("custom_fov").orElseThrow().setEnabled(true);
        reg.manager.get("time_changer").orElseThrow().setEnabled(true);
        reg.crosshair.setEnabled(true);
        reg.updateHooks(hs, true);
        clk.addAndGet(HookStatus.GRACE_MS);
        check("Zoom, Custom FOV, Time Changer and Custom Crosshair each wait on their own hook",
                hs.state(HookStatus.FOV) == HookStatus.State.MISSING && hs.state(HookStatus.TIME) == HookStatus.State.MISSING
                        && hs.state(HookStatus.CROSSHAIR) == HookStatus.State.MISSING);

        // ---- the menu shows the note only when it should ----
        ModuleRegistry r2 = new ModuleRegistry();
        ClickGui gui = new ClickGui(r2.manager);
        AtomicLong c2 = new AtomicLong(1000);
        HookStatus hs2 = new HookStatus(c2::get);
        gui.hooks = hs2;
        gui.layout.set(ClickGui.COLUMNS);
        gui.setOpen(true);
        Preview2D pv = new Preview2D(1400, 760, logo);
        for (int i = 0; i < 60; i++) { pv.clearFrame(); pv.backdrop(); gui.render(pv, 1400, 760, 5, 5, 0.03f); }
        float sx = 0, sy = 0;
        for (var t : pv.texts) if (t.s().equals("Sky Mod")) { sx = t.x() + 4; sy = t.y() + 4; }
        check("Sky Mod is listed in the menu", sx > 0);
        gui.mouseClicked(sx, sy, 0);
        gui.mouseReleased();
        for (int i = 0; i < 60; i++) { pv.clearFrame(); pv.backdrop(); gui.render(pv, 1400, 760, 5, 5, 0.03f); }
        check("settings open and the module is off: no warning", !showsNote(pv));
        r2.skies.setEnabled(true);
        r2.updateHooks(hs2, true);
        for (int i = 0; i < 5; i++) { pv.clearFrame(); pv.backdrop(); gui.render(pv, 1400, 760, 5, 5, 0.03f); }
        check("module on, hook not yet waited long enough: no warning", !showsNote(pv));
        c2.addAndGet(HookStatus.GRACE_MS + 1);
        for (int i = 0; i < 5; i++) { pv.clearFrame(); pv.backdrop(); gui.render(pv, 1400, 760, 5, 5, 0.03f); }
        check("module on and the hook never ran: the menu says it is not connected", showsNote(pv));
        pv.save(args[1] + "/menu_hook_note.png");
        hs2.hit(HookStatus.SKY);
        for (int i = 0; i < 5; i++) { pv.clearFrame(); pv.backdrop(); gui.render(pv, 1400, 760, 5, 5, 0.03f); }
        check("once the game runs the hook the note disappears", !showsNote(pv));

        // ---- 1.21.11 reads sky, fog, clouds and sunrise/sunset separately: each is served, from one shared state ----
        var s = reg.skies;
        s.setEnabled(true);
        s.preset.set("Sunset");
        long t0 = 5_000_000_000L;
        int vanillaSky = 0xFF78A7FF, vanillaFog = 0xFFC0D8FF, vanillaCloud = 0xFFFFFFFF, vanillaSun = 0x80FF8000;
        int sky = s.zenith(vanillaSky, 6000, t0), fog = s.horizon(vanillaFog, 6000, t0), cloud = s.cloud(vanillaCloud, 6000, t0), sun = s.sunriseSunset(vanillaSun, 6000, t0);
        var sample = SkyPreset.SUNSET.sample(6000, 0f);
        check("sky value is the preset's sky colour", (sky & 0xFFFFFF) == (sample.zenith() & 0xFFFFFF));
        check("fog value is the preset's horizon colour", (fog & 0xFFFFFF) == (sample.horizon() & 0xFFFFFF));
        check("cloud value is the preset's cloud colour", (cloud & 0xFFFFFF) == (sample.cloud() & 0xFFFFFF));
        check("sunrise/sunset keeps the game's own alpha and takes the preset glow", (sun >>> 24) == 0x80 && (sun & 0xFFFFFF) == (SkyPreset.SUNSET.glow() & 0xFFFFFF));
        s.intensity.set(0.0);
        check("intensity 0 hands back the game's own colour for all four",
                s.zenith(vanillaSky, 6000, t0 + 1) == vanillaSky && s.horizon(vanillaFog, 6000, t0 + 2) == vanillaFog
                        && s.cloud(vanillaCloud, 6000, t0 + 3) == vanillaCloud && s.sunriseSunset(vanillaSun, 6000, t0 + 4) == vanillaSun);
        // four reads in one frame must not make the animation run four times as fast
        var a = new dev.vexx.client.modules.visuals.CustomSkies(); a.preset.set("Aurora");
        var b = new dev.vexx.client.modules.visuals.CustomSkies(); b.preset.set("Aurora");
        long t = t0; int za = 0, zb = 0;
        for (int i = 0; i < 600; i++) {
            t += 16_666_667L;
            za = a.zenith(0, 0, t);
            b.zenith(0, 0, t); b.horizon(0, 0, t); b.cloud(0, 0, t); b.sunriseSunset(0, 0, t);
            zb = b.zenith(0, 0, t);
        }
        check("reading all four values each frame animates at the same speed as reading one", za == zb);

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails != 0) System.exit(1);
    }
}

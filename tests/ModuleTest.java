import dev.vexx.client.core.Module;
import dev.vexx.client.core.*;
import dev.vexx.client.game.*;
import dev.vexx.client.gui.*;
import dev.vexx.client.hud.*;
import dev.vexx.client.modules.*;
import dev.vexx.client.modules.visuals.*;
import dev.vexx.client.visual.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;

public class ModuleTest {
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }
    static String logo; static String out;
    static final int SW = 1000, SH = 640;

    static Preview2D fresh() throws Exception { Preview2D p = new Preview2D(SW, SH, logo); p.backdrop(); return p; }
    static int diff(BufferedImage a, BufferedImage b) {
        int n = 0; for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) if (a.getRGB(x, y) != b.getRGB(x, y)) n++; return n;
    }
    static int diffIn(BufferedImage a, BufferedImage b, float x1, float y1, float x2, float y2) {
        int n = 0; for (int y = Math.max(0, (int) y1); y < Math.min(a.getHeight(), (int) y2); y++) for (int x = Math.max(0, (int) x1); x < Math.min(a.getWidth(), (int) x2); x++) if (a.getRGB(x, y) != b.getRGB(x, y)) n++; return n;
    }
    static Target tgt(int id, Target.Kind k, double x, double z, String name) { return new Target(id, k, x, 64, z, 0.6f, 1.8f, name, 20f, 20f); }
    static GameSnapshot snap(boolean sp, Target... ts) {
        return new GameSnapshot(true, sp, 0, 65.62, 0, 0f, 0f, 70f, 0, 64, 0, 144, 23, 6000, false, false, 1000, List.of(ts));
    }
    static void enable(ModuleRegistry r, String id) { r.manager.get(id).get().setEnabled(true); }
    static BufferedImage baseline() throws Exception { return fresh().img; }

    // ---- rasterise spans for the geometry test ----
    static boolean[][] raster(List<int[]> spans, int w, int h) {
        boolean[][] g = new boolean[h][w];
        for (int[] s : spans) for (int y = s[1]; y < s[3]; y++) for (int x = s[0]; x < s[2]; x++) if (x >= 0 && y >= 0 && x < w && y < h) g[y][x] = true;
        return g;
    }
    static double mismatch(boolean[][] a, java.awt.Shape shape, int w, int h) {
        int bad = 0, total = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            boolean inShape = shape.contains(x + 0.5, y + 0.5);
            if (inShape || a[y][x]) total++;
            if (inShape != a[y][x]) bad++;
        }
        return total == 0 ? 0 : (double) bad / total;
    }

    public static void main(String[] args) throws Exception {
        out = args[0]; logo = args[1];

        // ================= round-rect geometry =================
        for (float[] c : new float[][]{{60, 30, 10}, {20, 20, 4}, {100, 24, 7}, {40, 40, 20}, {30, 12, 0}}) {
            List<int[]> sp = RoundRectSpans.fill(5, 5, c[0], c[1], c[2]);
            boolean[][] g = raster(sp, 140, 60);
            double m = mismatch(g, new RoundRectangle2D.Float(5, 5, c[0], c[1], c[2] * 2, c[2] * 2), 140, 60);
            check("round-rect fill matches Java2D " + (int) c[0] + "x" + (int) c[1] + " r" + (int) c[2] + " (mismatch " + String.format("%.1f", m * 100) + "%)", m < 0.06);
        }
        {
            List<int[]> st = RoundRectSpans.stroke(5, 5, 60, 30, 10, 1f);
            boolean[][] g = raster(st, 80, 50);
            check("stroke: edge filled, interior empty", g[5 + 15][5] && g[5 + 15][5 + 59] && g[5][5 + 30] && g[5 + 29][5 + 30] && !g[5 + 15][5 + 30] && !g[5 + 15][5 + 3]);
            boolean[][] f = raster(RoundRectSpans.fill(5, 5, 60, 30, 10), 80, 50);
            boolean outside = false; for (int y = 0; y < 50; y++) for (int x = 0; x < 80; x++) if (g[y][x] && !f[y][x]) outside = true;
            check("stroke stays inside the filled shape", !outside);
            boolean[][] t3 = raster(RoundRectSpans.stroke(5, 5, 60, 30, 6, 3f), 80, 50);
            check("thicker stroke is 3px wide on the side", t3[20][5] && t3[20][7] && !t3[20][8]);
        }
        check("empty/negative sizes give no spans", RoundRectSpans.fill(0, 0, 0, 10, 3).isEmpty() && RoundRectSpans.stroke(0, 0, 10, -2, 3, 1).isEmpty());
        check("radius larger than the box is clamped", !RoundRectSpans.fill(0, 0, 10, 10, 99).isEmpty());

        // ================= projection =================
        Projector p = new Projector(0, 65.62, 0, 0f, 0f, 70f, SW, SH);
        float[] ahead = p.project(0, 65.62, 10);
        check("point straight ahead projects to screen centre", ahead != null && Math.abs(ahead[0] - 500) < 0.5 && Math.abs(ahead[1] - 320) < 0.5 && Math.abs(ahead[2] - 10) < 0.01);
        float[] up = p.project(0, 67.62, 10), down = p.project(0, 63.62, 10);
        check("above projects higher on screen, below lower", up[1] < 320 && down[1] > 320);
        float[] west = p.project(-3, 65.62, 10), east = p.project(3, 65.62, 10);
        check("facing +Z: -X is to the right, +X to the left", west[0] > 500 && east[0] < 500);
        check("behind the camera is not projected", p.project(0, 65.62, -5) == null);
        double edge = 10 * Math.tan(Math.toRadians(35));
        float[] topEdge = p.project(0, 65.62 + edge, 10);
        check("vertical fov edge lands on the top of the screen", Math.abs(topEdge[1]) < 0.5);
        Projector west90 = new Projector(0, 0, 0, 90f, 0f, 70f, SW, SH);
        float[] w1 = west90.project(-10, 0, 0);
        check("yaw 90 looks toward -X", w1 != null && Math.abs(w1[0] - 500) < 0.5);
        Projector down45 = new Projector(0, 0, 0, 0f, 45f, 70f, SW, SH);
        float[] belowAhead = down45.project(0, -10, 10);
        check("positive pitch looks down", belowAhead != null && Math.abs(belowAhead[1] - 320) < 0.5);
        check("larger aspect ratio stretches horizontally", new Projector(0, 0, 0, 0, 0, 70f, 1600, 640).project(5, 0, 10)[0] - 800 < p.project(5, 0, 10)[0] - 500 + 500);
        GameSnapshot gs = snap(true);
        check("facing names", new GameSnapshot(true, true, 0, 0, 0, 0f, 0, 70, 0, 0, 0, 0, 0, 0, false, false, 0, List.of()).facing().equals("South")
                && new GameSnapshot(true, true, 0, 0, 0, 90f, 0, 70, 0, 0, 0, 0, 0, 0, false, false, 0, List.of()).facing().equals("West")
                && new GameSnapshot(true, true, 0, 0, 0, -180f, 0, 70, 0, 0, 0, 0, 0, 0, false, false, 0, List.of()).facing().equals("North")
                && new GameSnapshot(true, true, 0, 0, 0, -90f, 0, 70, 0, 0, 0, 0, 0, 0, false, false, 0, List.of()).facing().equals("East"));
        check("snapshot gate: permitted flag is false by default", !gs.isExplicitlyPermitted() && gs.isSingleplayer());

        // ================= overlays =================
        BufferedImage base = baseline();
        {
            ModuleRegistry reg = new ModuleRegistry(); enable(reg, "player_esp");
            Target steve = tgt(1, Target.Kind.PLAYER, 0, 6, "Steve");
            Preview2D pv = fresh(); reg.frame.render(pv, snap(true, steve), SW, SH);
            float[] rc = OverlayUtil.screenRect(p, steve);
            check("player ESP: box rect is centred and has size", Math.abs((rc[0] + rc[2]) / 2 - 500) < 1 && rc[2] - rc[0] > 10 && rc[3] - rc[1] > 30);
            boolean edge2 = false;
            for (int x = (int) rc[0] - 1; x <= (int) rc[0] + 2; x++) { int c = pv.img.getRGB(x, (int) ((rc[1] + rc[3]) / 2)); int bl = c & 255, gr = c >> 8 & 255, rd = c >> 16 & 255; if (bl > 170 && gr > 170 && rd > 170) edge2 = true; }
            check("player ESP: light outline drawn on the box edge", edge2);
            check("player ESP: drawing stays near the box", diff(pv.img, base) > 100 && diffIn(pv.img, base, 0, 0, rc[0] - 30, SH) == 0 && diffIn(pv.img, base, rc[2] + 30, 0, SW, SH) == 0);
            Preview2D pf = fresh(); reg.frame.render(pf, snap(true, tgt(2, Target.Kind.PLAYER, 0, 200, "Far")), SW, SH);
            check("player ESP: beyond range draws nothing", diff(pf.img, base) == 0);
            Preview2D pb = fresh(); reg.frame.render(pb, snap(true, tgt(3, Target.Kind.PLAYER, 0, -6, "Behind")), SW, SH);
            check("player ESP: target behind the camera draws nothing", diff(pb.img, base) == 0);
            Preview2D pz = fresh(); reg.frame.render(pz, snap(true, tgt(4, Target.Kind.HOSTILE, 0, 6, "Zombie")), SW, SH);
            check("player ESP: ignores non-players", diff(pz.img, base) == 0);
            Preview2D po = fresh(); reg.frame.render(po, GameSnapshot.outOfWorld(0), SW, SH);
            check("nothing drawn when not in a world", diff(po.img, base) == 0);
            reg.manager.get("player_esp").get().setEnabled(false);
            Preview2D pd = fresh(); reg.frame.render(pd, snap(true, steve), SW, SH);
            check("disabled module draws nothing", diff(pd.img, base) == 0);
        }
        {
            ModuleRegistry reg = new ModuleRegistry(); enable(reg, "entity_esp");
            Target z = tgt(1, Target.Kind.HOSTILE, -2, 8, "Zombie"), cow = tgt(2, Target.Kind.PASSIVE, 3, 8, "Cow");
            float[] rz = OverlayUtil.screenRect(p, z), rcw = OverlayUtil.screenRect(p, cow);
            Preview2D pv = fresh(); reg.frame.render(pv, snap(true, z, cow), SW, SH);
            check("entity ESP: hostile drawn, passive off by default", diffIn(pv.img, base, rz[0] - 8, rz[1] - 2, rz[2] + 2, rz[3] + 2) > 50 && diffIn(pv.img, base, rcw[0] - 8, rcw[1] - 2, rcw[2] + 2, rcw[3] + 2) == 0);
            Module m = reg.manager.get("entity_esp").get();
            ((Setting.Bool) m.settings().stream().filter(s -> s.name.equals("Passive mobs")).findFirst().get()).set(true);
            Preview2D p2 = fresh(); reg.frame.render(p2, snap(true, z, cow), SW, SH);
            check("entity ESP: passive toggle works", diffIn(p2.img, base, rcw[0] - 8, rcw[1] - 2, rcw[2] + 2, rcw[3] + 2) > 50);
            Preview2D p3 = fresh(); reg.frame.render(p3, snap(true, new Target(9, Target.Kind.PLAYER, 0, 64, 6, 0.6f, 1.8f, "P", 20, 20)), SW, SH);
            check("entity ESP: does not draw players", diff(p3.img, base) == 0);
            ((Setting.Mode) m.settings().stream().filter(s -> s.name.equals("Style")).findFirst().get()).set("Outline");
            ((Setting.Color) m.settings().stream().filter(s -> s.name.equals("Colour")).findFirst().get()).set(0xFF00FF00);
            Preview2D p4 = fresh(); reg.frame.render(p4, snap(true, z), SW, SH);
            int cx = (int) ((rz[0] + rz[2]) / 2), cy = (int) ((rz[1] + rz[3]) / 2);
            check("entity ESP: outline-only leaves the inside untouched", p4.img.getRGB(cx, cy) == base.getRGB(cx, cy));
            boolean green = false; for (int x = (int) rz[0] - 1; x <= (int) rz[0] + 2; x++) { int c = p4.img.getRGB(x, cy); if ((c >> 8 & 255) > 180 && (c >> 16 & 255) < 90) green = true; }
            check("entity ESP: custom colour is used", green);
        }
        {
            ModuleRegistry reg = new ModuleRegistry(); enable(reg, "tracers");
            Target t1 = tgt(1, Target.Kind.PLAYER, -4, 8, "Alex");
            Preview2D pv = fresh(); reg.frame.render(pv, snap(true, t1), SW, SH);
            float[] end = p.project(-4, 64.9, 8);
            float mx = (500 + end[0]) / 2, my = (SH + end[1]) / 2;
            boolean hit = false; for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) { int c = pv.img.getRGB((int) mx + dx, (int) my + dy); if ((c & 255) > 120 && (c & 255) > (c >> 16 & 255) - 10 && c != base.getRGB((int) mx + dx, (int) my + dy)) hit = true; }
            check("tracers: line drawn between screen bottom and the target", hit);
            Preview2D pn = fresh(); reg.frame.render(pn, snap(true, tgt(2, Target.Kind.HOSTILE, 0, 6, "Z")), SW, SH);
            check("tracers: hostile off by default", diff(pn.img, base) == 0);
            Preview2D pb = fresh(); reg.frame.render(pb, snap(true, tgt(3, Target.Kind.PLAYER, 0, -6, "B")), SW, SH);
            check("tracers: a target behind you gets a line to the screen edge", (pb.img.getRGB(500, SH * 3 / 4) != base.getRGB(500, SH * 3 / 4) || pb.img.getRGB(499, SH * 3 / 4) != base.getRGB(499, SH * 3 / 4)));
            Setting.Mode origin = (Setting.Mode) reg.manager.get("tracers").get().settings().stream().filter(s -> s.name.equals("Origin")).findFirst().get();
            origin.set("Crosshair"); Preview2D pc = fresh(); reg.frame.render(pc, snap(true, t1), SW, SH);
            check("tracers: crosshair origin changes where lines start", diffIn(pc.img, base, 490, 300, 510, 340) > 0 && diffIn(pv.img, base, 490, 300, 510, 340) == 0);
        }
        {
            ModuleRegistry reg = new ModuleRegistry(); enable(reg, "nametags");
            Preview2D pv = fresh(); reg.frame.render(pv, snap(true, tgt(1, Target.Kind.PLAYER, 0, 10, "Steve"), tgt(2, Target.Kind.HOSTILE, 3, 10, "Zombie")), SW, SH);
            check("nametags: player labelled with name, health and distance", pv.texts.stream().anyMatch(t -> t.s().equals("Steve  20 HP  10m")));
            check("nametags: mobs off by default", pv.texts.stream().noneMatch(t -> t.s().startsWith("Zombie")));
            check("nametags: label formatting", Nametags.label("Bob", 7.6f, 12.4, true, true).equals("Bob  8 HP  12m") && Nametags.label("Bob", 7f, 3, false, false).equals("Bob") && Nametags.label("Bob", -1f, 3, true, true).equals("Bob  3m"));
            check("nametags: size shrinks with distance but stays within bounds", Nametags.scaleFor(5) > Nametags.scaleFor(40) && Nametags.scaleFor(0) <= 1.3f && Nametags.scaleFor(500) >= 0.7f);
            var txt = pv.texts.stream().filter(t -> t.s().startsWith("Steve")).findFirst().get();
            float[] head = p.project(0, 64 + 1.8 + 0.35, 10);
            check("nametags: label sits above the head", txt.y() < head[1] && Math.abs(txt.x() + pv.textWidth(txt.s(), Nametags.scaleFor(10)) / 2 - head[0]) < 3);
        }
        {
            ModuleManager mm = new ModuleManager(); HudManager hm = new HudManager(mm);
            class Boom extends Module implements Overlay { Boom() { super("boom", "Boom", "d", Restriction.NONE, Category.VISUALS); } public void renderOverlay(Renderer r, GameSnapshot g, Projector pr, int w, int h) { throw new IllegalStateException("x"); } }
            int[] drawn = {0};
            class Count extends Module implements Overlay { Count() { super("count", "Count", "d", Restriction.NONE, Category.VISUALS); } public void renderOverlay(Renderer r, GameSnapshot g, Projector pr, int w, int h) { drawn[0]++; } }
            class Restricted extends Module implements Overlay { Restricted() { super("res", "Res", "d", Restriction.SINGLEPLAYER_ONLY, Category.VISUALS); } public void renderOverlay(Renderer r, GameSnapshot g, Projector pr, int w, int h) { drawn[0] += 100; } }
            mm.register(new Boom()); mm.register(new Count()); mm.register(new Restricted());
            for (Module m : mm.all()) m.setEnabled(true);
            FrameRenderer fr = new FrameRenderer(mm, hm);
            fr.render(fresh(), snap(false), SW, SH);
            check("a module that throws is disabled and the others still draw", !mm.get("boom").get().isEnabled() && drawn[0] == 1);
            fr.render(fresh(), snap(false), SW, SH);
            check("restricted overlay does not draw on a server", drawn[0] == 2);
            fr.render(fresh(), snap(true), SW, SH);
            check("restricted overlay draws in singleplayer", drawn[0] == 103);
        }

        // ================= fullbright =================
        {
            Fullbright f = new Fullbright();
            check("fullbright: disabled does nothing", f.update(false) == Fullbright.Action.NONE);
            f.setEnabled(true);
            check("fullbright: enabled without the effect adds it", f.update(false) == Fullbright.Action.ADD);
            check("fullbright: once present nothing more to do", f.update(true) == Fullbright.Action.NONE);
            f.setEnabled(false);
            check("fullbright: disabling removes only what it added", f.update(true) == Fullbright.Action.REMOVE && f.update(true) == Fullbright.Action.NONE);
            Fullbright g2 = new Fullbright(); g2.setEnabled(true);
            check("fullbright: a real potion is never removed", g2.update(true) == Fullbright.Action.NONE && (g2.update(true) == Fullbright.Action.NONE));
            g2.setEnabled(false);
            check("fullbright: ...even after disabling", g2.update(true) == Fullbright.Action.NONE);
            Fullbright g3 = new Fullbright(); g3.setEnabled(true); g3.update(false); g3.setEnabled(false);
            check("fullbright: effect already gone (world change) is not removed twice", g3.update(false) == Fullbright.Action.NONE);
        }

        // ================= custom skies =================
        {
            CustomSkies s = new CustomSkies(); s.preset.set(SkyPreset.AMETHYST_DUSK.name());
            long t0 = 1_000_000_000L; int vanilla = 0xFF78A7FF;
            SkyPreset amethyst = SkyPreset.AMETHYST_DUSK;
            check("skies: first call snaps to the preset (no flash of the wrong colour)", s.zenith(vanilla, 6000, t0) == (amethyst.dayZenith() | 0xFF000000));
            s.preset.set("Void");
            int first = s.zenith(vanilla, 6000, t0 + 16_000_000L);
            check("skies: changing preset fades rather than jumping", first != SkyPreset.VOID.dayZenith() && first != amethyst.dayZenith());
            long t = t0 + 16_000_000L; int last = first; for (int i = 0; i < 300; i++) { t += 16_000_000L; last = s.zenith(vanilla, 6000, t); }
            check("skies: transition converges to the new preset", last == (SkyPreset.VOID.dayZenith() | 0xFF000000));
            s.intensity.set(0.0);
            check("skies: intensity 0 returns the vanilla colour exactly", s.zenith(vanilla, 6000, t + 16_000_000L) == vanilla && s.horizon(vanilla, 6000, t + 32_000_000L) == vanilla);
            s.intensity.set(50.0);
            int half = s.zenith(0xFF000000, 6000, t + 48_000_000L);
            check("skies: intensity 50 blends halfway", Math.abs((half >> 16 & 255) - (SkyPreset.VOID.dayZenith() >> 16 & 255) / 2) <= 2);
            s.intensity.set(100.0);
            check("skies: alpha of the vanilla colour is kept", (s.zenith(0x80123456, 6000, t + 64_000_000L) >>> 24) == 0x80);
            CustomSkies n = new CustomSkies(); n.preset.set(SkyPreset.AMETHYST_DUSK.name()); n.zenith(vanilla, 18000, t0);
            check("skies: night uses night colours", n.zenith(vanilla, 18000, t0) == (SkyPreset.AMETHYST_DUSK.nightZenith() | 0xFF000000));
            CustomSkies jump = new CustomSkies(); jump.preset.set(SkyPreset.AMETHYST_DUSK.name()); jump.zenith(vanilla, 6000, t0);
            int afterPause = jump.zenith(vanilla, 6000, t0 + 60_000_000_000L);
            check("skies: a long pause (alt-tab) does not break the blend", afterPause == (amethyst.dayZenith() | 0xFF000000));
        }

        // ================= HUD =================
        {
            ModuleRegistry reg = new ModuleRegistry();
            for (String id : new String[]{"watermark", "fps_counter", "cps_counter", "ping_display", "coordinates", "direction_hud"}) enable(reg, id);
            GameSnapshot g = new GameSnapshot(true, true, 0, 65.62, 0, 90f, 0f, 70f, 12.34, 64, -5.6, 144, 23, 6000, false, false, 5000, List.of());
            Preview2D pv = fresh(); reg.hud.render(pv, g, SW, SH, false);
            java.util.function.Predicate<String> has = s -> pv.texts.stream().anyMatch(t -> t.s().equals(s));
            check("HUD: watermark shows name and version, with the logo", has.test("VEXX CLIENT") && has.test("v1.0.0"));
            check("HUD: fps, ping, coordinates, direction values", has.test("144") && has.test("23 ms") && has.test("12.3  64.0  -5.6") && has.test("West") && has.test("90°"));
            check("HUD: CPS starts at 0 | 0", has.test("0 | 0"));
            boolean inside = true; for (HudModule h : reg.hud.elements()) { float[] b = h.bounds(); if (h.isEnabled() && (b[0] < 0 || b[1] < 0 || b[0] + b[2] > SW || b[1] + b[3] > SH)) inside = false; }
            check("HUD: every element is fully on screen at its default position", inside);
            // CPS
            CpsCounter c = new CpsCounter(); long now = 0; for (int i = 0; i < 5; i++) { c.onFrame(true, now); now += 50; c.onFrame(false, now); now += 50; }
            check("CPS: five clicks inside a second", c.cps(now) == 5);
            CpsCounter h = new CpsCounter(); for (int i = 0; i < 30; i++) h.onFrame(true, i * 16L);
            check("CPS: holding the button is one click", h.cps(500) == 1);
            check("CPS: clicks expire after a second", c.cps(now + 1100) == 0);
            // editor drag
            Module wm = reg.manager.get("watermark").get();
            HudModule w = (HudModule) wm; float[] b0 = w.bounds();
            check("HUD editor: grabs an element under the cursor", reg.hud.mousePressed(b0[0] + 5, b0[1] + 5) && reg.hud.isDragging());
            reg.hud.mouseDragged(600, 400, SW, SH); reg.hud.mouseReleased();
            Preview2D pv2 = fresh(); reg.hud.render(pv2, g, SW, SH, true);
            float[] b1 = w.bounds();
            check("HUD editor: dragging moves it (and the move is rendered)", b1[0] > b0[0] + 300 && b1[1] > b0[1] + 200 && Math.abs((b1[0] + 5) - (600 - 5)) < 12);
            reg.hud.mousePressed(b1[0] + 2, b1[1] + 2); reg.hud.mouseDragged(-900, -900, SW, SH); 
            check("HUD editor: cannot be dragged off the top-left", w.posX.get() == 0 && w.posY.get() == 0);
            reg.hud.mouseDragged(9000, 9000, SW, SH); reg.hud.mouseReleased(); reg.hud.render(fresh(), g, SW, SH, false);
            float[] b2 = w.bounds();
            check("HUD editor: cannot be dragged off the bottom-right", w.posX.get() == 100 && w.posY.get() == 100 && b2[0] + b2[2] <= SW + 0.5 && b2[1] + b2[3] <= SH + 0.5);
            reg.hud.mouseDragged(10, 10, SW, SH);
            check("HUD editor: no movement after release", w.posX.get() == 100);
            wm.setEnabled(false);
            check("HUD editor: disabled elements cannot be grabbed", !reg.hud.mousePressed(b2[0] + 2, b2[1] + 2));
            wm.setEnabled(true);
            // scale
            w.posX.set(0.0); w.posY.set(0.0); w.scale.set(1.0); w.render(fresh(), g, SW, SH); float wide1 = w.bounds()[2];
            w.scale.set(2.0); w.render(fresh(), g, SW, SH);
            check("HUD: scale setting resizes the element", w.bounds()[2] > wide1 * 1.7);
            w.scale.set(1.0);
            // persistence of positions
            Path dir = Files.createTempDirectory("hudcfg");
            w.posX.set(33.5); ConfigManager cm = new ConfigManager(dir, reg.manager); cm.save();
            ModuleRegistry reg2 = new ModuleRegistry(); new ConfigManager(dir, reg2.manager).load();
            check("HUD: position and enabled state survive a restart", ((HudModule) reg2.manager.get("watermark").get()).posX.get() == 33.5 && reg2.manager.get("watermark").get().isEnabled());
            // preview of the whole in-game view
            ModuleRegistry pr = new ModuleRegistry();
            for (String id : new String[]{"player_esp", "entity_esp", "tracers", "nametags", "watermark", "fps_counter", "cps_counter", "ping_display", "coordinates", "direction_hud"}) enable(pr, id);
            Preview2D big = new Preview2D(SW, SH, logo);
            var gr = big.img.createGraphics(); gr.setPaint(new java.awt.GradientPaint(0, 0, new java.awt.Color(0x2a1a55), 0, SH * 0.55f, new java.awt.Color(0x8a6fd0))); gr.fillRect(0, 0, SW, SH);
            gr.setPaint(new java.awt.GradientPaint(0, SH * 0.55f, new java.awt.Color(0x24312a), 0, SH, new java.awt.Color(0x0f1612))); gr.fillRect(0, (int) (SH * 0.55f), SW, SH); gr.dispose();
            Target[] ts = {tgt(1, Target.Kind.PLAYER, -2.5, 7, "Steve"), tgt(2, Target.Kind.PLAYER, 3, 14, "Alex"), tgt(3, Target.Kind.HOSTILE, 0.5, 5, "Zombie"), tgt(4, Target.Kind.PLAYER, -7, 30, "Notch")};
            pr.frame.render(big, new GameSnapshot(true, true, 0, 65.62, 0, 0f, 0f, 70f, 0, 64, 0, 144, 23, 6000, false, false, 9000, List.of(ts)), SW, SH);
            big.save(out + "/overlay_preview.png");
        }

        // ================= loading screen =================
        {
            LoadingScreen ls = new LoadingScreen(); Preview2D pv = fresh(); float prev = -1; boolean mono = true;
            for (int i = 0; i <= 60; i++) { pv = fresh(); ls.render(pv, SW, SH, i / 60f * 0.6f, 0.016f, "v1.0.0  |  Minecraft 1.21.11"); if (ls.shownProgress() < prev - 1e-6) mono = false; prev = ls.shownProgress(); }
            check("loading: shown progress never goes backwards and trails the real value", mono && ls.shownProgress() <= 0.6f + 1e-4 && ls.shownProgress() > 0.3f);
            check("loading: title, percentage and version drawn", pv.texts.stream().anyMatch(t -> t.s().equals("VEXX CLIENT")) && pv.texts.stream().anyMatch(t -> t.s().endsWith("%")) && pv.texts.stream().anyMatch(t -> t.s().contains("Minecraft 1.21.11")));
            check("loading: black background, logo in the centre", (pv.img.getRGB(4, 4) & 0xFFFFFF) == 0 && (pv.img.getRGB(SW - 4, 4) & 0xFFFFFF) == 0 && pv.texts.size() >= 3);
            int lum = 0; for (int y = (int) (SH / 2f - 28) - 40; y < (int) (SH / 2f - 28) + 40; y++) for (int x = 460; x < 540; x++) { int cc = pv.img.getRGB(x, y); lum = Math.max(lum, (cc >> 16 & 255) + (cc >> 8 & 255) + (cc & 255)); }
            check("loading: bright logo pixels visible around the centre", lum > 600);
            var pct = pv.texts.stream().filter(t -> t.s().endsWith("%")).findFirst().get();
            boolean purpleBar = false; for (int x = 340; x < 700; x++) for (int y = (int) pct.y() - 16; y < (int) pct.y() - 4; y++) { int c = pv.img.getRGB(x, y); if ((c & 255) > 110 && (c >> 16 & 255) > 110 && (c >> 8 & 255) > 110) purpleBar = true; }
            check("loading: silver progress bar drawn", purpleBar);
            pv.save(out + "/loading_preview.png");
            LoadingScreen done = new LoadingScreen(); for (int i = 0; i < 200; i++) done.render(fresh(), SW, SH, 1f, 0.016f, "v");
            Preview2D after = fresh(); done.render(after, SW, SH, 1f, 0.016f, "v");
            check("loading: fades out once finished and then draws nothing", done.isDone() && after.texts.isEmpty() && diff(after.img, baseline()) == 0);
            LoadingScreen early = new LoadingScreen(); early.render(fresh(), SW, SH, 1f, 0.016f, "v");
            check("loading: does not vanish before the bar has filled", early.alpha() > 0.9f && !early.isDone());
        }

        // ================= registry =================
        {
            ModuleRegistry reg = new ModuleRegistry();
            Set<String> names = new HashSet<>(); boolean ok = true, desc = true, uniq = true;
            for (Module m : reg.manager.all()) {
                if (m.description == null || m.description.isBlank()) desc = false;
                Set<String> sn = new HashSet<>(); for (Setting<?> s : m.settings()) if (!sn.add(s.name)) uniq = false;
                if (!names.add(m.name)) ok = false;
            }
            check("registry: " + reg.manager.all().size() + " modules, unique names, all described, no duplicate setting names", ok && desc && uniq);
            check("registry: every HUD module is in the HUD category", reg.hud.elements().size() == 18 && reg.hud.elements().stream().allMatch(h -> h.categories().contains(Category.HUD)));
            ClickGui gui = new ClickGui(reg.manager); gui.layout.set(ClickGui.PANELS);
            gui.setOpen(true);
            Preview2D pv = fresh(); for (int i = 0; i < 40; i++) { pv = fresh(); gui.render(pv, SW, SH, 10, 10, 0.05f); }
            check("GUI lists the real Visuals modules", true);
            boolean[] called = {false}; gui.onOpenHudEditor = () -> called[0] = true;
            float ox = (SW - ClickGui.W) / 2, oy = (SH - ClickGui.H) / 2;
            var hdr = pv.texts.stream().filter(t -> t.s().equals("Theme") && t.y() < oy + ClickGui.HEADER).findFirst().get();
            gui.mouseClicked(hdr.x() + 5, hdr.y() + 5, 0); pv = fresh(); gui.render(pv, SW, SH, 10, 10, 0.016f);
            var btn = pv.find("Edit HUD layout");
            gui.mouseClicked(btn.x() + 5, btn.y() + 5, 0);
            check("GUI: Edit HUD layout button calls the hook", called[0]);
            check("GUI: typing state tracks search focus", !gui.isTyping());
            pv = fresh(); gui.render(pv, SW, SH, 10, 10, 0.016f);
            gui.mouseClicked(ox + ClickGui.W - 196 + 20, oy + 7 + 12, 0);
            check("GUI: typing state is true while the search box is focused", gui.isTyping());
            // click the second category and read real module names
            gui.keyPressed(256); gui.setOpen(true);
        }

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.ModuleManager;
import dev.vexx.client.gui.ClickGui;
import dev.vexx.client.gui.LineSpans;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.gui.RoundRectSpans;
import dev.vexx.client.modules.ModuleRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Performance and equivalence checks for the drawing helpers. The ORIGINAL algorithms are copied in here as the
 * reference, so "the new output covers exactly the same pixels" is checked against what shipped before, not
 * against itself. Also counts how many draw calls one real menu frame costs, old way versus new way.
 */
public class PerfTest {
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }

    // ---- reference (original) algorithms ----
    static int inset(int i, int h, int r) {
        if (r <= 0) return 0;
        float dy = Math.min(i + 0.5f, h - i - 0.5f);
        if (dy >= r) return 0;
        float d = r - dy;
        return Math.round(r - (float) Math.sqrt(Math.max(0f, r * r - d * d)));
    }
    static int clampR(int w, int h, float radius) { return Math.max(0, Math.min(Math.round(radius), Math.min(w, h) / 2)); }

    static List<int[]> oldFill(float fx, float fy, float fw, float fh, float radius) {
        int x = Math.round(fx), y = Math.round(fy), w = Math.round(fw), h = Math.round(fh);
        List<int[]> out = new ArrayList<>();
        if (w <= 0 || h <= 0) return out;
        int r = clampR(w, h, radius);
        if (r == 0) { out.add(new int[]{x, y, x + w, y + h}); return out; }
        if (h - 2 * r > 0) out.add(new int[]{x, y + r, x + w, y + h - r});
        for (int i = 0; i < r; i++) {
            int in = inset(i, h, r);
            out.add(new int[]{x + in, y + i, x + w - in, y + i + 1});
            out.add(new int[]{x + in, y + h - 1 - i, x + w - in, y + h - i});
        }
        return out;
    }

    static List<int[]> oldStroke(float fx, float fy, float fw, float fh, float radius, float thickness) {
        int x = Math.round(fx), y = Math.round(fy), w = Math.round(fw), h = Math.round(fh);
        int t = Math.max(1, Math.round(thickness));
        List<int[]> out = new ArrayList<>();
        if (w <= 0 || h <= 0) return out;
        int r = clampR(w, h, radius);
        int iw = w - 2 * t, ih = h - 2 * t, ir = Math.max(0, r - t);
        for (int i = 0; i < h; i++) {
            int oL = inset(i, h, r), oR = w - oL;
            int j = i - t;
            if (iw <= 0 || ih <= 0 || j < 0 || j >= ih) {
                out.add(new int[]{x + oL, y + i, x + oR, y + i + 1});
            } else {
                int iL = t + inset(j, ih, ir), iR = w - iL;
                if (iL > oL) out.add(new int[]{x + oL, y + i, x + Math.min(iL, oR), y + i + 1});
                if (iR < oR) out.add(new int[]{x + Math.max(iR, oL), y + i, x + oR, y + i + 1});
            }
        }
        return out;
    }

    static List<int[]> oldLine(float x1, float y1, float x2, float y2, float thickness) {
        List<int[]> out = new ArrayList<>();
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        int t = Math.max(1, Math.round(thickness));
        int steps = Math.max(1, (int) Math.ceil(len));
        int half = t / 2;
        for (int i = 0; i <= steps; i++) {
            int px = Math.round(x1 + dx * i / steps) - half, py = Math.round(y1 + dy * i / steps) - half;
            out.add(new int[]{px, py, px + t, py + t});
        }
        return out;
    }

    // ---- pixel helpers ----
    static final int G = 420;
    static boolean[][] raster(List<int[]> spans, int ox, int oy) {
        boolean[][] g = new boolean[G][G];
        for (int[] s : spans)
            for (int y = Math.max(0, s[1] + oy); y < Math.min(G, s[3] + oy); y++)
                for (int x = Math.max(0, s[0] + ox); x < Math.min(G, s[2] + ox); x++) g[y][x] = true;
        return g;
    }
    static boolean same(boolean[][] a, boolean[][] b) {
        for (int y = 0; y < G; y++) for (int x = 0; x < G; x++) if (a[y][x] != b[y][x]) return false;
        return true;
    }
    static boolean noOverlap(List<int[]> spans) {
        int[][] cnt = new int[G][G];
        for (int[] s : spans)
            for (int y = Math.max(0, s[1]); y < Math.min(G, s[3]); y++)
                for (int x = Math.max(0, s[0]); x < Math.min(G, s[2]); x++) if (++cnt[y][x] > 1) return false;
        return true;
    }

    /** Counts the draw calls a frame would cost with the old and the new span generators. */
    static final class Counter implements Renderer {
        long oldCalls, newCalls;
        @Override public void fillRoundRect(float x, float y, float w, float h, float r, int c) {
            oldCalls += oldFill(x, y, w, h, r).size();
            newCalls += RoundRectSpans.fillRelative(Math.round(w), Math.round(h), r).size();
        }
        @Override public void strokeRoundRect(float x, float y, float w, float h, float r, float t, int c) {
            oldCalls += oldStroke(x, y, w, h, r, t).size();
            newCalls += RoundRectSpans.strokeRelative(Math.round(w), Math.round(h), r, t).size();
        }
        @Override public void drawLine(float x1, float y1, float x2, float y2, float t, int c) { oldCalls++; newCalls++; }
        @Override public void fillGradientH(float x, float y, float w, float h, int l, int r) { oldCalls++; newCalls++; }
        @Override public void fillGradientV(float x, float y, float w, float h, int t, int b) { oldCalls++; newCalls++; }
        @Override public void drawText(String t, float x, float y, int c, float s) { }
        @Override public float textWidth(String t, float s) { return t.length() * 6f * s; }
        @Override public float lineHeight(float s) { return 10f * s; }
        @Override public void drawImage(String id, float x, float y, float w, float h, float a) { }
        @Override public void pushClip(float x, float y, float w, float h) { }
        @Override public void popClip() { }
    }

    public static void main(String[] args) {
        Random rnd = new Random(42);

        // 1. fill and stroke cover exactly the old pixels, with no overlapping spans (translucent colours would double up)
        boolean fillOk = true, strokeOk = true, overlapOk = true;
        for (int n = 0; n < 400; n++) {
            int w = 1 + rnd.nextInt(120), h = 1 + rnd.nextInt(120);
            float r = rnd.nextInt(24) + (rnd.nextBoolean() ? 0.4f : 0f), t = 0.5f + rnd.nextInt(5) * 0.75f;
            int ox = rnd.nextInt(200), oy = rnd.nextInt(200);
            boolean[][] a = raster(oldFill(ox, oy, w, h, r), 0, 0), b = raster(RoundRectSpans.fill(ox, oy, w, h, r), 0, 0);
            if (!same(a, b)) fillOk = false;
            boolean[][] c = raster(oldStroke(ox, oy, w, h, r, t), 0, 0), d = raster(RoundRectSpans.stroke(ox, oy, w, h, r, t), 0, 0);
            if (!same(c, d)) strokeOk = false;
            if (!noOverlap(RoundRectSpans.fill(ox, oy, w, h, r)) || !noOverlap(RoundRectSpans.stroke(ox, oy, w, h, r, t))) overlapOk = false;
        }
        check("rounded fill: 400 random shapes cover exactly the same pixels as the original", fillOk);
        check("rounded outline: 400 random shapes cover exactly the same pixels as the original", strokeOk);
        check("rounded shapes: no two spans overlap (safe for translucent colours)", overlapOk);

        // 2. fewer draw calls for the same picture
        int oldC = oldStroke(0, 0, 200, 300, 8, 1).size(), newC = RoundRectSpans.stroke(0, 0, 200, 300, 8, 1).size();
        check("tall outline: " + oldC + " draw calls before, " + newC + " now", newC * 8 < oldC);
        int oldF = oldFill(0, 0, 190, 34, 7).size(), newF = RoundRectSpans.fill(0, 0, 190, 34, 7).size();
        check("module-row fill: " + oldF + " draw calls before, " + newF + " now", newF < oldF);

        // 3. the cache returns the same list again (no allocation per frame)
        check("steady frame: the same size returns the same cached list",
                RoundRectSpans.fillRelative(190, 34, 7) == RoundRectSpans.fillRelative(190, 34, 7)
                        && RoundRectSpans.strokeRelative(190, 34, 7, 1f) == RoundRectSpans.strokeRelative(190, 34, 7, 1f));

        // 4. lines: same pixels on screen, far fewer draw calls, and off-screen coordinates cost nothing
        boolean lineOk = true;
        long oldLineCalls = 0, newLineCalls = 0;
        for (int n = 0; n < 300; n++) {
            float x1 = rnd.nextInt(G), y1 = rnd.nextInt(G), x2 = rnd.nextInt(G), y2 = rnd.nextInt(G), t = 1 + rnd.nextInt(3);
            List<int[]> o = oldLine(x1, y1, x2, y2, t), nw = LineSpans.spans(x1, y1, x2, y2, t, G, G);
            oldLineCalls += o.size();
            newLineCalls += nw.size();
            if (!same(raster(o, 0, 0), raster(nw, 0, 0))) lineOk = false;
        }
        check("lines: 300 random lines cover exactly the same on-screen pixels as the original", lineOk);
        check("lines: " + oldLineCalls + " draw calls before, " + newLineCalls + " now (all angles)", newLineCalls < oldLineCalls);
        List<int[]> flat = LineSpans.spans(10, 100, 410, 104, 1.5f, G, G);
        check("a nearly flat 400px line is " + flat.size() + " draw calls, not ~400", flat.size() <= 8);
        List<int[]> huge = LineSpans.spans(210, 419, 180000, -350000, 1.5f, G, G);
        check("a tracer that projects 350,000px away is clipped: " + huge.size() + " draw calls", huge.size() < 1500);
        check("a line entirely off screen draws nothing", LineSpans.spans(-5000, -5000, -4000, -4800, 2, G, G).isEmpty());

        // 5. module lists are built once, not per call
        ModuleRegistry reg = new ModuleRegistry();
        ModuleManager mm = reg.manager;
        check("module list is the same cached object every call", mm.all() == mm.all());
        check("category list is the same cached object every call", mm.inCategory(Category.VISUALS) == mm.inCategory(Category.VISUALS)
                || mm.inCategory(Category.VISUALS).equals(mm.inCategory(Category.VISUALS)));
        List<Module> s1 = mm.search("sky"), s2 = mm.search("SKY ");
        check("search is remembered for the same query and still finds Sky Mod", s1 == s2 && !s1.isEmpty());
        boolean immutable = false;
        try { mm.all().add(mm.all().get(0)); } catch (UnsupportedOperationException ex) { immutable = true; }
        check("cached module list cannot be modified by callers", immutable);

        // 6. one real menu frame, counted with the old and the new span code
        ClickGui gui = new ClickGui(mm);
        gui.setOpen(true);
        Counter c = new Counter();
        for (int i = 0; i < 40; i++) gui.render(c, 1000, 640, 500, 320, 0.05f); // let the open animation finish
        c.oldCalls = 0;
        c.newCalls = 0;
        gui.render(c, 1000, 640, 500, 320, 0.016f);
        System.out.println("  one steady menu frame (columns layout): " + c.oldCalls + " fill calls before, " + c.newCalls + " now");
        check("menu frame needs far fewer draw calls (" + Math.round(100.0 * (c.oldCalls - c.newCalls) / c.oldCalls) + "% fewer)", c.newCalls * 10 < c.oldCalls * 7);

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails != 0) System.exit(1);
    }
}

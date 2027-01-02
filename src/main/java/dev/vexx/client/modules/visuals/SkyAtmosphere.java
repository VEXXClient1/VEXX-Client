package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.SkyScape;
import dev.vexx.client.visual.SoftQuad;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Atmosphere: lit clouds, sun and moon glow, stars, aurora, nebula and a softer distance haze. It draws over the
 * game's sky (with or without Sky Mod) and follows the time of day, including Time Changer. Right-click for pictures.
 */
@SuppressWarnings("this-escape")
public final class SkyAtmosphere extends Module implements Previewable {
    public final Setting.Mode look = add(new Setting.Mode("Look", "Natural follows the time of day. Aurora, Nebula and Overcast add their own layer. Right-click the module for pictures.",
            "Natural", SkyScape.LOOKS));
    public final Setting.Num tint = add(new Setting.Num("Sky colour", "How strongly Sunset, Aurora, Nebula and Overcast repaint the sky, in percent. Natural keeps the game's colour.", 90, 0, 100, 5));
    public final Setting.Bool clouds = add(new Setting.Bool("Clouds", "Detailed, lit clouds high above the world.", true));
    public final Setting.Bool hideBlockClouds = add(new Setting.Bool("Hide block clouds", "Hides Minecraft's square clouds while the detailed clouds are on, so the two do not overlap.", true));
    public final Setting.Num cover = add(new Setting.Num("Cloud cover", "How much of the sky the clouds fill, in percent.", 45, 0, 100, 5));
    public final Setting.Num opacity = add(new Setting.Num("Cloud opacity", "How solid the clouds are, in percent.", 85, 10, 100, 5));
    public final Setting.Num drift = add(new Setting.Num("Cloud drift", "How fast the clouds move.", 1.0, 0.0, 4.0, 0.1));
    public final Setting.Bool stars = add(new Setting.Bool("Stars", "A dense star field at night.", true));
    public final Setting.Num starAmount = add(new Setting.Num("Star amount", "How many stars, in percent.", 70, 10, 100, 5));
    public final Setting.Bool twinkle = add(new Setting.Bool("Twinkle", "Stars gently pulse.", true));
    public final Setting.Bool shooting = add(new Setting.Bool("Shooting stars", "An occasional streak across the night sky.", true));
    public final Setting.Num glow = add(new Setting.Num("Sun and moon glow", "Light around the sun and moon, strongest at sunrise and sunset, in percent.", 70, 0, 100, 5));
    public final Setting.Num aurora = add(new Setting.Num("Aurora strength", "Brightness of the aurora curtains in the Aurora look, in percent.", 80, 0, 100, 5));
    public final Setting.Num haze = add(new Setting.Num("Distance haze", "Starts the distance fog earlier for softer depth, in percent. 0 keeps the game's fog.", 25, 0, 60, 5));

    public static final int COLS = 160, ROWS = 48;
    private volatile List<SoftQuad> cached = List.of();
    private final AtomicBoolean building = new AtomicBoolean();
    private static final ExecutorService BUILDER = Executors.newSingleThreadExecutor(task -> {
        Thread t = new Thread(task, "vexx-sky");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private long cachedAt;
    private String cachedKey = "";

    public SkyAtmosphere() {
        super("sky_atmosphere", "Atmosphere", "Lit clouds, sunrise and sunset glow, stars, aurora and soft haze. Right-click to preview.", Restriction.NONE, Category.VISUALS);
        tint.showWhen(() -> !look.get().equals("Natural"));
        for (Setting<?> s : List.of(hideBlockClouds, cover, opacity, drift)) s.showWhen(clouds::get);
        stars.showWhen(() -> !look.get().equals("Overcast"));
        for (Setting<?> s : List.of(starAmount, twinkle, shooting)) s.showWhen(() -> stars.get() && !look.get().equals("Overcast"));
        aurora.showWhen(() -> look.get().equals("Aurora"));
    }

    private SkyScape.Params params(String lookName, long ticks, double seconds) {
        return new SkyScape.Params(lookName, ticks, seconds, clouds.get(), cover.getFloat() / 100f, opacity.getFloat() / 100f,
                drift.getFloat(), stars.get(), starAmount.getFloat() / 100f, twinkle.get(), shooting.get(),
                glow.getFloat() / 100f, aurora.getFloat() / 100f, tint.getFloat() / 100f);
    }

    /** How many times the dome was built on the thread that asked for it (only the very first should be). For tests. */
    public volatile int waitedBuilds;

    /**
     * The dome for this moment. Only the first one is built while the caller waits. After that every rebuild, whether
     * for a changed setting or for drifting clouds and stars (ten times a second), happens on a background thread and
     * the last picture is shown meanwhile, so dragging a slider never stalls a frame.
     */
    public List<SoftQuad> dome(long ticks, long nowMs) {
        StringBuilder key = new StringBuilder();
        for (var s : settings()) key.append(s.get()).append(',');
        String wanted = key.toString();
        boolean due = !wanted.equals(cachedKey) || nowMs - cachedAt >= 100 || nowMs < cachedAt;
        boolean first = cached.isEmpty();
        // while a build is running a newer change waits; the key stays different, so it is built straight afterwards
        if (first || due && building.compareAndSet(false, true)) {
            SkyScape.Params p = params(look.get(), ticks, (nowMs % 3_600_000L) / 1000.0);
            cachedAt = nowMs;
            cachedKey = wanted;
            if (first) {
                waitedBuilds++;
                cached = SkyScape.build(p, COLS, ROWS);
            } else {
                BUILDER.execute(() -> {
                    try { cached = SkyScape.build(p, COLS, ROWS); } finally { building.set(false); }
                });
            }
        }
        return cached;
    }

    @Override public String previewTitle() { return "Atmosphere looks"; }

    @Override public List<Previewable.Item> previewItems() {
        List<Previewable.Item> out = new ArrayList<>();
        out.add(new Previewable.Item("Natural", "Natural", "Clouds, glow and stars that follow the time of day."));
        out.add(new Previewable.Item("Sunset", "Sunset", "Gold and rose evening with long streaked clouds."));
        out.add(new Previewable.Item("Aurora", "Aurora", "Slow curtains of polar light."));
        out.add(new Previewable.Item("Nebula", "Nebula", "A soft river of deep-space cloud."));
        out.add(new Previewable.Item("Overcast", "Overcast", "A heavy, moody cloud deck."));
        return out;
    }

    @Override public String previewSelected() { return look.get(); }

    @Override public void previewChoose(String id) { look.set(id); }

    /**
     * Preview sample spacing in menu units. Each piece is one GPU vertical gradient, so narrow columns with a
     * colour stop every few units give a smooth picture for a few hundred draws per tile.
     */
    private static final float ACROSS = 2f, DOWN = 5f;
    private static final class Picture { int cols, rows; int[] px; float seconds; }
    private final java.util.HashMap<String, Picture> pictures = new java.util.HashMap<>();
    private float refreshedAt = -1;

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        boolean natural = item.id().equals("Natural");
        boolean sunset = item.id().equals("Sunset");
        long ticks = natural ? 6000 : item.id().equals("Overcast") ? 5000 : sunset ? 12250 : 18000;
        int top = natural ? 0xFF5C86C4 : sunset ? 0xFF34456E : ticks == 18000 ? 0xFF060A14 : 0xFF525C6C;
        int bottom = natural ? 0xFFBFD4EC : sunset ? 0xFFC98A6A : ticks == 18000 ? 0xFF17202E : 0xFF8A93A2;
        float sky = (float) Math.floor(h * 0.82f);
        int cols = Math.max(2, (int) Math.ceil(w / ACROSS) + 1), rows = Math.max(2, (int) Math.ceil(sky / DOWN) + 1);
        Picture p = pictures.get(item.id());
        boolean missing = p == null || p.cols != cols || p.rows != rows;
        // drawn once, then redrawn now and again, at most one picture per frame
        if (missing || Math.abs(seconds - p.seconds) > 1f && seconds != refreshedAt) {
            if (p == null || p.cols != cols || p.rows != rows) { p = new Picture(); p.cols = cols; p.rows = rows; pictures.put(item.id(), p); }
            else refreshedAt = seconds;
            double yaw = sunset ? Math.PI : -Math.PI / 2; // west for the sunset, north for the others
            p.px = picture(SkyScape.build(params(item.id(), ticks, seconds), 96, 28), yaw, w, sky, cols, rows, top, bottom);
            p.seconds = seconds;
        }
        float cw = w / (cols - 1), rh = sky / (rows - 1);
        for (int j = 0; j + 1 < rows; j++) {
            for (int i = 0; i + 1 < cols; i++) {
                r.fillGradientV(x + i * cw, y + j * rh, cw, rh, ColorUtil.lerp(p.px[j * cols + i], p.px[j * cols + i + 1], 0.5f),
                        ColorUtil.lerp(p.px[(j + 1) * cols + i], p.px[(j + 1) * cols + i + 1], 0.5f));
            }
        }
        r.fillRoundRect(x, y + sky, w, h - sky, 0, 0xFF08080A);
    }

    /**
     * Samples a wide-angle view of the dome (horizon near the bottom, looking toward yaw) on a grid, blending the
     * corner colours across each piece of sky so there are no visible facets.
     */
    public static int[] picture(List<SoftQuad> quads, double yaw, float w, float h, int cols, int rows, int top, int bottom) {
        int[] out = new int[cols * rows];
        for (int j = 0; j < rows; j++) {
            int c = ColorUtil.lerp(top, bottom, j / (float) (rows - 1));
            for (int i = 0; i < cols; i++) out[j * cols + i] = c;
        }
        double fx = Math.cos(yaw), fz = Math.sin(yaw), focal = w * 0.55;
        double sx = w / (cols - 1), sy = h / (rows - 1);
        double[] px = new double[4], py = new double[4];
        for (SoftQuad q : quads) {
            boolean ok = true;
            for (int i = 0; i < 4 && ok; i++) {
                double[] v = q.v()[i];
                double depth = v[0] * fx + v[2] * fz, side = v[0] * -fz + v[2] * fx;
                if (depth < 0.15) ok = false;
                else {
                    px[i] = (w / 2 + side / depth * focal) / sx;
                    py[i] = (h * 0.95 - v[1] / depth * focal) / sy;
                }
            }
            if (!ok) continue;
            triangle(out, cols, rows, px, py, q.argb(), 0, 1, 2);
            triangle(out, cols, rows, px, py, q.argb(), 0, 2, 3);
        }
        return out;
    }

    private static void triangle(int[] out, int cols, int rows, double[] px, double[] py, int[] argb, int a, int b, int c) {
        double area = (px[b] - px[a]) * (py[c] - py[a]) - (px[c] - px[a]) * (py[b] - py[a]);
        if (Math.abs(area) < 1e-9) return;
        int x0 = Math.max(0, (int) Math.ceil(Math.min(px[a], Math.min(px[b], px[c])))), x1 = Math.min(cols - 1, (int) Math.floor(Math.max(px[a], Math.max(px[b], px[c]))));
        int y0 = Math.max(0, (int) Math.ceil(Math.min(py[a], Math.min(py[b], py[c])))), y1 = Math.min(rows - 1, (int) Math.floor(Math.max(py[a], Math.max(py[b], py[c]))));
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                double wb = ((x - px[a]) * (py[c] - py[a]) - (px[c] - px[a]) * (y - py[a])) / area;
                double wc = ((px[b] - px[a]) * (y - py[a]) - (x - px[a]) * (py[b] - py[a])) / area;
                double wa = 1 - wb - wc;
                if (wa < -1e-9 || wb < -1e-9 || wc < -1e-9) continue;
                double al = (wa * (argb[a] >>> 24) + wb * (argb[b] >>> 24) + wc * (argb[c] >>> 24)) / 255.0;
                if (al <= 0.003) continue;
                int old = out[y * cols + x], mixed = 0xFF000000;
                for (int shift = 16; shift >= 0; shift -= 8) {
                    double v = wa * ((argb[a] >> shift) & 255) + wb * ((argb[b] >> shift) & 255) + wc * ((argb[c] >> shift) & 255);
                    mixed |= (int) Math.min(255, Math.round(((old >> shift) & 255) * (1 - al) + v * al)) << shift;
                }
                out[y * cols + x] = mixed;
            }
        }
    }
}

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
    }

    private SkyScape.Params params(String lookName, long ticks, double seconds) {
        return new SkyScape.Params(lookName, ticks, seconds, clouds.get(), cover.getFloat() / 100f, opacity.getFloat() / 100f,
                drift.getFloat(), stars.get(), starAmount.getFloat() / 100f, twinkle.get(), shooting.get(),
                glow.getFloat() / 100f, aurora.getFloat() / 100f, tint.getFloat() / 100f);
    }

    /**
     * The dome for this moment. A changed setting rebuilds it at once; drifting clouds and stars are refreshed ten
     * times a second on a background thread, so a frame never waits for them.
     */
    public List<SoftQuad> dome(long ticks, long nowMs) {
        StringBuilder key = new StringBuilder();
        for (var s : settings()) key.append(s.get()).append(',');
        boolean changed = !key.toString().equals(cachedKey);
        if (changed || (nowMs - cachedAt >= 100 || nowMs < cachedAt) && building.compareAndSet(false, true)) {
            SkyScape.Params p = params(look.get(), ticks, (nowMs % 3_600_000L) / 1000.0);
            cachedAt = nowMs;
            cachedKey = key.toString();
            if (changed) {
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

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        boolean natural = item.id().equals("Natural");
        boolean sunset = item.id().equals("Sunset");
        long ticks = natural ? 6000 : item.id().equals("Overcast") ? 5000 : sunset ? 12250 : 18000;
        int top = natural ? 0xFF5C86C4 : sunset ? 0xFF34456E : ticks == 18000 ? 0xFF060A14 : 0xFF525C6C;
        int bottom = natural ? 0xFFBFD4EC : sunset ? 0xFFC98A6A : ticks == 18000 ? 0xFF17202E : 0xFF8A93A2;
        float sky = h * 0.82f;
        r.fillGradientV(x, y, w, sky, top, bottom);
        r.fillRoundRect(x, y + sky, w, h - sky, 0, 0xFF08080A);
        double yaw = sunset ? Math.PI : -Math.PI / 2; // west for the sunset, north for the others
        r.pushClip(x, y, w, sky);
        preview(r, SkyScape.build(params(item.id(), ticks, seconds), 40, 12), yaw, x, y, w, sky);
        r.popClip();
    }

    /** A simple wide-angle view of the dome: horizon near the bottom of the box, looking toward yaw. */
    public static void preview(Renderer r, List<SoftQuad> quads, double yaw, float x, float y, float w, float h) {
        double fx = Math.cos(yaw), fz = Math.sin(yaw), focal = w * 0.55;
        float[] px = new float[4], py = new float[4];
        for (SoftQuad q : quads) {
            boolean ok = true, seen = false;
            for (int i = 0; i < 4 && ok; i++) {
                double[] v = q.v()[i];
                double depth = v[0] * fx + v[2] * fz, side = v[0] * -fz + v[2] * fx;
                if (depth < 0.15) { ok = false; break; }
                px[i] = (float) (x + w / 2 + side / depth * focal);
                py[i] = (float) (y + h * 0.95 - v[1] / depth * focal);
                seen |= px[i] >= x && px[i] <= x + w && py[i] >= y && py[i] <= y + h;
            }
            if (!ok || !seen) continue;
            int a = 0, red = 0, g = 0, b = 0;
            for (int c : q.argb()) { a += ColorUtil.a(c); red += ColorUtil.r(c); g += ColorUtil.g(c); b += ColorUtil.b(c); }
            if (a >= 8) r.fillQuad(px[0], py[0], px[1], py[1], px[2], py[2], px[3], py[3], ColorUtil.argb(a / 4, red / 4, g / 4, b / 4));
        }
    }
}

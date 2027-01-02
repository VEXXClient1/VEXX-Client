package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.Scene3D;
import dev.vexx.client.visual.Shapes;
import dev.vexx.client.visual.Tones;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** A trail of light along the path you walked. Real geometry, so colour and size apply to every style. Client side only. */
@SuppressWarnings("this-escape")
public final class ParticleTrail extends Module implements WorldCosmetic, Previewable {
    public static final String[] STYLES = {"Ribbon", "Twin", "Comet", "Sparkle", "Shards", "Footsteps"};

    private final Setting.Mode style = add(new Setting.Mode("Style", "Look of the trail.", "Ribbon", STYLES));
    private final Setting.Mode theme = add(new Setting.Mode("Colours", "Colour theme. Custom uses your two colours below.", Tones.CUSTOM, Tones.NAMES));
    private final Setting.Color colour = add(new Setting.Color("Colour", "Start colour of the trail.", 0xFFB8B8C0));
    private final Setting.Color colour2 = add(new Setting.Color("Second colour", "The trail moves between the two colours.", 0xFFFFFFFF));
    private final Setting.Num size = add(new Setting.Num("Particle size", "Width of the trail and size of its pieces.", 0.9, 0.3, 2.0, 0.1));
    private final Setting.Num spacing = add(new Setting.Num("Spacing", "Distance between sparkles, shards and footsteps, in blocks.", 0.25, 0.1, 1.0, 0.05));
    private final Setting.Num height = add(new Setting.Num("Height", "Height above your feet, in blocks. Footsteps stay on the ground.", 0.9, 0.0, 2.0, 0.1));
    private final Setting.Num life = add(new Setting.Num("Ribbon time", "Seconds the trail stays visible.", 0.9, 0.3, 3.0, 0.1));
    private final Setting.Num opacity = add(new Setting.Num("Opacity", "How bright the trail is, in percent.", 90, 20, 100, 5));

    /** A point of the walked path: feet position, when, and how far along the whole path it is. */
    record Point(double x, double y, double z, long ms, double dist) {}

    private final ArrayDeque<Point> path = new ArrayDeque<>();
    private double travelled;
    /** What the last frame drew, for tests: faces and path segments. */
    public volatile int lastFaces, lastSegments;

    public ParticleTrail() {
        super("particle_trail", "Particle Trail", "Leaves a ribbon, sparks or footsteps behind you as you move. Right-click to preview.", Restriction.NONE, Category.VISUALS);
        colour.showWhen(() -> theme.get().equals(Tones.CUSTOM));
        colour2.showWhen(() -> theme.get().equals(Tones.CUSTOM));
        spacing.showWhen(() -> List.of("Sparkle", "Shards", "Footsteps").contains(style.get()));
        height.showWhen(() -> !style.get().equals("Footsteps"));
    }

    @Override protected void onDisable() {
        path.clear();
        lastFaces = 0;
        lastSegments = 0;
    }

    public String theme() { return theme.get(); }

    public void setTheme(String name) { theme.set(name); }

    private Tones tones() { return Tones.of(theme.get(), colour.get(), colour2.get()); }

    @Override
    public void emitWorld(GameSnapshot g, List<WorldCosmetic.Face> out) {
        lastFaces = 0;
        lastSegments = 0;
        if (!g.inWorld()) { path.clear(); return; }
        long now = g.nowMs(), keep = (long) (life.get() * 1000);
        double x = g.playerX(), y = g.playerY(), z = g.playerZ();
        Point last = path.peekLast();
        if (last != null && Math.abs(last.x - x) + Math.abs(last.y - y) + Math.abs(last.z - z) > 8) { path.clear(); last = null; } // teleport
        double step = last == null ? 0 : Math.sqrt((x - last.x) * (x - last.x) + (y - last.y) * (y - last.y) + (z - last.z) * (z - last.z));
        if (last == null || step > 0.08) {
            travelled += step;
            path.addLast(new Point(x, y, z, now, travelled));
        }
        while (!path.isEmpty() && now - path.peekFirst().ms > keep) path.pollFirst();
        if (path.size() < 2) return;
        lastSegments = path.size() - 1;
        int before = out.size();
        build(out, style.get(), tones(), path, now, new double[]{g.camX(), g.camY(), g.camZ()});
        lastFaces = out.size() - before;
    }

    private static double[] lifted(Point p, double up, double side, Point next) {
        double sx = 0, sz = 0;
        if (side != 0) {
            double dx = next.x - p.x, dz = next.z - p.z, l = Math.hypot(dx, dz);
            if (l > 1e-6) { sx = -dz / l * side; sz = dx / l * side; }
        }
        return new double[]{p.x + sx, p.y + up, p.z + sz};
    }

    /** Turns a path (oldest point first) into geometry as it looks at {@code now}, seen from {@code eye}. */
    void build(List<WorldCosmetic.Face> out, String kind, Tones t, Collection<Point> points, long now, double[] eye) {
        List<Point> p = new ArrayList<>(points);
        if (p.size() < 2) return;
        double keep = life.get() * 1000, sz = size.get(), h = height.get(), a = opacity.get() / 100.0;
        switch (kind) {
            case "Ribbon" -> ribbon(out, p, now, eye, t, h, 0, 0.09 * sz, a);
            case "Twin" -> {
                ribbon(out, p, now, eye, t, h + 0.32, 0.22, 0.04 * sz, a);
                ribbon(out, p, now, eye, t, h - 0.32, -0.22, 0.04 * sz, a);
            }
            case "Comet" -> {
                for (int i = 1; i < p.size(); i++) {
                    double fa = fade(p.get(i - 1), now, keep), fb = fade(p.get(i), now, keep);
                    double[] from = lifted(p.get(i - 1), h, 0, p.get(i)), to = lifted(p.get(i), h, 0, p.get(i));
                    Shapes.band(out, from, to, eye, 0.3 * sz * fa * fa, 0.3 * sz * fb * fb, Shapes.alpha(t.secondary(), 0.28 * a * fb));
                    Shapes.band(out, from, to, eye, 0.12 * sz * fa * fa, 0.12 * sz * fb * fb, Shapes.alpha(t.primary(), 0.9 * a * fb));
                }
                Point head = p.get(p.size() - 1);
                double f = fade(head, now, keep);
                Shapes.glow(out, lifted(head, h, 0, head), eye, 0.14 * sz * f, t.primary(), t.highlight(), a * f);
            }
            case "Footsteps" -> along(p, Math.max(spacing.get(), 0.55), (index, from, to, k) -> {
                double f = fade(from, now, keep);
                double dx = to.x - from.x, dz = to.z - from.z, l = Math.hypot(dx, dz);
                if (l < 1e-6) return;
                double fx = dx / l, fz = dz / l, side = index % 2 == 0 ? 0.14 : -0.14;
                double cx = from.x + dx * k - fz * side, cy = from.y + (to.y - from.y) * k + 0.02, cz = from.z + dz * k + fx * side;
                int rgb = index % 2 == 0 ? t.primary() : t.secondary();
                print(out, cx, cy, cz, fx, fz, 0.16 * sz, 0.09 * sz, Shapes.alpha(rgb, a * f));              // sole
                print(out, cx + fx * 0.02 * sz, cy + 0.002, cz + fz * 0.02 * sz, fx, fz, 0.08 * sz, 0.04 * sz, Shapes.alpha(t.highlight(), a * f));
                print(out, cx - fx * 0.22 * sz, cy, cz - fz * 0.22 * sz, fx, fz, 0.06 * sz, 0.07 * sz, Shapes.alpha(rgb, a * f));  // heel
            });
            case "Shards" -> along(p, spacing.get(), (index, from, to, k) -> {
                double f = fade(from, now, keep), age = (now - from.ms) / 1000.0;
                double[] c = {from.x + (to.x - from.x) * k + (Shapes.noise(index, 1) - 0.5) * 0.45,
                        from.y + (to.y - from.y) * k + h + (Shapes.noise(index, 2) - 0.5) * 0.7 - 0.22 * age * age,
                        from.z + (to.z - from.z) * k + (Shapes.noise(index, 3) - 0.5) * 0.45};
                double roll = Shapes.noise(index, 4) * 6.28 + age * (index % 2 == 0 ? 3 : -3);
                Shapes.diamond(out, c, eye, 0.055 * sz * f, 0.2 * sz * f, roll, Shapes.alpha(index % 2 == 0 ? t.primary() : t.secondary(), a * f));
                Shapes.diamond(out, c, eye, 0.02 * sz * f, 0.1 * sz * f, roll, Shapes.alpha(t.highlight(), a * f));
            });
            default -> along(p, spacing.get(), (index, from, to, k) -> { // Sparkle
                double f = fade(from, now, keep), age = (now - from.ms) / 1000.0;
                double[] c = {from.x + (to.x - from.x) * k + (Shapes.noise(index, 1) - 0.5) * 0.5,
                        from.y + (to.y - from.y) * k + h + (Shapes.noise(index, 2) - 0.5) * 0.7 + 0.12 * age,
                        from.z + (to.z - from.z) * k + (Shapes.noise(index, 3) - 0.5) * 0.5};
                double twinkle = 0.65 + 0.35 * Math.sin(now * 0.008 + Shapes.noise(index, 4) * 6.28);
                Shapes.star(out, c, eye, 0.11 * sz * f * twinkle, Shapes.noise(index, 5) * 1.5,
                        index % 3 == 0 ? t.secondary() : t.primary(), t.highlight(), a * f);
            });
        }
    }

    private static double fade(Point p, long now, double keep) { return Math.max(0, Math.min(1, 1.0 - (now - p.ms) / keep)); }

    private void ribbon(List<WorldCosmetic.Face> out, List<Point> p, long now, double[] eye, Tones t, double up, double side, double half, double a) {
        double keep = life.get() * 1000;
        for (int i = 1; i < p.size(); i++) {
            Point from = p.get(i - 1), to = p.get(i);
            double fa = fade(from, now, keep), fb = fade(to, now, keep);
            double[] u = lifted(from, up, side, to), v = lifted(to, up, side, i + 1 < p.size() ? p.get(i + 1) : to);
            if (side != 0 && i + 1 >= p.size()) v = new double[]{u[0] + to.x - from.x, u[1] + to.y - from.y, u[2] + to.z - from.z};
            int c = ParticleAura.blend(t.primary(), t.secondary(), 0.5 + 0.5 * Math.sin((now - to.ms) * 0.006 - now * 0.004));
            // a wide faint band for the glow and a narrow bright core
            Shapes.band(out, u, v, eye, half * 2.6 * fa, half * 2.6 * fb, Shapes.alpha(c, 0.22 * a * fb));
            Shapes.band(out, u, v, eye, half * fa, half * fb, Shapes.alpha(c, 0.9 * a * fb));
        }
    }

    private interface Mark { void at(long index, Point from, Point to, double k); }

    /** Calls {@code mark} every {@code gap} blocks of path. Places are fixed to the path, so nothing slides as it ages. */
    private static void along(List<Point> p, double gap, Mark mark) {
        int made = 0;
        for (int i = 1; i < p.size() && made < 160; i++) {
            Point from = p.get(i - 1), to = p.get(i);
            double len = to.dist - from.dist;
            if (len < 1e-9) continue;
            for (long n = (long) Math.floor(from.dist / gap) + 1; n * gap <= to.dist && made < 160; n++, made++) {
                mark.at(n, from, to, (n * gap - from.dist) / len);
            }
        }
    }

    /** A small flat quad on the ground, pointing along (fx, fz). */
    private static void print(List<WorldCosmetic.Face> out, double x, double y, double z, double fx, double fz, double halfLen, double halfWide, int argb) {
        if (argb >>> 24 <= 2) return;
        double rx = -fz, rz = fx;
        double[][] v = {{x + fx * halfLen, y, z + fz * halfLen}, {x + rx * halfWide, y, z + rz * halfWide},
                {x - fx * halfLen, y, z - fz * halfLen}, {x - rx * halfWide, y, z - rz * halfWide}};
        out.add(new WorldCosmetic.Face(v, argb));
        out.add(new WorldCosmetic.Face(new double[][]{v[3], v[2], v[1], v[0]}, argb));
    }

    // ---- previews in the menu ----

    @Override public String previewTitle() { return "Particle trail"; }

    @Override public List<Previewable.Item> previewItems() {
        List<Previewable.Item> items = new ArrayList<>();
        String[] about = {"One smooth band of light.", "Two thin bands side by side.", "A bright head with a tapering tail.",
                "Twinkling four-point stars.", "Turning slivers that fall away.", "Glowing prints on the ground."};
        for (int i = 0; i < STYLES.length; i++) items.add(new Previewable.Item("s:" + STYLES[i], STYLES[i], about[i]));
        for (String n : Tones.NAMES) items.add(new Previewable.Item("c:" + n, n, n.equals(Tones.CUSTOM) ? "Your two custom colours." : "The " + n + " theme."));
        return items;
    }

    @Override public String previewSelected() { return "s:" + style.get(); }

    @Override public boolean isSelected(String id) { return id.equals("s:" + style.get()) || id.equals("c:" + theme.get()); }

    @Override public boolean enableOnChoose() { return true; }

    @Override public void previewChoose(String id) {
        if (id.startsWith("s:")) style.set(id.substring(2));
        else if (id.startsWith("c:")) theme.set(id.substring(2));
    }

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        boolean styleCard = item.id().startsWith("s:");
        String kind = styleCard ? item.id().substring(2) : style.get();
        Tones t = styleCard ? tones() : Tones.of(item.id().substring(2), colour.get(), colour2.get());
        // the player stands at the origin, having walked a gentle curve to get there
        long now = (long) (seconds * 1000);
        List<Point> walk = new ArrayList<>();
        int n = 22;
        double run = 2.4, dist = seconds * 2.2;
        Point prev = null;
        for (int i = 0; i <= n; i++) {
            double back = run * (n - i) / n;
            double px = Math.sin(back * 1.9) * 0.45, pz = -back - 0.25;
            double d = prev == null ? dist : prev.dist + Math.hypot(px - prev.x, pz - prev.z);
            prev = new Point(px, 0, pz, now - (long) (life.get() * 900 * back / run), d);
            walk.add(prev);
        }
        Scene3D cam = Scene3D.camera(1.3 + 0.25 * Math.sin(seconds * 0.6), 0.5, 0.8, 3.0).aimedAt(-1.1);
        List<WorldCosmetic.Face> faces = new ArrayList<>();
        build(faces, kind, t, walk, now, cam.eye());
        cam.draw(r, x, y, w, h, null, faces);
    }
}

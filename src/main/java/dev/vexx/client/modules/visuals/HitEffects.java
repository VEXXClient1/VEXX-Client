package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.Projector;
import dev.vexx.client.visual.Scene3D;
import dev.vexx.client.visual.Shapes;
import dev.vexx.client.visual.Tones;
import dev.vexx.client.visual.WorldCosmetic;
import dev.vexx.client.visual.SoftCosmetic;
import dev.vexx.client.visual.SoftQuad;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A short flash of light where your hit lands, with an optional hit marker on the crosshair. Purely visual: it only
 * watches attacks you make and changes nothing about them. Blocks hide it like anything else in the world.
 */
@SuppressWarnings("this-escape")
public final class HitEffects extends Module implements SoftCosmetic, Overlay, Previewable {
    public static final String[] STYLES = {"Burst", "Ring", "Slash", "Sparks"};

    public final Setting.Mode style = add(new Setting.Mode("Style", "Shape of the effect. Right-click the module for moving pictures.", "Burst", STYLES));
    public final Setting.Mode theme = add(new Setting.Mode("Colours", "Colour theme. Custom uses the colour below.", Tones.CUSTOM, Tones.NAMES));
    public final Setting.Color colour = add(new Setting.Color("Colour", "Colour of the light.", 0xFFE8EAF2));
    public final Setting.Num size = add(new Setting.Num("Size", "Size of the effect.", 1.0, 0.4, 2.5, 0.1));
    public final Setting.Num time = add(new Setting.Num("Duration", "How long it lasts, in seconds.", 0.35, 0.15, 1.2, 0.05));
    public final Setting.Bool marker = add(new Setting.Bool("Hit marker", "Four short strokes around the crosshair when you hit.", true));

    private int light() { return Tones.of(theme.get(), colour.get(), colour.get()).primary(); }

    private static final class Hit {
        final double x, y, z;
        final int seed;
        long start = -1;

        Hit(double x, double y, double z, int seed) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.seed = seed;
        }
    }

    private final List<Hit> hits = new ArrayList<>();
    private int count;

    public HitEffects() {
        super("hit_effects", "Hit Effects", "A burst, ring, slash or sparks where your hit lands. Visual only. Right-click to preview.", Restriction.NONE, Category.VISUALS);
        colour.showWhen(() -> theme.get().equals(Tones.CUSTOM));
    }

    /** Records a hit at a world position. Its clock starts when it is first drawn. */
    public void hit(double x, double y, double z) {
        if (!isEnabled()) return;
        if (hits.size() >= 12) hits.remove(0);
        hits.add(new Hit(x, y, z, ++count));
    }

    public int live() { return hits.size(); }

    @Override protected void onDisable() { hits.clear(); }

    @Override
    public void emitSoft(GameSnapshot g, List<SoftQuad> out) {
        if (!g.inWorld()) { hits.clear(); return; }
        long now = g.nowMs();
        double life = time.get() * 1000;
        for (Hit h : hits) if (h.start < 0) h.start = now;
        hits.removeIf(h -> now - h.start >= life);
        for (Hit h : hits) {
            // face the camera, and sit a little in front of the body so it is not buried inside it
            double dx = g.camX() - h.x, dy = g.camY() - h.y, dz = g.camZ() - h.z;
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 0.3) continue;
            dx /= len; dy /= len; dz /= len;
            double rl = Math.max(1e-6, Math.hypot(dx, dz));
            double[] right = {-dz / rl, 0, dx / rl};
            double[] up = {right[1] * dz - right[2] * dy, right[2] * dx - right[0] * dz, right[0] * dy - right[1] * dx};
            if (up[1] < 0) up = new double[]{-up[0], -up[1], -up[2]};
            double pull = Math.min(0.6, len * 0.5);
            double[] c = {h.x + dx * pull, h.y + dy * pull, h.z + dz * pull};
            for (double[][] f : shape(style.get(), (float) ((now - h.start) / life), h.seed)) {
                double[][] v = new double[4][];
                int[] col = new int[4];
                for (int i = 0; i < 4; i++) {
                    double sx = f[i][0] * size.get(), sy = f[i][1] * size.get();
                    v[i] = new double[]{c[0] + right[0] * sx + up[0] * sy, c[1] + right[1] * sx + up[1] * sy, c[2] + right[2] * sx + up[2] * sy};
                    col[i] = (Math.round((float) Math.max(0, Math.min(1, f[i][2])) * 255) << 24) | (light() & 0xFFFFFF);
                }
                out.add(new SoftQuad(v, col));
            }
        }
    }

    /** The flat shape at age k (0 to 1): faces of four {right, up, alpha} corners, in blocks. */
    public static List<double[][]> shape(String style, float k, int seed) {
        List<double[][]> out = new ArrayList<>();
        double fade = 1 - k * k, ease = 1 - (1 - k) * (1 - k) * (1 - k);
        Random r = new Random(seed * 977L);
        switch (style) {
            case "Ring" -> {
                ring(out, 0.15 + 0.75 * ease, 0.09 * (1 - k) + 0.015, fade);
                ring(out, 0.08 + 0.45 * ease, 0.04, fade * 0.6);
            }
            case "Slash" -> {
                double tilt = 0.5 + r.nextDouble() * 0.6;
                for (int s = 0; s < 2; s++) {
                    double a = (s == 0 ? tilt : -tilt), reach = 0.3 + 0.55 * ease;
                    streak(out, -Math.cos(a) * reach, -Math.sin(a) * reach, Math.cos(a) * reach, Math.sin(a) * reach, 0.07 * (1 - k) + 0.008, fade * (s == 0 ? 1 : 0.75));
                }
            }
            case "Sparks" -> {
                for (int i = 0; i < 30; i++) {
                    // already thrown a little way out on the first frame, so a short effect still reads
                    double a = i * Math.PI * 2 / 30 + r.nextDouble() * 0.35, v = (0.55 + r.nextDouble() * 0.6) * (0.4 + 0.6 * ease);
                    double x = Math.cos(a) * v, y = Math.sin(a) * v - 0.45 * k * k;
                    double tail = 0.34 * (1 - 0.6 * k);
                    streak(out, x - Math.cos(a) * tail, y - Math.sin(a) * tail, x + Math.cos(a) * 0.05, y + Math.sin(a) * 0.05, 0.05 * (1 - 0.5 * k), fade);
                }
                // a four-pointed flash where the blow landed
                double flash = 0.42 * (1 - k) + 0.05;
                streak(out, -flash, 0, flash, 0, 0.09 * (1 - k) + 0.01, fade);
                streak(out, 0, -flash, 0, flash, 0.09 * (1 - k) + 0.01, fade);
            }
            default -> {
                for (int i = 0; i < 10; i++) {
                    double a = i * Math.PI * 2 / 10 + r.nextDouble() * 0.4, inner = 0.08 + 0.45 * ease;
                    double outer = inner + (0.22 + 0.3 * r.nextDouble()) * (1 - 0.5 * k);
                    streak(out, Math.cos(a) * inner, Math.sin(a) * inner, Math.cos(a) * outer, Math.sin(a) * outer, 0.04 * (1 - k) + 0.006, fade);
                }
                ring(out, 0.05 + 0.3 * ease, 0.12 * (1 - k) + 0.01, fade * (1 - k));
            }
        }
        return out;
    }

    private static void ring(List<double[][]> out, double r, double width, double alpha) {
        for (int i = 0; i < 28; i++) {
            double a0 = i * Math.PI * 2 / 28, a1 = (i + 1) * Math.PI * 2 / 28;
            for (int side = -1; side <= 1; side += 2) {
                double e = Math.max(0, r + side * width);
                out.add(new double[][]{{Math.cos(a0) * r, Math.sin(a0) * r, alpha}, {Math.cos(a1) * r, Math.sin(a1) * r, alpha},
                        {Math.cos(a1) * e, Math.sin(a1) * e, 0}, {Math.cos(a0) * e, Math.sin(a0) * e, 0}});
            }
        }
    }

    /** A needle of light that is bright in the middle and pointed at both ends. */
    private static void streak(List<double[][]> out, double x0, double y0, double x1, double y1, double width, double alpha) {
        double dx = x1 - x0, dy = y1 - y0, l = Math.max(1e-6, Math.hypot(dx, dy));
        double nx = -dy / l * width, ny = dx / l * width, mx = (x0 + x1) / 2, my = (y0 + y1) / 2;
        out.add(new double[][]{{x0, y0, 0}, {mx + nx, my + ny, alpha}, {x1, y1, 0}, {mx - nx, my - ny, alpha}});
    }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        if (!marker.get() || hits.isEmpty()) return;
        Hit last = hits.get(hits.size() - 1);
        float k = last.start < 0 ? 0f : (float) Math.min(1, (g.nowMs() - last.start) / (time.get() * 1000));
        int c = ColorUtil.withAlpha(light(), Math.round(255 * (1f - k)));
        float cx = sw / 2f, cy = sh / 2f, a = 4f + 2f * k, b = a + 4f;
        for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) r.drawLine(cx + sx * a, cy + sy * a, cx + sx * b, cy + sy * b, 1f, c);
    }

    @Override public String previewTitle() { return "Hit effect styles"; }

    @Override public List<Previewable.Item> previewItems() {
        return List.of(new Previewable.Item("Burst", "Burst", "Needles of light thrown outward."),
                new Previewable.Item("Ring", "Ring", "A clean shockwave."),
                new Previewable.Item("Slash", "Slash", "Two crossing cuts."),
                new Previewable.Item("Sparks", "Sparks", "Small embers that fall away."));
    }

    @Override public String previewSelected() { return style.get(); }

    @Override public boolean enableOnChoose() { return true; }

    @Override public void previewChoose(String id) { style.set(id); }

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        float k = 0.1f + 0.65f * ((seconds % 1.1f) / 1.1f); // loops through the bright part, never blank
        Scene3D cam = Scene3D.camera(Scene3D.swing(seconds) * 0.6, 0.1, 1.2, 2.4);
        // the hit lands on the back of the mannequin, facing the camera
        double[] eye = cam.eye(), c = {0, 1.2, -0.3};
        double[][] f = Shapes.facing(c[0], c[1], c[2], eye[0], eye[1], eye[2]);
        List<WorldCosmetic.Face> faces = new ArrayList<>();
        for (double[][] q : shape(item.id(), k, 3)) {
            double[][] v = new double[4][];
            double a = 0;
            for (int i = 0; i < 4; i++) {
                double sx = q[i][0] * size.get(), sy = q[i][1] * size.get();
                v[i] = new double[]{c[0] + f[0][0] * sx + f[1][0] * sy, c[1] + f[0][1] * sx + f[1][1] * sy, c[2] + f[0][2] * sx + f[1][2] * sy};
                a = Math.max(a, q[i][2]);
            }
            faces.add(new WorldCosmetic.Face(v, ColorUtil.withAlpha(light(), (int) Math.round(a * 220))));
        }
        cam.draw(r, x, y, w, h, faces, null);
    }
}

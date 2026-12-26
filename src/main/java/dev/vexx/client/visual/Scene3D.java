package dev.vexx.client.visual;

import dev.vexx.client.gui.Renderer;
import dev.vexx.client.models.ModelDef;
import dev.vexx.client.models.ModelDraw;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A small live 3D view for the menu: a player mannequin on a floor, seen by a camera that swings slowly behind it.
 * Cosmetics are passed in as the same world faces the game draws, so the preview and the world cannot drift apart.
 */
public final class Scene3D {
    private final double[] eye;
    private final double sin, cos, pitchSin, pitchCos, dist, targetY;
    private final double span;
    private double targetZ;

    private Scene3D(double orbit, double pitch, double targetY, double span) {
        this.sin = Math.sin(orbit);
        this.cos = Math.cos(orbit);
        this.pitchSin = Math.sin(pitch);
        this.pitchCos = Math.cos(pitch);
        this.targetY = targetY;
        this.span = span;
        this.dist = span * 2.6;
        this.eye = new double[]{-sin * pitchCos * dist, targetY + pitchSin * dist, -cos * pitchCos * dist};
    }

    /**
     * A camera behind a player standing at the origin and facing +Z.
     *
     * @param orbit  radians around the player; 0 is straight behind
     * @param pitch  radians above the horizon
     * @param span   height in blocks that should fit the box
     */
    public static Scene3D camera(double orbit, double pitch, double targetY, double span) {
        return new Scene3D(orbit, pitch, targetY, span);
    }

    /** Aims the camera at a point in front of (positive) or behind the player, for effects that stretch away. */
    public Scene3D aimedAt(double z) {
        eye[2] += z - targetZ;
        targetZ = z;
        return this;
    }

    /** The slow swing used by the galleries. */
    public static double swing(float seconds) { return Math.sin(seconds * 0.7) * 0.95; }

    public double[] eye() { return eye.clone(); }

    /** Screen x, y and depth (larger is farther) of a world point inside a box. */
    public double[] project(double[] p, float x, float y, float w, float h) {
        double px = p[0], py = p[1] - targetY, pz = p[2] - targetZ;
        double right = -px * cos + pz * sin;
        double forward = px * sin + pz * cos;
        double depth = forward * pitchCos - py * pitchSin;
        double up = py * pitchCos + forward * pitchSin;
        double persp = dist / Math.max(0.2, dist + depth);
        double scale = Math.min(w, h) / span;
        return new double[]{x + w / 2.0 + right * persp * scale, y + h / 2.0 - up * persp * scale, depth};
    }

    private static final ModelDef BODY = ModelDef.builder("mannequin", "Mannequin", "Preview body")
            .humanoid(0xFF9295A0, 0xFF6E717C, 0xFF80838E, 0xFF5C5F69).build();

    private record Item(float[] xy, int argb, double depth) {}

    private void add(List<Item> into, double[][] v, int argb, float x, float y, float w, float h) {
        if (argb >>> 24 == 0) return;
        float[] xy = new float[8];
        double depth = 0;
        for (int i = 0; i < 4; i++) {
            double[] s = project(v[i], x, y, w, h);
            xy[i * 2] = (float) s[0];
            xy[i * 2 + 1] = (float) s[1];
            depth += s[2];
        }
        into.add(new Item(xy, argb, depth / 4));
    }

    private static double[] mix(double[] a, double[] b, double t) {
        return new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private void body(List<Item> into, float x, float y, float w, float h) {
        for (ModelDraw.Quad q : ModelDraw.quads(BODY, 0, 0, 0, 0, 1.0 / 16.0, 0, ModelFaces.eye(eye[0], eye[1], eye[2]))) {
            double[][] v = q.world();
            int argb = 0xFF000000 | (ModelDraw.shade(q.color(), q.shade()) & 0xFFFFFF);
            // cut into small tiles, so that rings and particles sort correctly around the body
            int nu = tiles(v[0], v[1]), nv = tiles(v[1], v[2]);
            for (int i = 0; i < nu; i++) {
                for (int j = 0; j < nv; j++) {
                    double u0 = (double) i / nu, u1 = (double) (i + 1) / nu, w0 = (double) j / nv, w1 = (double) (j + 1) / nv;
                    add(into, new double[][]{
                            mix(mix(v[0], v[1], u0), mix(v[3], v[2], u0), w0), mix(mix(v[0], v[1], u1), mix(v[3], v[2], u1), w0),
                            mix(mix(v[0], v[1], u1), mix(v[3], v[2], u1), w1), mix(mix(v[0], v[1], u0), mix(v[3], v[2], u0), w1)}, argb, x, y, w, h);
                }
            }
        }
    }

    private static int tiles(double[] a, double[] b) {
        double l = Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
        return Math.max(1, (int) Math.ceil(l / 0.26));
    }

    private static void paint(Renderer r, List<Item> items) {
        items.sort(Comparator.comparingDouble(Item::depth).reversed());
        float[] xy = new float[items.size() * 8];
        int[] argb = new int[items.size()];
        for (int i = 0; i < argb.length; i++) {
            System.arraycopy(items.get(i).xy, 0, xy, i * 8, 8);
            argb[i] = items.get(i).argb;
        }
        r.fillQuads(xy, argb, argb.length);
    }

    /**
     * Draws the view. {@code worn} is something on the player's back: it is painted over the mannequin, which is
     * correct because this camera always stays behind. {@code around} is sorted together with the mannequin.
     */
    public void draw(Renderer r, float x, float y, float w, float h, List<WorldCosmetic.Face> worn, List<WorldCosmetic.Face> around) {
        r.fillGradientV(x, y, w, h, 0xFF1C1D22, 0xFF08080A);
        r.pushClip(x, y, w, h);
        List<Item> floor = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            double a0 = i * Math.PI / 10, a1 = (i + 1) * Math.PI / 10;
            add(floor, new double[][]{{0, 0, 0}, {Math.cos(a0) * 0.9, 0, Math.sin(a0) * 0.9}, {Math.cos(a1) * 0.9, 0, Math.sin(a1) * 0.9}, {0, 0, 0}},
                    0x22FFFFFF, x, y, w, h);
        }
        paint(r, floor);
        List<Item> main = new ArrayList<>();
        body(main, x, y, w, h);
        if (around != null) for (WorldCosmetic.Face f : around) add(main, f.v(), f.argb(), x, y, w, h);
        paint(r, main);
        if (worn != null) {
            List<Item> back = new ArrayList<>();
            for (WorldCosmetic.Face f : worn) add(back, f.v(), f.argb(), x, y, w, h);
            paint(r, back);
        }
        r.popClip();
    }
}

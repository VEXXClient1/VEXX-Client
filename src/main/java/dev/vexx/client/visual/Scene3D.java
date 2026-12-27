package dev.vexx.client.visual;

import dev.vexx.client.gui.Renderer;
import dev.vexx.client.models.ModelDef;
import dev.vexx.client.models.ModelDraw;
import java.util.List;

/**
 * A small live 3D view for the menu: a player mannequin on a floor, seen by a camera that swings slowly behind it.
 * Cosmetics are passed in as the same world faces the game draws, so the preview and the world cannot drift apart.
 */
public final class Scene3D {
    private final double[] eye;
    private final double sin, cos, pitchSin, pitchCos, dist, targetY;
    private final double span, orbit, pitch;
    private double targetZ;

    private Scene3D(double orbit, double pitch, double targetY, double span) {
        this.orbit = orbit;
        this.pitch = pitch;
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

    /** Projected quads relative to the box's top-left corner, with their depth. Arrays are reused between calls. */
    private static final class Layer {
        float[] xy = new float[8 * 64];
        int[] argb = new int[64];
        double[] depth = new double[64];
        int[] order = new int[64], spare = new int[64];
        int n;

        void clear() { n = 0; }

        void grow() {
            int size = argb.length * 2;
            xy = java.util.Arrays.copyOf(xy, size * 8);
            argb = java.util.Arrays.copyOf(argb, size);
            depth = java.util.Arrays.copyOf(depth, size);
            order = new int[size];
            spare = new int[size];
        }

        /** Orders far to near; equal depths keep the order they were added in. */
        void sort() {
            for (int i = 0; i < n; i++) order[i] = i;
            merge(0, n);
        }

        private void merge(int from, int to) {
            if (to - from < 2) return;
            int mid = (from + to) >>> 1;
            merge(from, mid);
            merge(mid, to);
            if (depth[order[mid - 1]] >= depth[order[mid]]) return;
            System.arraycopy(order, from, spare, from, mid - from);
            for (int i = from, a = from, b = mid; a < mid; i++) {
                order[i] = b < to && depth[order[b]] > depth[spare[a]] ? order[b++] : spare[a++];
            }
        }
    }

    private void add(Layer into, double[][] v, int argb, float w, float h) {
        if (argb >>> 24 == 0) return;
        if (into.n == into.argb.length) into.grow();
        int k = into.n * 8;
        double depth = 0, scale = Math.min(w, h) / span;
        for (int i = 0; i < 4; i++) { // project(), without an array per corner
            double px = v[i][0], py = v[i][1] - targetY, pz = v[i][2] - targetZ;
            double right = -px * cos + pz * sin, forward = px * sin + pz * cos;
            double d = forward * pitchCos - py * pitchSin, up = py * pitchCos + forward * pitchSin;
            double persp = dist / Math.max(0.2, dist + d);
            into.xy[k + i * 2] = (float) (w / 2.0 + right * persp * scale);
            into.xy[k + i * 2 + 1] = (float) (h / 2.0 - up * persp * scale);
            depth += d;
        }
        into.argb[into.n] = argb;
        into.depth[into.n++] = depth / 4;
    }

    private static double[] mix(double[] a, double[] b, double t) {
        return new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private void body(Layer into, float w, float h) {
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
                            mix(mix(v[0], v[1], u1), mix(v[3], v[2], u1), w1), mix(mix(v[0], v[1], u0), mix(v[3], v[2], u0), w1)}, argb, w, h);
                }
            }
        }
    }

    private static int tiles(double[] a, double[] b) {
        double l = Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
        return Math.max(1, (int) Math.ceil(l / 0.26));
    }

    /**
     * The floor disc and mannequin look the same on every card that shares a camera and size, which is all of the
     * cards of one gallery in one frame, so they are worked out once and only moved into place for each card.
     */
    private static final class Backdrop {
        final double orbit, pitch, targetY, targetZ, span;
        final float w, h;
        final Layer floor = new Layer(), body = new Layer();

        Backdrop(Scene3D s, float w, float h) {
            this.orbit = s.orbit;
            this.pitch = s.pitch;
            this.targetY = s.targetY;
            this.targetZ = s.targetZ;
            this.span = s.span;
            this.w = w;
            this.h = h;
        }

        boolean matches(Scene3D s, float w, float h) {
            return orbit == s.orbit && pitch == s.pitch && targetY == s.targetY && targetZ == s.targetZ && span == s.span
                    && this.w == w && this.h == h;
        }
    }

    private static final int BACKDROPS = 4;
    private static final Backdrop[] backdrops = new Backdrop[BACKDROPS];
    private static int nextBackdrop;
    private static Layer around0 = new Layer(), worn0 = new Layer();

    /** Drops everything the previews keep between cards. Called when a gallery has closed. */
    public static void release() {
        java.util.Arrays.fill(backdrops, null);
        nextBackdrop = 0;
        around0 = new Layer();
        worn0 = new Layer();
    }

    /** Whether any preview data is being kept. For tests. */
    public static boolean holdsData() {
        for (Backdrop b : backdrops) if (b != null) return true;
        return around0.n > 0 || worn0.n > 0;
    }

    private Backdrop backdrop(float w, float h) {
        for (Backdrop b : backdrops) if (b != null && b.matches(this, w, h)) return b;
        Backdrop b = new Backdrop(this, w, h);
        for (int i = 0; i < 20; i++) {
            double a0 = i * Math.PI / 10, a1 = (i + 1) * Math.PI / 10;
            add(b.floor, new double[][]{{0, 0, 0}, {Math.cos(a0) * 0.9, 0, Math.sin(a0) * 0.9}, {Math.cos(a1) * 0.9, 0, Math.sin(a1) * 0.9}, {0, 0, 0}},
                    0x22FFFFFF, w, h);
        }
        b.floor.sort();
        body(b.body, w, h);
        b.body.sort();
        backdrops[nextBackdrop] = b;
        nextBackdrop = (nextBackdrop + 1) % BACKDROPS;
        return b;
    }

    /**
     * Sends two sorted layers to the renderer as one batch, merged far to near; {@code a} goes first on equal depth.
     * The arrays handed over are new each time: the game draws them later in the frame.
     */
    private static void paint(Renderer r, Layer a, Layer b, float x, float y) {
        int total = a.n + (b == null ? 0 : b.n);
        float[] xy = new float[total * 8];
        int[] argb = new int[total];
        for (int out = 0, i = 0, j = 0; out < total; out++) {
            boolean first = i < a.n && (b == null || j >= b.n || a.depth[a.order[i]] >= b.depth[b.order[j]]);
            Layer from = first ? a : b;
            int q = from.order[first ? i++ : j++];
            for (int k = 0; k < 8; k += 2) {
                xy[out * 8 + k] = x + from.xy[q * 8 + k];
                xy[out * 8 + k + 1] = y + from.xy[q * 8 + k + 1];
            }
            argb[out] = from.argb[q];
        }
        r.fillQuads(xy, argb, total);
    }

    private Layer layer(Layer into, List<WorldCosmetic.Face> faces, float w, float h) {
        into.clear();
        for (WorldCosmetic.Face f : faces) add(into, f.v(), f.argb(), w, h);
        into.sort();
        return into;
    }

    /**
     * Draws the view. {@code worn} is something on the player's back: it is painted over the mannequin, which is
     * correct because this camera always stays behind. {@code around} is sorted together with the mannequin.
     */
    public void draw(Renderer r, float x, float y, float w, float h, List<WorldCosmetic.Face> worn, List<WorldCosmetic.Face> around) {
        r.fillGradientV(x, y, w, h, 0xFF1C1D22, 0xFF08080A);
        r.pushClip(x, y, w, h);
        Backdrop back = backdrop(w, h);
        paint(r, back.floor, null, x, y);
        paint(r, back.body, around == null ? null : layer(around0, around, w, h), x, y);
        if (worn != null) paint(r, layer(worn0, worn, w, h), null, x, y);
        r.popClip();
    }
}

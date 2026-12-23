package dev.vexx.client.models;

import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.Projector;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Draws a {@link ModelDef} as real 3D: every face is rotated, shaded, culled when it faces away, sorted far to near
 * and filled as a polygon. Works for the in-world overlay and for the menu pictures alike.
 */
public final class ModelDraw {
    private ModelDraw() {}

    /** How world points reach the screen. */
    public interface View {
        /** @return {screenX, screenY} or null when the point cannot be shown (behind the camera). */
        float[] project(double x, double y, double z);

        /** Where the camera is. */
        double[] eye();
    }

    /** The in-game camera. */
    public static View worldView(Projector p, double ex, double ey, double ez) {
        return new View() {
            @Override public float[] project(double x, double y, double z) { return p.project(x, y, z); }
            @Override public double[] eye() { return new double[]{ex, ey, ez}; }
        };
    }

    /** A fixed front-on view tilted down by {@code pitchRad}, for pictures. The model stands at (0,0,0). */
    public static View pictureView(float centreX, float feetY, float pixelsPerBlock, double pitchRad) {
        double cp = Math.cos(pitchRad), sp = Math.sin(pitchRad);
        return new View() {
            @Override public float[] project(double x, double y, double z) {
                return new float[]{(float) (centreX + x * pixelsPerBlock), (float) (feetY - (y * cp - z * sp) * pixelsPerBlock)};
            }
            @Override public double[] eye() { return new double[]{0, sp * 1000 + 1.0, cp * 1000}; } // eye at about head height, so no standing model shows its underside
        };
    }

    /** One visible face, already in world space. */
    public record Quad(double[][] world, int color, double shade, List<ModelDef.Decal> decals, double depth) {}

    private static final double LX = 0.35, LY = 0.85, LZ = 0.40;

    private static double swingAngle(ModelDef.Limb l, double swing) {
        return switch (l) {
            case ARM_R, LEG_L -> swing;
            case ARM_L, LEG_R -> -swing;
            default -> 0;
        };
    }

    /**
     * All faces that face the camera, in world space.
     *
     * @param yawDeg Minecraft yaw of the body (0 faces +Z)
     * @param scale  blocks per model pixel times any user scale (1/16 for normal size)
     * @param swing  limb swing angle in radians
     */
    public static List<Quad> quads(ModelDef m, double ox, double oy, double oz, double yawDeg, double scale, double swing, View v) {
        return quads(m, ox, oy, oz, yawDeg, scale, swing, 0, v);
    }

    /** As above, with the wing flap angle in degrees (positive raises the wings). */
    public static List<Quad> quads(ModelDef m, double ox, double oy, double oz, double yawDeg, double scale, double swing, double flapDeg, View v) {
        double yaw = Math.toRadians(yawDeg), cy = Math.cos(yaw), sy = Math.sin(yaw);
        double[] eye = v.eye();
        List<Quad> out = new ArrayList<>();
        for (ModelDef.Part p : m.parts) {
            double a = swingAngle(p.limb, swing), ca = Math.cos(a), sa = Math.sin(a);
            for (ModelDef.Face f : ModelDef.Face.values()) {
                double[][] w = new double[4][];
                for (int i = 0; i < 4; i++) {
                    int[] c = f.corners[i];
                    double x = p.cx + c[0] * p.w / 2, y = p.cy + c[1] * p.h / 2, z = p.cz + c[2] * p.d / 2;
                    w[i] = toWorld(x, y, z, p, ca, sa, flapDeg, cy, sy, scale, ox, oy, oz);
                }
                // normal: rotate the face direction like the points (limb swing, then yaw)
                double ny = f.ny * ca - f.nz * sa, nz0 = f.ny * sa + f.nz * ca, nx0 = f.nx;
                if (p.wing != 0) {
                    double wb = Math.toRadians(p.wing * (p.roll + flapDeg)), cb = Math.cos(wb), sb = Math.sin(wb);
                    double rx = nx0 * cb - ny * sb, ry = nx0 * sb + ny * cb;
                    nx0 = rx;
                    ny = ry;
                }
                double nx = nx0 * cy - nz0 * sy, nz = nx0 * sy + nz0 * cy;
                double mx = (w[0][0] + w[2][0]) / 2, my = (w[0][1] + w[2][1]) / 2, mz = (w[0][2] + w[2][2]) / 2;
                if (nx * (eye[0] - mx) + ny * (eye[1] - my) + nz * (eye[2] - mz) <= 0) continue;
                double shade = 0.55 + 0.45 * Math.max(0, (nx * LX + ny * LY + nz * LZ) / Math.sqrt(LX * LX + LY * LY + LZ * LZ));
                List<ModelDef.Decal> ds = new ArrayList<>();
                for (ModelDef.Decal d : p.decals) if (d.face() == f) ds.add(d);
                double dx = mx - eye[0], dy = my - eye[1], dz = mz - eye[2];
                out.add(new Quad(w, p.color, shade, ds, dx * dx + dy * dy + dz * dz));
            }
        }
        return out;
    }

    private static double[] toWorld(double x, double y, double z, ModelDef.Part p, double ca, double sa, double flapDeg,
                                    double cy, double sy, double scale, double ox, double oy, double oz) {
        if (p.limb != ModelDef.Limb.NONE) { // swing about the shoulder / hip
            double dy = y - p.pivotY(), dz = z - p.cz;
            y = p.pivotY() + dy * ca - dz * sa;
            z = p.cz + dy * sa + dz * ca;
        }
        if (p.wing != 0) { // fan and flap about the root, in the body's left-right / up-down plane
            double b = Math.toRadians(p.wing * (p.roll + flapDeg)), cb = Math.cos(b), sb = Math.sin(b);
            double dx = x - p.px, dy = y - p.py;
            x = p.px + dx * cb - dy * sb;
            y = p.py + dx * sb + dy * cb;
        }
        double lx = x * scale, ly = y * scale, lz = z * scale;
        return new double[]{ox + lx * cy - lz * sy, oy + ly, oz + lx * sy + lz * cy};
    }

    private static int withAlpha(int argb, float a) { return ((int) (Math.max(0f, Math.min(1f, a)) * 255) << 24) | (argb & 0xFFFFFF); }

    public static int shade(int argb, double k) { return shaded(argb, k); }

    private static int shaded(int argb, double k) {
        int r = Math.min(255, (int) (((argb >> 16) & 255) * k)), g = Math.min(255, (int) (((argb >> 8) & 255) * k)), b = Math.min(255, (int) ((argb & 255) * k));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** Draws the model. {@code scale} is blocks per model pixel (1/16 for normal size). */
    public static void render(Renderer r, ModelDef m, double ox, double oy, double oz, double yawDeg, double scale, double swing, View v) {
        render(r, m, ox, oy, oz, yawDeg, scale, swing, 0, 1f, v);
    }

    /** Draws the model with a wing flap angle and an overall opacity (0..1). */
    public static void render(Renderer r, ModelDef m, double ox, double oy, double oz, double yawDeg, double scale, double swing, double flapDeg, float alpha, View v) {
        drawQuads(r, quads(m, ox, oy, oz, yawDeg, scale, swing, flapDeg, v), alpha, v);
    }

    /** Sorts far to near and draws the quads. Used by models and by the cape. */
    public static void drawQuads(Renderer r, List<Quad> in, float alpha, View v) {
        List<Quad> quads = new ArrayList<>(in);
        quads.sort(Comparator.comparingDouble(Quad::depth).reversed());
        for (Quad q : quads) {
            float[][] s = new float[4][];
            boolean ok = true;
            for (int i = 0; i < 4 && ok; i++) {
                s[i] = v.project(q.world()[i][0], q.world()[i][1], q.world()[i][2]);
                ok = s[i] != null;
            }
            if (!ok) continue;
            int col = withAlpha(shaded(q.color(), q.shade()), alpha);
            r.fillQuad(s[0][0], s[0][1], s[1][0], s[1][1], s[2][0], s[2][1], s[3][0], s[3][1], col);
            for (ModelDef.Decal d : q.decals()) {
                float[] a = at(s, d.u0(), d.v0()), b = at(s, d.u1(), d.v0()), c = at(s, d.u1(), d.v1()), e = at(s, d.u0(), d.v1());
                r.fillQuad(a[0], a[1], b[0], b[1], c[0], c[1], e[0], e[1], withAlpha(shaded(d.color(), q.shade() * 0.6 + 0.4), alpha));
            }
        }
    }

    private static float[] at(float[][] s, double u, double v) {
        double tx = s[0][0] + (s[1][0] - s[0][0]) * u, ty = s[0][1] + (s[1][1] - s[0][1]) * u;
        double bx = s[3][0] + (s[2][0] - s[3][0]) * u, by = s[3][1] + (s[2][1] - s[3][1]) * u;
        return new float[]{(float) (tx + (bx - tx) * v), (float) (ty + (by - ty) * v)};
    }
}

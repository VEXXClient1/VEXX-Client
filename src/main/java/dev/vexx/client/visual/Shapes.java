package dev.vexx.client.visual;

import java.util.List;

/** Small pieces of light used by trails and auras. Everything is plain geometry in world space. */
public final class Shapes {
    private Shapes() {}

    public static int alpha(int rgb, double a) {
        return ((int) Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    /** Two unit vectors spanning the plane that faces the eye from a point: {right, up}. */
    public static double[][] facing(double x, double y, double z, double ex, double ey, double ez) {
        double dx = ex - x, dy = ey - y, dz = ez - z;
        double len = Math.max(1e-6, Math.sqrt(dx * dx + dy * dy + dz * dz));
        dx /= len; dy /= len; dz /= len;
        double rl = Math.hypot(dx, dz);
        double[] right = rl < 1e-6 ? new double[]{1, 0, 0} : new double[]{dz / rl, 0, -dx / rl};
        double[] up = {dy * right[2] - dz * right[1], dz * right[0] - dx * right[2], dx * right[1] - dy * right[0]};
        return new double[][]{right, up};
    }

    private static double[] at(double[] c, double[][] f, double u, double v) {
        return new double[]{c[0] + f[0][0] * u + f[1][0] * v, c[1] + f[0][1] * u + f[1][1] * v, c[2] + f[0][2] * u + f[1][2] * v};
    }

    /** A diamond facing the eye: half width, half height, turned by {@code roll} radians. */
    public static void diamond(List<WorldCosmetic.Face> out, double[] c, double[] eye, double hw, double hh, double roll, int argb) {
        if (argb >>> 24 <= 2) return;
        double[][] f = facing(c[0], c[1], c[2], eye[0], eye[1], eye[2]);
        double co = Math.cos(roll), si = Math.sin(roll);
        double[][] p = {{0, hh}, {hw, 0}, {0, -hh}, {-hw, 0}};
        double[][] v = new double[4][];
        for (int i = 0; i < 4; i++) v[i] = at(c, f, p[i][0] * co - p[i][1] * si, p[i][0] * si + p[i][1] * co);
        out.add(new WorldCosmetic.Face(v, argb));
    }

    /** A soft dot: a faint halo with a bright core. */
    public static void glow(List<WorldCosmetic.Face> out, double[] c, double[] eye, double r, int rgb, int highlight, double a) {
        diamond(out, c, eye, r * 2.2, r * 2.2, 0, alpha(rgb, a * 0.22));
        diamond(out, c, eye, r, r, 0, alpha(rgb, a * 0.85));
        diamond(out, c, eye, r * 0.45, r * 0.45, Math.PI / 4, alpha(highlight, a));
    }

    /** A four-pointed star. */
    public static void star(List<WorldCosmetic.Face> out, double[] c, double[] eye, double r, double roll, int rgb, int highlight, double a) {
        diamond(out, c, eye, r * 0.18, r * 1.6, roll, alpha(rgb, a));
        diamond(out, c, eye, r * 1.6, r * 0.18, roll, alpha(rgb, a));
        diamond(out, c, eye, r * 0.4, r * 0.4, roll, alpha(highlight, a));
    }

    /** A band from a to b that turns to face the eye, with its own half width at each end. */
    public static void band(List<WorldCosmetic.Face> out, double[] a, double[] b, double[] eye, double wa, double wb, int argb) {
        if (argb >>> 24 <= 2) return;
        double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        double cx = eye[0] - b[0], cy = eye[1] - b[1], cz = eye[2] - b[2];
        double sx = dy * cz - dz * cy, sy = dz * cx - dx * cz, sz = dx * cy - dy * cx;
        double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1e-9) return;
        sx /= len; sy /= len; sz /= len;
        out.add(new WorldCosmetic.Face(new double[][]{
                {a[0] + sx * wa, a[1] + sy * wa, a[2] + sz * wa}, {b[0] + sx * wb, b[1] + sy * wb, b[2] + sz * wb},
                {b[0] - sx * wb, b[1] - sy * wb, b[2] - sz * wb}, {a[0] - sx * wa, a[1] - sy * wa, a[2] - sz * wa}}, argb));
    }

    /** A repeatable pseudo-random number in [0, 1) for element {@code i}. */
    public static double noise(long i, int salt) {
        long h = i * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }
}

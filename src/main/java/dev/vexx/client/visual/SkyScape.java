package dev.vexx.client.visual;

import dev.vexx.client.game.CelestialMath;
import dev.vexx.client.util.ColorUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The layered sky: stars, nebula, sun and moon glow, aurora curtains and lit clouds, as smoothly shaded faces on a
 * dome of radius 1 around the viewer. Pure maths with no Minecraft types, so it is tested and previewed outside the
 * game. Layers sit at slightly different radii so the nearer ones are drawn over the farther ones.
 */
public final class SkyScape {
    public static final String[] LOOKS = {"Natural", "Sunset", "Aurora", "Nebula", "Overcast"};

    /** How the sky should look. Amounts are 0 to 1; ticks is the time of day; seconds drives drift and twinkle. */
    public record Params(String look, long ticks, double seconds, boolean clouds, float cover, float cloudOpacity,
                         float drift, boolean stars, float starAmount, boolean twinkle, boolean shootingStars,
                         float glow, float aurora, float tint) {
        /** Without a tint of its own. */
        public Params(String look, long ticks, double seconds, boolean clouds, float cover, float cloudOpacity,
                      float drift, boolean stars, float starAmount, boolean twinkle, boolean shootingStars, float glow, float aurora) {
            this(look, ticks, seconds, clouds, cover, cloudOpacity, drift, stars, starAmount, twinkle, shootingStars, glow, aurora, 0.9f);
        }
    }

    public static final double WASH_R = 1.01, STAR_R = 1.0, NEBULA_R = 0.99, GLOW_R = 0.98, AURORA_R = 0.97, CLOUD_R = 0.95;
    private static final int STARS = 900;
    private static final double[][] STAR_DIR = new double[STARS][3];
    private static final float[] STAR_MAG = new float[STARS], STAR_PHASE = new float[STARS];

    static {
        Random r = new Random(4211);
        for (int i = 0; i < STARS; i++) {
            double y = 0.04 + 0.96 * r.nextDouble(), a = r.nextDouble() * Math.PI * 2, h = Math.sqrt(1 - y * y);
            STAR_DIR[i] = new double[]{h * Math.cos(a), y, h * Math.sin(a)};
            STAR_MAG[i] = (float) Math.pow(r.nextDouble(), 3);
            STAR_PHASE[i] = (float) (r.nextDouble() * Math.PI * 2);
        }
    }

    private SkyScape() {}

    /** Where the sun is, as a unit vector. It rises in the east (+x) and sets in the west (-x), like the game's. */
    public static double[] sunDirection(long ticks) {
        double a = CelestialMath.sun(ticks);
        return new double[]{-Math.sin(a), Math.cos(a), 0};
    }

    /** @param cols faces around the horizon @param rows faces from horizon to zenith */
    public static List<SoftQuad> build(Params p, int cols, int rows) {
        List<SoftQuad> out = new ArrayList<>();
        // the Sunset look holds the sun low in the west whatever the clock says
        boolean sunset = p.look().equals("Sunset");
        double[] sun = sunDirection(sunset ? 12250 : p.ticks());
        float day = smooth(-0.12f, 0.25f, (float) sun[1]);
        float twilight = (float) Math.exp(-Math.pow(sun[1] / 0.22, 2));
        float night = 1f - day;
        boolean overcast = p.look().equals("Overcast");

        double[][] dirs = new double[(cols + 1) * (rows + 1)][];
        for (int j = 0; j <= rows; j++) {
            double t = (double) j / rows;
            double el = -0.03 + (Math.PI / 2 + 0.03) * Math.pow(t, 1.35);
            for (int i = 0; i <= cols; i++) {
                double az = (i % cols) * Math.PI * 2 / cols;
                dirs[j * (cols + 1) + i] = new double[]{Math.cos(el) * Math.cos(az), Math.sin(el), Math.cos(el) * Math.sin(az)};
            }
        }
        int[] c = new int[dirs.length];

        // each look has its own colour of sky, farthest of all the layers
        if (!p.look().equals("Natural") && p.tint() > 0) {
            for (int k = 0; k < dirs.length; k++) c[k] = wash(p.look(), dirs[k], sun, day, p.tint());
            layer(out, dirs, c, cols, rows, WASH_R);
        }
        boolean nightLook = p.look().equals("Aurora") || p.look().equals("Nebula");
        if (p.stars() && !overcast) stars(out, p, sunset ? Math.max(night, 0.3f) : nightLook ? Math.max(night, 0.85f) : night);

        if (p.look().equals("Nebula")) {
            for (int k = 0; k < dirs.length; k++) c[k] = nebula(dirs[k], p.seconds(), 0.35f + 0.65f * night);
            layer(out, dirs, c, cols, rows, NEBULA_R);
        }
        if (p.glow() > 0 && !overcast) {
            for (int k = 0; k < dirs.length; k++) c[k] = glow(dirs[k], sun, day, twilight, p.glow());
            layer(out, dirs, c, cols, rows, GLOW_R);
        }
        if (p.look().equals("Aurora") && p.aurora() > 0) aurora(out, p, cols, 0.35f + 0.65f * night);
        if (p.clouds()) {
            // the night looks keep fewer clouds, so the light behind them can be seen
            float cover = overcast ? Math.max(0.75f, p.cover()) : p.cover() * (p.look().equals("Natural") ? 1f : p.look().equals("Sunset") ? 1.1f : 0.2f);
            for (int k = 0; k < dirs.length; k++) c[k] = cloud(dirs[k], sun, day, twilight, p, cover, overcast);
            layer(out, dirs, c, cols, rows, CLOUD_R);
        }
        return out;
    }

    private static int wash(String look, double[] d, double[] sun, float day, float strength) {
        float up = clamp((float) d[1]);
        int rgb;
        float a;
        switch (look) {
            case "Sunset" -> {
                rgb = ramp(up, 0xFFF4A85C, 0xFFD06A68, 0xFF6C5578, 0xFF1F2A4A);
                float toSun = (float) Math.max(0, d[0] * sun[0]);
                rgb = ColorUtil.lerp(rgb, 0xFFFFC878, toSun * toSun * toSun * (1f - smooth(0f, 0.35f, up)));
                a = 0.93f;
            }
            case "Aurora" -> { rgb = ramp(up, 0xFF12383A, 0xFF0A2028, 0xFF050C16, 0xFF02050A); a = 0.94f; }
            case "Nebula" -> { rgb = ramp(up, 0xFF241C38, 0xFF15132C, 0xFF0A0C20, 0xFF04050F); a = 0.95f; }
            default -> { // Overcast: a flat lid of grey, dimmer at night
                rgb = ColorUtil.lerp(ramp(up, 0xFF252A33, 0xFF1E222B, 0xFF181C24, 0xFF12151C),
                        ramp(up, 0xFFA2A8B2, 0xFF858C98, 0xFF6C7380, 0xFF565D6A), day);
                a = 0.9f;
            }
        }
        return argb(a * strength * smooth(-0.03f, 0.04f, (float) d[1] + 0.02f), rgb & 0xFFFFFF);
    }

    /** Four colours from the horizon (0) to the zenith (1), packed lower down where the eye looks. */
    private static int ramp(float up, int c0, int c1, int c2, int c3) {
        if (up < 0.18f) return ColorUtil.lerp(c0, c1, up / 0.18f);
        if (up < 0.45f) return ColorUtil.lerp(c1, c2, (up - 0.18f) / 0.27f);
        return ColorUtil.lerp(c2, c3, (up - 0.45f) / 0.55f);
    }

    /** Turns a grid of corner colours into faces, leaving out faces that are fully clear. */
    private static void layer(List<SoftQuad> out, double[][] d, int[] c, int cols, int rows, double r) {
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < cols; i++) {
                int a = j * (cols + 1) + i, b = a + 1, e = a + cols + 1, f = e + 1;
                if (((c[a] | c[b] | c[e] | c[f]) >>> 24) < 2) continue;
                out.add(new SoftQuad(new double[][]{scale(d[a], r), scale(d[b], r), scale(d[f], r), scale(d[e], r)},
                        new int[]{c[a], c[b], c[f], c[e]}));
            }
        }
    }

    private static double[] scale(double[] v, double r) { return new double[]{v[0] * r, v[1] * r, v[2] * r}; }

    private static void stars(List<SoftQuad> out, Params p, float strength) {
        if (strength <= 0.02f) return;
        int n = Math.round(STARS * p.starAmount());
        for (int i = 0; i < n; i++) {
            float tw = p.twinkle() ? 0.75f + 0.25f * (float) Math.sin(p.seconds() * (1.0 + STAR_MAG[i] * 2) + STAR_PHASE[i]) : 1f;
            float a = strength * tw * (0.35f + 0.65f * STAR_MAG[i]) * smooth(0.02f, 0.22f, (float) STAR_DIR[i][1]);
            dot(out, STAR_DIR[i], STAR_R, 0.0009 + 0.0019 * STAR_MAG[i], argb(a, 0xE8ECF4));
        }
        if (!p.shootingStars()) return;
        double window = 7.0;
        long idx = (long) Math.floor(p.seconds() / window);
        double dt = p.seconds() - idx * window;
        if (dt > 0.9) return;
        Random r = new Random(idx * 31 + 7);
        double az = r.nextDouble() * Math.PI * 2, y = 0.4 + 0.35 * r.nextDouble(), h = Math.sqrt(1 - y * y);
        double[] head = {h * Math.cos(az), y, h * Math.sin(az)};
        double[] dir = norm(new double[]{-Math.sin(az), -0.45, Math.cos(az)});
        float a = strength * (float) Math.sin(Math.PI * dt / 0.9);
        double[] h0 = norm(add(head, dir, dt * 0.45)), t0 = norm(add(head, dir, dt * 0.45 - 0.11));
        double w = 0.0016;
        out.add(new SoftQuad(new double[][]{scale(add(t0, new double[]{0, 1, 0}, w * 0.2), STAR_R), scale(add(h0, new double[]{0, 1, 0}, w), STAR_R),
                scale(add(h0, new double[]{0, 1, 0}, -w), STAR_R), scale(add(t0, new double[]{0, 1, 0}, -w * 0.2), STAR_R)},
                new int[]{argb(0, 0xE8ECF4), argb(a, 0xFFFFFF), argb(a, 0xFFFFFF), argb(0, 0xE8ECF4)}));
    }

    private static void dot(List<SoftQuad> out, double[] d, double r, double size, int argb) {
        double[] u = norm(Math.abs(d[1]) > 0.95 ? cross(d, new double[]{1, 0, 0}) : cross(d, new double[]{0, 1, 0}));
        double[] v = cross(u, d);
        out.add(new SoftQuad(new double[][]{scale(add(d, u, size), r), scale(add(d, v, size), r), scale(add(d, u, -size), r), scale(add(d, v, -size), r)},
                new int[]{argb, argb, argb, argb}));
    }

    private static int glow(double[] d, double[] sun, float day, float twilight, float strength) {
        double cos = d[0] * sun[0] + d[1] * sun[1] + d[2] * sun[2];
        boolean isDay = sun[1] > -0.08;
        double m = Math.max(0, isDay ? cos : -cos); // the moon is opposite the sun
        float a;
        int rgb;
        if (isDay) {
            float core = (float) (0.55 * Math.pow(m, 90) + 0.25 * Math.pow(m, 12));
            // at sunrise and sunset the light also spreads along the horizon on the sun's side
            float band = twilight * (float) (0.55 * Math.pow(Math.max(0, cos * 0.5 + 0.5), 4) * Math.exp(-Math.abs(d[1]) * 7));
            a = core + band;
            rgb = ColorUtil.lerp(0xFFFFF4E0, 0xFFFF9A55, twilight) & 0xFFFFFF;
        } else {
            a = (1f - day) * (float) (0.40 * Math.pow(m, 60) + 0.14 * Math.pow(m, 8));
            rgb = 0xC8D4E8;
        }
        return argb(a * strength * smooth(-0.03f, 0.03f, (float) d[1] + 0.01f), rgb);
    }

    private static int cloud(double[] d, double[] sun, float day, float twilight, Params p, float cover, boolean overcast) {
        if (d[1] <= 0.015) return argb(0, 0x808080);
        double k = 1.0 / (d[1] + 0.16); // a flat cloud deck seen in perspective
        double drift = p.seconds() * 0.012 * p.drift();
        double u = d[0] * k * 2.1 + drift, v = d[2] * k * 2.1 + drift * 0.35;
        // bend the noise by itself, which turns round blobs into wind-torn shapes
        double wu = fbm(u * 0.9 + 31, v * 0.9, 3) - 0.5, wv = fbm(u * 0.9, v * 0.9 + 47, 3) - 0.5;
        u += wu * 1.3;
        v += wv * 1.3;
        if (p.look().equals("Sunset")) { u *= 1.5; v *= 0.55; }
        double n = fbm(u, v, 6);
        double edge = 0.66 - 0.36 * cover;
        float dens = smooth((float) edge, (float) edge + 0.17f, (float) n);
        if (dens <= 0f && !overcast) return argb(0, 0x808080);
        boolean isDay = sun[1] > -0.08;
        double sx = isDay ? sun[0] : -sun[0];
        float lit = clamp((float) ((n - fbm(u + sx * 0.16, v + 0.07, 6)) * 4.5 + 0.55)); // thinner toward the light = brighter
        int shadow = ColorUtil.lerp(0xFF161A22, 0xFF8D97A8, day);
        int light = ColorUtil.lerp(0xFF4A5468, 0xFFF4F5F8, day);
        if (p.look().equals("Sunset")) { shadow = 0xFF6A3E58; light = 0xFFFFC07A; }
        shadow = ColorUtil.lerp(shadow, 0xFF4A3B50, twilight * (p.look().equals("Sunset") ? 0.35f : 0.8f));
        light = ColorUtil.lerp(light, 0xFFFFB37A, twilight * 0.85f);
        if (overcast) {
            shadow = ColorUtil.lerp(shadow, 0xFF20242C, 0.55f);
            light = ColorUtil.lerp(light, 0xFF7C8492, 0.55f);
            dens = 0.55f + 0.45f * dens;
        }
        double toSun = Math.max(0, d[0] * sx + d[1] * Math.abs(sun[1]));
        int rgb = ColorUtil.lerp(shadow, light, clamp(lit + 0.3f * (float) Math.pow(toSun, 8)));
        float fade = smooth(0.015f, 0.2f, (float) d[1]);
        return argb(dens * fade * p.cloudOpacity(), rgb & 0xFFFFFF);
    }

    private static int nebula(double[] d, double seconds, float strength) {
        if (d[1] <= 0) return argb(0, 0x203050);
        double u = Math.atan2(d[2], d[0]), t = seconds * 0.004;
        double x = d[0] * 2.3 + t, y = d[1] * 2.3, z = d[2] * 2.3;
        double a = fbm(x + y * 0.7, z - y * 0.5, 5), b = fbm(z * 1.6 + 11, x * 1.6 - y + 5, 4);
        double band = Math.exp(-Math.pow((d[1] - 0.55 - 0.25 * Math.sin(u)) / 0.28, 2)); // one soft river across the sky
        float dens = smooth(0.36f, 0.70f, (float) a) * (float) (0.45 + 0.55 * band);
        int rgb = ColorUtil.lerp(0xFF4A6E9A, 0xFFC0B4CC, smooth(0.42f, 0.66f, (float) b));
        rgb = ColorUtil.lerp(rgb, 0xFFF0ECF4, smooth(0.66f, 0.85f, (float) a) * 0.6f);
        return argb(0.95f * dens * strength * smooth(0.02f, 0.3f, (float) d[1]), rgb & 0xFFFFFF);
    }

    private static void aurora(List<SoftQuad> out, Params p, int cols, float strength) {
        double t = p.seconds() * 0.05;
        int n = cols * 2;
        for (int curtain = 0; curtain < 3; curtain++) {
            double[][] prev = null;
            int[] prevC = null;
            for (int i = 0; i <= n; i++) {
                double az = (i % n) * Math.PI * 2 / n;
                double cx = Math.cos(az), cz = Math.sin(az);
                double wave = fbm(cx * 2.2 + curtain * 7 + t, cz * 2.2 - t * 0.6, 4);
                double base = 0.20 + curtain * 0.17 + (wave - 0.5) * 0.45;
                double height = 0.22 + 0.25 * fbm(cx * 6 + curtain * 13 - t, cz * 6, 3);
                double ray = fbm(cx * 28 + curtain * 3 + t * 3, cz * 28 + t * 2, 2);
                double north = 0.35 + 0.65 * Math.max(0, -cz); // brightest toward the north
                float a = (float) (smooth(0.30f, 0.70f, (float) fbm(cx * 1.6 + curtain * 5 - t, cz * 1.6, 3)) * (0.45 + 1.1 * ray * ray) * north)
                        * strength * p.aurora() * (curtain == 0 ? 1.2f : 0.9f);
                double[] els = {base - 0.035, base, base + height * 0.35, base + height};
                double[][] col = new double[4][];
                for (int k = 0; k < 4; k++) {
                    double el = Math.max(0.0, els[k]);
                    col[k] = scale(new double[]{Math.cos(el) * cx, Math.sin(el), Math.cos(el) * cz}, AURORA_R);
                }
                int[] cc = {argb(0, 0x7FE0C0), argb(a, 0x8FE8C4), argb(a * 0.45f, 0x4FA89A), argb(0, 0x7A86A8)};
                if (prev != null) {
                    for (int k = 0; k < 3; k++) {
                        if (((prevC[k] | prevC[k + 1] | cc[k] | cc[k + 1]) >>> 24) < 2) continue;
                        out.add(new SoftQuad(new double[][]{prev[k], col[k], col[k + 1], prev[k + 1]}, new int[]{prevC[k], cc[k], cc[k + 1], prevC[k + 1]}));
                    }
                }
                prev = col;
                prevC = cc;
            }
        }
    }

    // ---- value noise ----

    private static double hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    private static double noise(double x, double y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        double fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        double a = hash(ix, iy), b = hash(ix + 1, iy), c = hash(ix, iy + 1), d = hash(ix + 1, iy + 1);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }

    static double fbm(double x, double y, int octaves) {
        double sum = 0, amp = 0.5, total = 0;
        for (int i = 0; i < octaves; i++) {
            sum += amp * noise(x, y);
            total += amp;
            double nx = x * 1.6 - y * 1.2 + 17.3;
            y = x * 1.2 + y * 1.6 + 9.1;
            x = nx;
            amp *= 0.5;
        }
        return sum / total;
    }

    private static double[] add(double[] a, double[] b, double k) { return new double[]{a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k}; }
    private static double[] cross(double[] a, double[] b) { return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    private static double[] norm(double[] a) { double l = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]); return new double[]{a[0] / l, a[1] / l, a[2] / l}; }
    private static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }
    private static float smooth(float e0, float e1, float x) { float t = clamp((x - e0) / (e1 - e0)); return t * t * (3f - 2f * t); }
    private static int argb(float a, int rgb) { return (Math.round(clamp(a) * 255f) << 24) | (rgb & 0xFFFFFF); }
}

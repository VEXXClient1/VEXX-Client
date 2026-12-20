package dev.vexx.client.util;

/** ARGB colour helpers. Colours are packed ints: 0xAARRGGBB. */
public final class ColorUtil {
    private ColorUtil() {}

    public static int argb(int a, int r, int g, int b) {
        return (a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255);
    }

    public static int rgb(int r, int g, int b) { return argb(255, r, g, b); }

    public static int a(int c) { return c >>> 24; }
    public static int r(int c) { return c >> 16 & 255; }
    public static int g(int c) { return c >> 8 & 255; }
    public static int b(int c) { return c & 255; }

    public static float clamp01(float v) { return v < 0f ? 0f : Math.min(v, 1f); }

    public static int withAlpha(int c, int alpha) {
        return (c & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    /** Multiplies the alpha channel by m (0..1). */
    public static int mulAlpha(int c, float m) {
        return withAlpha(c, Math.round(a(c) * clamp01(m)));
    }

    public static int lerp(int c1, int c2, float t) {
        t = clamp01(t);
        return argb(
                Math.round(a(c1) + (a(c2) - a(c1)) * t),
                Math.round(r(c1) + (r(c2) - r(c1)) * t),
                Math.round(g(c1) + (g(c2) - g(c1)) * t),
                Math.round(b(c1) + (b(c2) - b(c1)) * t));
    }

    /** h, s, v in 0..1 (h wraps). */
    public static int fromHsv(float h, float s, float v, int alpha) {
        h = h - (float) Math.floor(h);
        s = clamp01(s);
        v = clamp01(v);
        float hh = h * 6f;
        int i = (int) hh;
        float f = hh - i;
        float p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return argb(alpha, Math.round(r * 255), Math.round(g * 255), Math.round(b * 255));
    }

    /** Returns {h, s, v}, each 0..1. */
    public static float[] toHsv(int c) {
        float r = r(c) / 255f, g = g(c) / 255f, b = b(c) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h;
        if (d == 0) h = 0;
        else if (max == r) h = ((g - b) / d % 6f) / 6f;
        else if (max == g) h = ((b - r) / d + 2f) / 6f;
        else h = ((r - g) / d + 4f) / 6f;
        if (h < 0) h += 1f;
        return new float[]{h, max == 0 ? 0 : d / max, max};
    }
}

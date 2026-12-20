package dev.vexx.client.gui;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a straight line into axis-aligned rectangles for a backend that can only fill boxes.
 *
 * Two things keep this cheap. The line is clipped to the screen first, because a tracer to something just
 * beside the camera can project to coordinates tens of thousands of pixels away, and drawing those pixels would
 * cost thousands of draw calls for nothing. Then consecutive pixels on the same row (or column, for steep
 * lines) are merged into one rectangle, so a mostly flat or mostly upright line costs a handful of calls.
 */
public final class LineSpans {
    private LineSpans() {}

    /**
     * @param w,h  the visible area; anything further than the thickness outside it is cut off
     * @return rectangles {x1, y1, x2, y2} (x2/y2 exclusive), possibly empty if the line misses the screen
     */
    public static List<int[]> spans(float x1, float y1, float x2, float y2, float thickness, int w, int h) {
        List<int[]> out = new ArrayList<>();
        int t = Math.max(1, Math.round(thickness));
        float m = t + 1f;
        float[] c = clip(x1, y1, x2, y2, -m, -m, w + m, h + m);
        if (c == null) return out;
        x1 = c[0]; y1 = c[1]; x2 = c[2]; y2 = c[3];

        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        int steps = Math.max(1, (int) Math.ceil(len));
        int half = t / 2;
        boolean flat = Math.abs(dx) >= Math.abs(dy);

        int runStart = 0, runEnd = 0, runFixed = 0;
        boolean open = false;
        for (int i = 0; i <= steps; i++) {
            int px = Math.round(x1 + dx * i / steps) - half, py = Math.round(y1 + dy * i / steps) - half;
            int along = flat ? px : py, fixed = flat ? py : px;
            if (open && fixed == runFixed && Math.abs(along - runEnd) <= 1) {
                runStart = Math.min(runStart, along);
                runEnd = Math.max(runEnd, along);
                continue;
            }
            if (open) emit(out, flat, runStart, runEnd, runFixed, t);
            runStart = runEnd = along;
            runFixed = fixed;
            open = true;
        }
        if (open) emit(out, flat, runStart, runEnd, runFixed, t);
        return out;
    }

    private static void emit(List<int[]> out, boolean flat, int from, int to, int fixed, int t) {
        if (flat) out.add(new int[]{from, fixed, to + t, fixed + t});
        else out.add(new int[]{fixed, from, fixed + t, to + t});
    }

    /** Liang-Barsky clip of a segment to a box; null if it never enters the box. */
    static float[] clip(float x1, float y1, float x2, float y2, float minX, float minY, float maxX, float maxY) {
        float dx = x2 - x1, dy = y2 - y1;
        float t0 = 0f, t1 = 1f;
        float[] p = {-dx, dx, -dy, dy};
        float[] q = {x1 - minX, maxX - x1, y1 - minY, maxY - y1};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0f) {
                if (q[i] < 0f) return null;
            } else {
                float r = q[i] / p[i];
                if (p[i] < 0f) {
                    if (r > t1) return null;
                    if (r > t0) t0 = r;
                } else {
                    if (r < t0) return null;
                    if (r < t1) t1 = r;
                }
            }
        }
        return new float[]{x1 + t0 * dx, y1 + t0 * dy, x1 + t1 * dx, y1 + t1 * dy};
    }
}

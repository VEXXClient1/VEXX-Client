package dev.vexx.client.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns rounded rectangles into plain rectangles (spans) so a backend that can only fill axis-aligned boxes,
 * like Minecraft's DrawContext, can draw them. Each span is {x1, y1, x2, y2} with x2/y2 exclusive.
 *
 * Every span is one draw call in the game, so the output is kept as small as possible: rows that share the
 * same horizontal extent are merged into one tall rectangle (the sides of an outline become two rectangles
 * instead of one per pixel row), and shapes are cached by size so a steady frame allocates nothing.
 */
public final class RoundRectSpans {
    private RoundRectSpans() {}

    private static final int CACHE_LIMIT = 768;
    private static final Map<Long, List<int[]>> FILL = new HashMap<>();
    private static final Map<Long, List<int[]>> STROKE = new HashMap<>();

    /** Horizontal inset (pixels) of row i of a rectangle of height h whose corner radius is r. */
    static int inset(int i, int h, int r) {
        if (r <= 0) return 0;
        float dy = Math.min(i + 0.5f, h - i - 0.5f);
        if (dy >= r) return 0;
        float d = r - dy;
        return Math.round(r - (float) Math.sqrt(Math.max(0f, r * r - d * d)));
    }

    private static int clampRadius(int w, int h, float radius) {
        return Math.max(0, Math.min(Math.round(radius), Math.min(w, h) / 2));
    }

    private static long key(int w, int h, int r, int t) {
        return ((long) (w & 0xFFFFF) << 40) | ((long) (h & 0xFFFFF) << 20) | ((long) (r & 0x3FF) << 10) | (t & 0x3FF);
    }

    /** Extends an open span from the previous row when this row has the same x range, otherwise starts one. */
    private static void addRow(List<int[]> out, int x1, int x2, int y) {
        for (int i = out.size() - 1; i >= 0 && i >= out.size() - 4; i--) {
            int[] s = out.get(i);
            if (s[0] == x1 && s[2] == x2 && s[3] == y) {
                s[3] = y + 1;
                return;
            }
        }
        out.add(new int[]{x1, y, x2, y + 1});
    }

    /** Spans for a w x h rounded rectangle with its top-left at (0, 0). Cached and shared: do not modify. */
    public static List<int[]> fillRelative(int w, int h, float radius) {
        if (w <= 0 || h <= 0) return List.of();
        int r = clampRadius(w, h, radius);
        long k = key(w, h, r, 0);
        List<int[]> cached = FILL.get(k);
        if (cached != null) return cached;
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < h; i++) {
            int in = inset(i, h, r);
            addRow(out, in, w - in, i);
        }
        out = List.copyOf(out);
        if (FILL.size() >= CACHE_LIMIT) FILL.clear();
        FILL.put(k, out);
        return out;
    }

    /** Outline spans (thickness t) for a w x h rounded rectangle at (0, 0). Cached and shared: do not modify. */
    public static List<int[]> strokeRelative(int w, int h, float radius, float thickness) {
        if (w <= 0 || h <= 0) return List.of();
        int t = Math.max(1, Math.round(thickness));
        int r = clampRadius(w, h, radius);
        long k = key(w, h, r, t);
        List<int[]> cached = STROKE.get(k);
        if (cached != null) return cached;
        List<int[]> out = new ArrayList<>();
        int iw = w - 2 * t, ih = h - 2 * t, ir = Math.max(0, r - t);
        for (int i = 0; i < h; i++) {
            int oL = inset(i, h, r), oR = w - oL;
            int j = i - t;
            if (iw <= 0 || ih <= 0 || j < 0 || j >= ih) {
                addRow(out, oL, oR, i);
            } else {
                int iL = t + inset(j, ih, ir), iR = w - iL;
                if (iL > oL) addRow(out, oL, Math.min(iL, oR), i);
                if (iR < oR) addRow(out, Math.max(iR, oL), oR, i);
            }
        }
        out = List.copyOf(out);
        if (STROKE.size() >= CACHE_LIMIT) STROKE.clear();
        STROKE.put(k, out);
        return out;
    }

    /** Same shape as {@link #fillRelative} moved to (fx, fy). Allocates; prefer the relative form in hot code. */
    public static List<int[]> fill(float fx, float fy, float fw, float fh, float radius) {
        return offset(fillRelative(Math.round(fw), Math.round(fh), radius), Math.round(fx), Math.round(fy));
    }

    /** Same shape as {@link #strokeRelative} moved to (fx, fy). Allocates; prefer the relative form in hot code. */
    public static List<int[]> stroke(float fx, float fy, float fw, float fh, float radius, float thickness) {
        return offset(strokeRelative(Math.round(fw), Math.round(fh), radius, thickness), Math.round(fx), Math.round(fy));
    }

    private static List<int[]> offset(List<int[]> rel, int x, int y) {
        List<int[]> out = new ArrayList<>(rel.size());
        for (int[] s : rel) out.add(new int[]{s[0] + x, s[1] + y, s[2] + x, s[3] + y});
        return out;
    }
}

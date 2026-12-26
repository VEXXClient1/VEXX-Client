package dev.vexx.client.gui;

/**
 * The only drawing surface the GUI knows about. The Minecraft backend implements this with the game's draw
 * calls; tests implement it with Java2D. All coordinates are in screen pixels, colours are 0xAARRGGBB.
 */
public interface Renderer {
    void fillRoundRect(float x, float y, float w, float h, float radius, int color);

    void strokeRoundRect(float x, float y, float w, float h, float radius, float thickness, int color);

    /** Straight line with round-ish ends; thickness in pixels. */
    void drawLine(float x1, float y1, float x2, float y2, float thickness, int color);

    void fillGradientH(float x, float y, float w, float h, int left, int right);

    void fillGradientV(float x, float y, float w, float h, int top, int bottom);

    /** Draws text with its top-left at (x, y). scale 1.0 is the base UI font size. */
    void drawText(String text, float x, float y, int color, float scale);

    float textWidth(String text, float scale);

    float lineHeight(float scale);

    /** Draws a named image (for example "logo"). Unknown ids draw nothing. */
    void drawImage(String id, float x, float y, float w, float h, float alpha);

    /** Clips to the rectangle, intersected with any clip already pushed. */
    void pushClip(float x, float y, float w, float h);

    void popClip();

    /**
     * Fills many quads in order. {@code xy} holds eight numbers per quad. Renderers should override this to submit
     * them as one batch.
     */
    default void fillQuads(float[] xy, int[] colors, int count) {
        for (int i = 0; i < count; i++) {
            int k = i * 8;
            fillQuad(xy[k], xy[k + 1], xy[k + 2], xy[k + 3], xy[k + 4], xy[k + 5], xy[k + 6], xy[k + 7], colors[i]);
        }
    }

    /** Fills a four-corner polygon (corners in order around the shape). Renderers may override with something faster. */
    default void fillQuad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, int color) {
        float[] xs = {x1, x2, x3, x4}, ys = {y1, y2, y3, y4};
        float minY = Math.min(Math.min(y1, y2), Math.min(y3, y4)), maxY = Math.max(Math.max(y1, y2), Math.max(y3, y4));
        for (int y = (int) Math.floor(minY); y < (int) Math.ceil(maxY); y++) {
            float sy = y + 0.5f, lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
            for (int e = 0; e < 4; e++) {
                int b = (e + 1) % 4;
                float ya = ys[e], yb = ys[b];
                if ((ya <= sy && yb > sy) || (yb <= sy && ya > sy)) {
                    float x = xs[e] + (sy - ya) / (yb - ya) * (xs[b] - xs[e]);
                    lo = Math.min(lo, x);
                    hi = Math.max(hi, x);
                }
            }
            if (hi > lo) fillRoundRect(lo - 0.25f, y, hi - lo + 0.5f, 1f, 0f, color);
        }
    }
}

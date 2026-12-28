package dev.vexx.client.gui;

import dev.vexx.client.core.Category;
import dev.vexx.client.util.ColorUtil;

/** The pieces every VEXX screen is built from, so that they all look like one client. */
public final class Ui {
    private Ui() {}

    /** A soft drop shadow: a few faint rounded rectangles, each a little larger than the last. */
    public static void shadow(Renderer r, float x, float y, float w, float h, float radius, float strength) {
        for (int i = 3; i >= 1; i--) {
            float g = i * 2.2f;
            r.strokeRoundRect(x - g, y - g + 2f, w + 2 * g, h + 2 * g, radius + g, 2.4f,
                    ColorUtil.mulAlpha(0xFF000000, strength * (0.22f - 0.05f * i)));
        }
    }

    /** A dark glass panel: shadow, fill, hairline border and a faint light along its top edge. */
    public static void panel(Renderer r, float x, float y, float w, float h, float radius, int fill, int outline) {
        shadow(r, x, y, w, h, radius, 1f);
        r.fillRoundRect(x, y, w, h, radius, fill);
        r.strokeRoundRect(x, y, w, h, radius, 1f, outline);
        r.fillGradientH(x + radius, y + 1f, (w - 2 * radius) / 2f, 1f, 0x00FFFFFF, 0x22FFFFFF);
        r.fillGradientH(x + w / 2f, y + 1f, (w - 2 * radius) / 2f, 1f, 0x22FFFFFF, 0x00FFFFFF);
    }

    /** A small line drawing for each category, in a box {@code s} wide. */
    public static void icon(Renderer r, Category c, float x, float y, float s, int colour) {
        float u = s / 10f, t = Math.max(1f, s / 9f);
        switch (c) {
            case COMBAT -> { // a sword
                r.drawLine(x + 2 * u, y + 8 * u, x + 9 * u, y + u, t, colour);
                r.drawLine(x + 2 * u, y + 5 * u, x + 5 * u, y + 8 * u, t, colour);
            }
            case CRYSTALS_ANCHORS -> diamond(r, x, y, u, t, colour);
            case MOVEMENT -> { // two chevrons
                chevron(r, x + u, y, u, t, colour);
                chevron(r, x + 5 * u, y, u, t, colour);
            }
            case VISUALS -> { // an eye
                r.drawLine(x + u, y + 5 * u, x + 5 * u, y + 2 * u, t, colour);
                r.drawLine(x + 5 * u, y + 2 * u, x + 9 * u, y + 5 * u, t, colour);
                r.drawLine(x + 9 * u, y + 5 * u, x + 5 * u, y + 8 * u, t, colour);
                r.drawLine(x + 5 * u, y + 8 * u, x + u, y + 5 * u, t, colour);
                r.fillRoundRect(x + 4 * u, y + 4 * u, 2 * u, 2 * u, u, colour);
            }
            case DONUT_SMP -> r.strokeRoundRect(x + u, y + u, 8 * u, 8 * u, 4 * u, t * 1.6f, colour);
            case ANIMATIONS_CAMERA -> { // a camera
                r.strokeRoundRect(x + u, y + 3 * u, 8 * u, 6 * u, 1.5f * u, t, colour);
                r.fillRoundRect(x + 3 * u, y + u, 4 * u, 2 * u, u, colour);
                r.fillRoundRect(x + 4 * u, y + 5 * u, 2 * u, 2 * u, u, colour);
            }
            case HUD -> { // a screen with two readouts
                r.strokeRoundRect(x + u, y + u, 8 * u, 8 * u, u, t, colour);
                r.fillRoundRect(x + 3 * u, y + 3 * u, 3 * u, u, 0, colour);
                r.fillRoundRect(x + 3 * u, y + 6 * u, 4 * u, u, 0, colour);
            }
            default -> diamond(r, x, y, u, t, colour);
        }
    }

    private static void diamond(Renderer r, float x, float y, float u, float t, int colour) {
        r.drawLine(x + 5 * u, y + u, x + 8 * u, y + 5 * u, t, colour);
        r.drawLine(x + 8 * u, y + 5 * u, x + 5 * u, y + 9 * u, t, colour);
        r.drawLine(x + 5 * u, y + 9 * u, x + 2 * u, y + 5 * u, t, colour);
        r.drawLine(x + 2 * u, y + 5 * u, x + 5 * u, y + u, t, colour);
    }

    private static void chevron(Renderer r, float x, float y, float u, float t, int colour) {
        r.drawLine(x, y + 2 * u, x + 3 * u, y + 5 * u, t, colour);
        r.drawLine(x + 3 * u, y + 5 * u, x, y + 8 * u, t, colour);
    }
}

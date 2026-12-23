package dev.vexx.client.hud;

import dev.vexx.client.gui.Renderer;
import java.util.Map;

/** Small line icons for HUD elements, drawn from strokes so they stay sharp at any scale. */
final class HudIcons {
    /** Each stroke is {x1, y1, x2, y2} in a box of 0 to 8. */
    private static final Map<String, int[][]> ICONS = Map.of(
            "fps_counter", new int[][]{{1, 7, 1, 5}, {4, 7, 4, 3}, {7, 7, 7, 1}},
            "cps_counter", new int[][]{{2, 1, 2, 7}, {2, 1, 6, 5}, {6, 5, 4, 5}, {4, 5, 2, 7}},
            "ping_display", new int[][]{{0, 3, 4, 1}, {4, 1, 8, 3}, {2, 5, 4, 4}, {4, 4, 6, 5}, {4, 7, 4, 7}},
            "coordinates", new int[][]{{4, 0, 4, 2}, {4, 6, 4, 8}, {0, 4, 2, 4}, {6, 4, 8, 4}, {4, 4, 4, 4}},
            "direction_hud", new int[][]{{4, 0, 7, 7}, {7, 7, 4, 5}, {4, 5, 1, 7}, {1, 7, 4, 0}},
            "speed_display", new int[][]{{1, 1, 4, 4}, {4, 4, 1, 7}, {4, 1, 7, 4}, {7, 4, 4, 7}});

    private HudIcons() {}

    static boolean has(String id) { return ICONS.containsKey(id); }

    static void draw(Renderer r, String id, float x, float y, float size, int color) {
        float k = size / 8f;
        for (int[] l : ICONS.getOrDefault(id, new int[0][])) {
            r.drawLine(x + l[0] * k, y + l[1] * k, x + l[2] * k + (l[0] == l[2] && l[1] == l[3] ? 1f : 0f), y + l[3] * k, Math.max(1f, k), color);
        }
    }
}

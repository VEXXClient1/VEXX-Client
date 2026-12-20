package dev.vexx.client.visual;

import dev.vexx.client.game.Target;

public final class OverlayUtil {
    private OverlayUtil() {}

    /**
     * Screen rectangle {minX, minY, maxX, maxY} around a target's bounding box, or null if any corner is behind
     * the camera (the box is then skipped rather than drawn wrongly).
     */
    public static float[] screenRect(Projector p, Target t) {
        double hw = t.width() / 2.0;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            double x = t.x() + ((i & 1) == 0 ? -hw : hw);
            double y = t.y() + ((i & 2) == 0 ? 0 : t.height());
            double z = t.z() + ((i & 4) == 0 ? -hw : hw);
            float[] s = p.project(x, y, z);
            if (s == null) return null;
            minX = Math.min(minX, s[0]);
            maxX = Math.max(maxX, s[0]);
            minY = Math.min(minY, s[1]);
            maxY = Math.max(maxY, s[1]);
        }
        return new float[]{minX, minY, maxX, maxY};
    }

    public static boolean kindEnabled(Target.Kind kind, boolean players, boolean hostile, boolean passive, boolean items) {
        return switch (kind) {
            case PLAYER -> players;
            case HOSTILE -> hostile;
            case PASSIVE -> passive;
            case ITEM -> items;
            case CHEST, STORAGE, HOLE, OTHER -> false;
        };
    }
}

package dev.vexx.client.visual;

import dev.vexx.client.game.GameSnapshot;

/** Helpers for cosmetics drawn on the local player. */
public final class SelfPose {
    private SelfPose() {}

    /**
     * True when the camera is outside the head and not in front of the player, so something worn on the back
     * (wings, cape) is not hidden behind the body. First person and the "front view" are excluded.
     */
    public static boolean backVisible(GameSnapshot g) {
        if (!g.inWorld() || !g.player().thirdPerson()) return false;
        double yaw = Math.toRadians(g.player().bodyYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double dx = g.camX() - g.playerX(), dz = g.camZ() - g.playerZ();
        double len = Math.hypot(dx, dz);
        if (len < 0.05) return false;
        return (dx * fx + dz * fz) / len < 0.25;
    }

    /** Smoothed horizontal speed in blocks per second, from position changes between frames. */
    public static final class Speed {
        private double x, z;
        private long ms;
        private boolean have;
        private double value;

        public double update(GameSnapshot g) {
            long now = g.nowMs();
            if (!have) { x = g.playerX(); z = g.playerZ(); ms = now; have = true; return 0; }
            double dt = (now - ms) / 1000.0;
            if (dt > 0.0005) {
                double v = Math.hypot(g.playerX() - x, g.playerZ() - z) / dt;
                if (dt > 0.5 || v > 30) v = 0; // a pause or a teleport is not movement
                value += (v - value) * Math.min(1.0, dt * 8);
                x = g.playerX(); z = g.playerZ(); ms = now;
            }
            return value;
        }

        public double value() { return value; }
    }
}

package dev.vexx.client.visual;

import dev.vexx.client.game.GameSnapshot;

/** World drawing with too many faces to pass around as objects: quads go straight to the vertex buffer. */
public interface BulkCosmetic {
    /** Takes one quad, corners relative to the camera. */
    interface QuadSink {
        /** @param xyz four corners, twelve numbers starting at {@code at}. */
        void quad(float[] xyz, int at, float dx, float dy, float dz, int argb);
    }

    /** Where the camera looks (a unit vector) and the half angle of a cone that holds the whole screen. */
    record View(double fx, double fy, double fz, double halfAngle) {
        public static View of(float yaw, float pitch, double verticalFov, double aspect) {
            double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
            double tan = Math.tan(Math.toRadians(Math.min(160, verticalFov)) / 2) * Math.sqrt(1 + aspect * aspect);
            return new View(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p), Math.atan(tan));
        }
    }

    void emitBulk(GameSnapshot game, View view, QuadSink out);
}

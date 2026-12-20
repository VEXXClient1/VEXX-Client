package dev.vexx.client.visual;

/**
 * Projects world positions to screen pixels from the camera's position, rotation and field of view, so
 * ESP, tracers and nametags can be drawn as a 2D overlay without touching the world renderer.
 * Uses Minecraft's conventions: yaw 0 looks toward +Z, 90 toward -X; positive pitch looks down; fov is vertical.
 */
public final class Projector {
    private final double cx, cy, cz;
    private final double fx, fy, fz, rx, ry, rz, ux, uy, uz;
    private final double focal, aspect;
    private final int width, height;

    public Projector(double camX, double camY, double camZ, float yawDeg, float pitchDeg, float fovDeg,
                     int screenW, int screenH) {
        this.cx = camX;
        this.cy = camY;
        this.cz = camZ;
        this.width = screenW;
        this.height = screenH;
        double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
        fx = -Math.sin(yaw) * Math.cos(pitch);
        fy = -Math.sin(pitch);
        fz = Math.cos(yaw) * Math.cos(pitch);
        rx = -Math.cos(yaw);
        ry = 0;
        rz = -Math.sin(yaw);
        ux = ry * fz - rz * fy; // up = right x forward
        uy = rz * fx - rx * fz;
        uz = rx * fy - ry * fx;
        this.focal = 1.0 / Math.tan(Math.toRadians(Math.max(1f, Math.min(170f, fovDeg))) / 2.0);
        this.aspect = (double) screenW / Math.max(1, screenH);
    }

    /** @return {screenX, screenY, depthInBlocks}, or null if the point is behind (or almost level with) the camera. */
    public float[] project(double x, double y, double z) {
        double dx = x - cx, dy = y - cy, dz = z - cz;
        double depth = dx * fx + dy * fy + dz * fz;
        if (depth < 0.05) return null;
        double xr = dx * rx + dy * ry + dz * rz;
        double yr = dx * ux + dy * uy + dz * uz;
        double ndcX = xr / depth * focal / aspect;
        double ndcY = yr / depth * focal;
        return new float[]{(float) ((ndcX * 0.5 + 0.5) * width), (float) ((0.5 - ndcY * 0.5) * height), (float) depth};
    }
}

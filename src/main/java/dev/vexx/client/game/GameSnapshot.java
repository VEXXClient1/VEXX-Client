package dev.vexx.client.game;

import dev.vexx.client.core.PlayEnvironment;
import java.util.List;

/** Everything the client needs to know about the game for one frame. Immutable. */
public record GameSnapshot(boolean inWorld, boolean singleplayer,
                           double camX, double camY, double camZ, float yaw, float pitch, float fov,
                           double playerX, double playerY, double playerZ,
                           int fps, int ping, long dayTime,
                           boolean leftDown, boolean rightDown, long nowMs,
                           List<Target> targets, PlayerState player) implements PlayEnvironment {

    /** Convenience for places that have no player details (menus, tests). */
    public GameSnapshot(boolean inWorld, boolean singleplayer,
                        double camX, double camY, double camZ, float yaw, float pitch, float fov,
                        double playerX, double playerY, double playerZ,
                        int fps, int ping, long dayTime,
                        boolean leftDown, boolean rightDown, long nowMs, List<Target> targets) {
        this(inWorld, singleplayer, camX, camY, camZ, yaw, pitch, fov, playerX, playerY, playerZ,
                fps, ping, dayTime, leftDown, rightDown, nowMs, targets, PlayerState.EMPTY);
    }

    public GameSnapshot withCamera(double x, double y, double z) {
        return new GameSnapshot(inWorld, singleplayer, x, y, z, yaw, pitch, fov, playerX, playerY, playerZ,
                fps, ping, dayTime, leftDown, rightDown, nowMs, targets, player);
    }

    public GameSnapshot withPlayer(PlayerState p) {
        return new GameSnapshot(inWorld, singleplayer, camX, camY, camZ, yaw, pitch, fov, playerX, playerY, playerZ,
                fps, ping, dayTime, leftDown, rightDown, nowMs, targets, p);
    }

    @Override public boolean isSingleplayer() { return singleplayer; }

    /** True when the player has put this server on their permit list. */
    @Override public boolean isExplicitlyPermitted() { return player.permitted(); }

    /** A snapshot for the title screen or while loading: not in a world. */
    public static GameSnapshot outOfWorld(long nowMs) {
        return new GameSnapshot(false, false, 0, 0, 0, 0, 0, 70, 0, 0, 0, 0, -1, 0, false, false, nowMs, List.of());
    }

    public double distanceTo(Target t) {
        double dx = t.x() - camX, dy = t.y() + t.height() / 2.0 - camY, dz = t.z() - camZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Compass direction the player faces. Minecraft yaw 0 faces south (+Z), 90 west, 180 north, 270 east. */
    public String facing() {
        int i = Math.round((((yaw % 360f) + 360f) % 360f) / 90f) % 4;
        return switch (i) {
            case 0 -> "South";
            case 1 -> "West";
            case 2 -> "North";
            default -> "East";
        };
    }
}

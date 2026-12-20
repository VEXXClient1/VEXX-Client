package dev.vexx.client.game;

/**
 * Something in the world the overlays can draw: a player, mob or item. Position is the centre of its feet.
 * Built by the game layer each frame, so everything downstream stays free of Minecraft classes.
 * {@code yaw} is the direction the body faces, in Minecraft degrees (0 faces +Z).
 */
public record Target(int id, Kind kind, double x, double y, double z, float width, float height,
                     String name, float health, float maxHealth, float yaw) {

    public enum Kind { PLAYER, HOSTILE, PASSIVE, ITEM, CHEST, STORAGE, HOLE, OTHER }

    public Target(int id, Kind kind, double x, double y, double z, float width, float height,
                  String name, float health, float maxHealth) {
        this(id, kind, x, y, z, width, height, name, health, maxHealth, 0f);
    }
}

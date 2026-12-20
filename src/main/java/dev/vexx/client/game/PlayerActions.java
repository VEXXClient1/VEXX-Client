package dev.vexx.client.game;

/**
 * The only ways a module may act on the game. The Minecraft layer implements this; tests use a recorder.
 * Keeping every action here means restricted modules cannot reach into the game any other way.
 */
public interface PlayerActions {
    /** Attacks the entity with this id (a normal melee hit, subject to the game's own cooldown and reach rules). */
    void attack(int entityId);

    void swing();

    void setRotation(float yaw, float pitch);

    void setSprinting(boolean sprinting);

    /** Step height in blocks; NaN restores the default. */
    void setStepHeight(float blocks);

    void setFlightAllowed(boolean allowed, float speed);
}

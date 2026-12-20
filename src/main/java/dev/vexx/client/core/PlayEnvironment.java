package dev.vexx.client.core;

/**
 * Describes where the player currently is. Modules that automate gameplay check this before doing anything.
 * The Minecraft-side implementation lives in the client package; the core stays free of game classes.
 */
public interface PlayEnvironment {
    /** True only in an integrated (singleplayer) world, including a LAN-hosted one the player owns. */
    boolean isSingleplayer();

    /** True if the player has explicitly marked the current world or server as permitted for these features. */
    boolean isExplicitlyPermitted();
}

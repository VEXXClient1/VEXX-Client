package dev.vexx.client.modules;

/** A module that needs an expensive world scan (storage blocks, holes). It is only scanned for while the module is active. */
public interface ScanUser {
    /** Blocks around the player to search for storage blocks, or 0 if this module does not need them. */
    int storageRange();

    /** True if this module needs the one-block-hole scan. */
    boolean needsHoles();
}

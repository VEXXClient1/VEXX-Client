package dev.vexx.client.game;

/**
 * Which expensive pieces of world data this frame actually needs. The game layer only scans chunks for storage
 * blocks, or blocks for holes, when a module that uses them is switched on and allowed to run in the current
 * world; otherwise those scans are skipped entirely.
 *
 * @param storageRange how far to look for chests and other storage blocks, in blocks; 0 means do not scan
 * @param holes        whether to scan for one-block holes
 */
public record SnapshotNeeds(int storageRange, boolean holes) {
    public static final SnapshotNeeds NONE = new SnapshotNeeds(0, false);

    public boolean storage() { return storageRange > 0; }
}

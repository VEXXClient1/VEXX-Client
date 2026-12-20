package dev.vexx.client.modules.visuals;

/** Boxes around chests only. */
public final class ChestEsp extends StorageEsp {
    public ChestEsp() {
        super("chest_esp", "Chest ESP", "Shows chests through walls. Singleplayer and permitted servers only.", true, 0xFFE0A030);
    }
}

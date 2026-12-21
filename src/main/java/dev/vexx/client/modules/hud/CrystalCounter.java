package dev.vexx.client.modules.hud;

import dev.vexx.client.core.Category;

public final class CrystalCounter extends CounterHud {
    public CrystalCounter() {
        super("crystal_counter", "Crystal Counter", "Shows how many end crystals you carry.", "crystal", "Crystals", 99, 7, Category.CRYSTALS_ANCHORS);
    }
}

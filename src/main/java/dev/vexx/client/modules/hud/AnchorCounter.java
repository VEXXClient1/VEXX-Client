package dev.vexx.client.modules.hud;

import dev.vexx.client.core.Category;

public final class AnchorCounter extends CounterHud {
    public AnchorCounter() {
        super("anchor_counter", "Anchor Counter", "Shows how many respawn anchors you carry.", "anchor", "Anchors", 99, 19, Category.CRYSTALS_ANCHORS);
    }
}

package dev.vexx.client.modules.hud;

import dev.vexx.client.core.Category;

public final class TotemCounter extends CounterHud {
    public TotemCounter() {
        super("totem_counter", "Totem Counter", "Shows how many Totems of Undying you carry.", "totem", "Totems", 20, 1, Category.COMBAT, Category.DONUT_SMP);
    }
}

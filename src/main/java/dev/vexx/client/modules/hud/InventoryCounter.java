package dev.vexx.client.modules.hud;

import dev.vexx.client.core.Category;
import dev.vexx.client.game.GameSnapshot;
import java.util.List;

/** Shows how full your inventory is. */
public final class InventoryCounter extends CounterHud {
    public InventoryCounter() {
        super("inventory_counter", "Inventory Counter", "Shows how many inventory slots are used.", "inventory_used", "Inventory", 99, 25, Category.DONUT_SMP);
    }

    @Override protected List<Line> lines(GameSnapshot g) {
        int used = g.player().count("inventory_used");
        return hidden(used) ? List.of() : List.of(new Line("Inventory", used + "/36"));
    }
}

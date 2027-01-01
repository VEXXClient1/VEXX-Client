package dev.vexx.client.modules.hud;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.hud.HudModule;
import java.util.List;

/** Base for HUD elements that show how many of an item you carry. */
@SuppressWarnings("this-escape")
public abstract class CounterHud extends HudModule {
    private final String key;
    private final String label;
    private final Setting.Bool hideZero = add(new Setting.Bool("Hide at zero", "Hide the element when you carry none.", false));

    protected CounterHud(String id, String name, String description, String key, String label, double x, double y, Category... also) {
        super(id, name, description, x, y, also);
        this.key = key;
        this.label = label;
    }

    protected final boolean hidden(int count) { return count == 0 && hideZero.get(); }

    @Override protected List<Line> lines(GameSnapshot g) {
        int n = g.player().count(key);
        if (hidden(n)) return List.of();
        return List.of(new Line(label, String.valueOf(n)));
    }

    @Override protected List<Line> previewLines() { return List.of(new Line(label, "0")); }
}

package dev.vexx.client.modules.hud;

import dev.vexx.client.core.Category;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Target;
import dev.vexx.client.hud.HudModule;
import java.util.List;

/** Shows the name, health and distance of what you are looking at (kept for a moment after you look away). */
public final class TargetHud extends HudModule {
    private Target shown;
    private long shownAt;

    public TargetHud() {
        super("target_hud", "Target HUD", "Shows details about the player or mob you are looking at.", 50, 55, Category.COMBAT);
    }

    @Override protected List<Line> previewLines() {
        return List.of(new Line("Steve", ""), new Line("HP", "20/20"), new Line("Dist", "3.0m"));
    }

    @Override protected List<Line> lines(GameSnapshot g) {
        Target t = g.player().crosshairTarget();
        if (t != null) {
            shown = t;
            shownAt = g.nowMs();
        } else if (shown == null || g.nowMs() - shownAt > 2000) {
            shown = null;
            return List.of();
        }
        if (shown.maxHealth() > 0) {
            return List.of(new Line(shown.name(), ""),
                    new Line("HP", Math.round(shown.health()) + "/" + Math.round(shown.maxHealth())),
                    new Line("Dist", String.format("%.1fm", g.distanceTo(shown))));
        }
        return List.of(new Line(shown.name(), ""), new Line("Dist", String.format("%.1fm", g.distanceTo(shown))));
    }
}

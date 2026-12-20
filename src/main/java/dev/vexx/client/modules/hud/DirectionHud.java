package dev.vexx.client.modules.hud;

import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.hud.HudModule;
import java.util.List;

public final class DirectionHud extends HudModule {
    public DirectionHud() { super("direction_hud", "Direction HUD", "Shows which way you are facing.", 50, 1); }

    @Override protected List<Line> lines(GameSnapshot g) {
        float yaw = ((g.yaw() % 360f) + 360f) % 360f;
        return List.of(new Line(g.facing(), String.format("%.0f°", yaw)));
    }
}

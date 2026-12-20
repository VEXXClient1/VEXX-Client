package dev.vexx.client.modules.hud;

import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.hud.HudModule;
import java.util.List;

public final class Coordinates extends HudModule {
    public Coordinates() { super("coordinates", "Coordinates", "Shows your X, Y and Z position.", 1, 99); }

    @Override protected List<Line> lines(GameSnapshot g) {
        return List.of(new Line("XYZ", String.format("%.1f  %.1f  %.1f", g.playerX(), g.playerY(), g.playerZ())));
    }
}

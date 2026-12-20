package dev.vexx.client.modules.hud;

import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.hud.HudModule;
import java.util.List;

public final class FpsCounter extends HudModule {
    public FpsCounter() { super("fps_counter", "FPS Counter", "Shows your frames per second.", 1, 12); }

    @Override protected List<Line> lines(GameSnapshot g) { return List.of(new Line("FPS", String.valueOf(g.fps()))); }
}

package dev.vexx.client.modules.hud;

import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.hud.HudModule;
import java.util.List;

public final class PingDisplay extends HudModule {
    public PingDisplay() { super("ping_display", "Ping Display", "Shows your latency to the server.", 1, 32); }

    @Override protected List<Line> lines(GameSnapshot g) {
        return List.of(new Line("Ping", g.ping() < 0 ? "n/a" : g.ping() + " ms"));
    }
}

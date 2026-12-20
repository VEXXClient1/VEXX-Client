package dev.vexx.client.modules.movement;

import dev.vexx.client.core.Category;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.hud.HudModule;
import java.util.List;

/** Shows how fast you are moving, in blocks per second. */
public final class SpeedDisplay extends HudModule {
    private double lastX, lastZ, speed;
    private long lastMs;
    private boolean have;

    public SpeedDisplay() {
        super("speed_display", "Movement Speed Display", "Shows your speed in blocks per second.", 1, 42, Category.MOVEMENT);
    }

    @Override protected List<Line> lines(GameSnapshot g) {
        long dt = g.nowMs() - lastMs;
        double moved = Math.hypot(g.playerX() - lastX, g.playerZ() - lastZ);
        if (!have || dt <= 0 || dt > 500 || moved > 20) {
            speed = 0;
        } else {
            speed += (moved / (dt / 1000.0) - speed) * 0.25;
        }
        have = true;
        lastX = g.playerX();
        lastZ = g.playerZ();
        lastMs = g.nowMs();
        return List.of(new Line("Speed", String.format("%.1f b/s", speed)));
    }
}

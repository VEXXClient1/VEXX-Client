package dev.vexx.client.modules.hud;

import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.hud.CpsCounter;
import dev.vexx.client.hud.HudModule;
import java.util.List;

public final class CpsDisplay extends HudModule {
    private final CpsCounter left = new CpsCounter(), right = new CpsCounter();

    public CpsDisplay() { super("cps_counter", "CPS Counter", "Shows how many times per second you click.", 1, 22); }

    /** A mouse press in the world: 0 is the left button, 1 the right. */
    public void press(int button, long nowMs) {
        if (button == 0) left.click(nowMs);
        else if (button == 1) right.click(nowMs);
    }

    @Override protected List<Line> lines(GameSnapshot g) {
        left.onFrame(g.leftDown(), g.nowMs());
        right.onFrame(g.rightDown(), g.nowMs());
        return List.of(new Line("CPS", left.cps(g.nowMs()) + " | " + right.cps(g.nowMs())));
    }
}

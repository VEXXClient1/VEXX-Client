package dev.vexx.client.modules.hud;

import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.hud.HudModule;
import java.util.List;

public final class Watermark extends HudModule {
    public static final String VERSION = "1.0.0";

    public Watermark() {
        super("watermark", "Custom Watermark", "Shows the VEXX Client name and logo on screen.", 1, 1);
        showLogo = true;
    }

    @Override protected List<Line> lines(GameSnapshot g) {
        return List.of(new Line("VEXX CLIENT", "v" + VERSION));
    }
}

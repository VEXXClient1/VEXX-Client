package dev.vexx.client.modules.hud;

import dev.vexx.client.game.EffectInfo;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.hud.HudModule;
import java.util.ArrayList;
import java.util.List;

/** Lists your active potion effects and how long they last. */
public final class PotionHud extends HudModule {
    public PotionHud() {
        super("potion_hud", "Potion HUD", "Shows your active potion effects and their time left.", 99, 80);
    }

    static String roman(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 1 && n <= 10 ? r[n] : String.valueOf(n);
    }

    static String time(int ticks) {
        if (ticks < 0) return "\u221e"; // an effect with no end
        int s = Math.max(0, ticks / 20);
        return s / 60 + ":" + String.format("%02d", s % 60);
    }

    @Override protected List<Line> lines(GameSnapshot g) {
        List<Line> out = new ArrayList<>();
        for (EffectInfo e : g.player().effects()) {
            out.add(new Line(e.name() + (e.amplifier() > 0 ? " " + roman(e.amplifier() + 1) : ""), time(e.ticksLeft())));
        }
        return out;
    }
}

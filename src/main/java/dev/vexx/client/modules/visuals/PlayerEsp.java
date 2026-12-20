package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Target;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.EspStyle;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.OverlayUtil;
import dev.vexx.client.visual.Projector;

/** Draws a box around other players, visible through walls. */
public final class PlayerEsp extends Module implements Overlay {
    private final EspStyle style = new EspStyle(0xFFE8E8EC);
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest distance to draw, in blocks.", 96, 8, 256, 4));
    private final Setting.Bool healthBar = add(new Setting.Bool("Health bar", "Show a health bar beside each box.", true));

    public PlayerEsp() {
        super("player_esp", "Player ESP", "Draws a box around other players, visible through walls. Singleplayer and permitted servers only.", Restriction.PERMITTED_ONLY, Category.VISUALS);
        for (Setting<?> s : style.all()) add(s);
    }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        EspBoxes.draw(r, g, p, style, range.get(), healthBar.get(), t -> t.kind() == Target.Kind.PLAYER);
    }

    /** Shared box drawing for Player ESP and Entity ESP. */
    static final class EspBoxes {
        private EspBoxes() {}

        static void draw(Renderer r, GameSnapshot g, Projector p, EspStyle style, double range, boolean healthBar,
                         java.util.function.Predicate<Target> filter) {
            for (Target t : g.targets()) {
                if (!filter.test(t) || g.distanceTo(t) > range) continue;
                float[] b = OverlayUtil.screenRect(p, t);
                if (b == null) continue;
                float w = b[2] - b[0], h = b[3] - b[1];
                if (w < 1 || h < 1) continue;
                if (style.drawsFill()) r.fillRoundRect(b[0], b[1], w, h, 2, style.fillColor());
                if (style.drawsOutline()) r.strokeRoundRect(b[0], b[1], w, h, 2, style.lineWidth.getFloat(), style.outlineColor());
                if (healthBar && t.maxHealth() > 0) {
                    float ratio = Math.max(0f, Math.min(1f, t.health() / t.maxHealth()));
                    float bx = b[0] - 5;
                    r.fillRoundRect(bx, b[1], 3, h, 1, 0xAA000000);
                    r.fillRoundRect(bx, b[1] + h * (1f - ratio), 3, h * ratio, 1, ColorUtil.lerp(0xFFE5484D, 0xFF3DD68C, ratio));
                }
            }
        }
    }
}

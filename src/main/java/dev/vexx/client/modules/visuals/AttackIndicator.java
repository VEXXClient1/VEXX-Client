package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.Projector;

/** A small bar under the crosshair showing how charged your weapon is. */
public final class AttackIndicator extends Module implements Overlay {
    private final Setting.Color color = add(new Setting.Color("Colour", "Colour of the bar.", 0xFFE8E8EC));
    private final Setting.Num width = add(new Setting.Num("Width", "Bar width in pixels.", 36, 16, 120, 2));
    private final Setting.Bool hideWhenFull = add(new Setting.Bool("Hide when full", "Only show while the weapon is recharging.", true));

    public AttackIndicator() {
        super("attack_indicator", "Attack Indicators", "Shows your weapon charge under the crosshair.", Restriction.NONE, Category.COMBAT);
    }

    private java.util.function.DoubleSupplier crosshairReach = () -> 0;

    /** How far the custom crosshair reaches down, so the bar can sit below it. */
    public void keepBelow(java.util.function.DoubleSupplier reach) { crosshairReach = reach; }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        float c = ColorUtil.clamp01(g.player().attackCooldown());
        if (hideWhenFull.get() && c >= 0.999f) return;
        float w = width.getFloat(), x = sw / 2f - w / 2f, y = sh / 2f + (float) Math.max(14, crosshairReach.getAsDouble() + 4);
        r.fillRoundRect(x, y, w, 4, 2, 0xAA000000);
        if (c > 0f) r.fillRoundRect(x, y, Math.max(2f, w * c), 4, 2, color.get());
    }
}

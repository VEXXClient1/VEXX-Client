package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.HookDependent;
import dev.vexx.client.core.HookStatus;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.Projector;

/** Replaces the vanilla crosshair with your own style, size and colour. */
@SuppressWarnings("this-escape")
public final class CustomCrosshair extends Module implements Overlay, HookDependent {
    private final Setting.Mode shape = add(new Setting.Mode("Style", "Crosshair shape.", "Cross", "Cross", "Dot", "Circle", "Plus with dot"));
    private final Setting.Num size = add(new Setting.Num("Size", "Arm length in pixels.", 6, 2, 20, 1));
    private final Setting.Num gap = add(new Setting.Num("Gap", "Gap at the centre in pixels.", 3, 0, 10, 1));
    private final Setting.Num thick = add(new Setting.Num("Thickness", "Line thickness in pixels.", 2, 1, 5, 1));
    private final Setting.Color color = add(new Setting.Color("Colour", "Crosshair colour.", 0xFFE8E8EC));
    private final Setting.Color hitColor = add(new Setting.Color("Target colour", "Colour while aiming at a target.", 0xFFFF5C5C));

    public CustomCrosshair() {
        super("custom_crosshair", "Custom Crosshair", "Draws your own crosshair and hides the vanilla one.", Restriction.NONE, Category.VISUALS);
        size.showWhen(() -> !shape.get().equals("Dot"));
        gap.showWhen(() -> shape.get().equals("Cross") || shape.get().equals("Plus with dot"));
    }

    private boolean chargeBar;
    private java.util.function.BooleanSupplier otherBar = () -> false;

    /** Set each frame: true when the game would have drawn its charge bar under the crosshair we hide. */
    public void chargeBarWanted(boolean wanted) { chargeBar = wanted; }

    /** Attack Indicators draws its own bar, so ours steps aside while it is on. */
    public void yieldChargeBarTo(java.util.function.BooleanSupplier other) { otherBar = other; }

    /** How far below the centre the crosshair reaches. */
    public float reach() {
        String st = shape.get();
        if (st.equals("Dot")) return thick.getFloat();
        if (st.equals("Circle")) return size.getFloat();
        return gap.getFloat() + size.getFloat();
    }

    /** Where the charge bar goes: the vanilla place, moved down when the crosshair would run into it. */
    public float chargeBarTop(float cy) { return cy + Math.max(9f, reach() + 4f); }

    @Override public String hook() { return HookStatus.CROSSHAIR; }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        float cx = sw / 2f, cy = sh / 2f, t = thick.getFloat(), s = size.getFloat(), gp = gap.getFloat();
        int col = g.player().crosshairTarget() != null ? hitColor.get() : color.get();
        String st = shape.get();
        if (st.equals("Dot") || st.equals("Plus with dot")) r.fillRoundRect(cx - t, cy - t, t * 2, t * 2, t, col);
        if (st.equals("Circle")) r.strokeRoundRect(cx - s, cy - s, s * 2, s * 2, s, t, col);
        if (st.equals("Cross") || st.equals("Plus with dot")) {
            r.fillRoundRect(cx - t / 2f, cy - gp - s, t, s, 0, col);
            r.fillRoundRect(cx - t / 2f, cy + gp, t, s, 0, col);
            r.fillRoundRect(cx - gp - s, cy - t / 2f, s, t, 0, col);
            r.fillRoundRect(cx + gp, cy - t / 2f, s, t, 0, col);
        }
        float charge = g.player().attackCooldown();
        if (chargeBar && charge < 0.999f && !otherBar.getAsBoolean()) {
            float y = chargeBarTop(cy);
            r.fillRoundRect(cx - 8, y, 16, 4, 0, 0xAA000000);
            if (charge > 0f) r.fillRoundRect(cx - 8, y, Math.max(1f, 16 * charge), 4, 0, color.get());
        }
    }
}

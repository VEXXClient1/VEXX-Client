package dev.vexx.client.modules.hud;

import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Keys;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.hud.HudModule;
import dev.vexx.client.util.ColorUtil;
import java.util.List;

/** Shows W, A, S, D, space and the mouse buttons, lighting up as you press them. */
public final class Keystrokes extends HudModule {
    private final java.util.Map<String, Float> press = new java.util.HashMap<>();
    private long lastMs;
    private float ease = 1f;

    public Keystrokes() {
        super("keystrokes", "Keystrokes", "Shows the keys and mouse buttons you are pressing.", 1, 62);
    }

    @Override protected List<Line> lines(GameSnapshot g) { return List.of(new Line("Keystrokes", "")); }

    private void key(Renderer r, float x, float y, float w, float h, String label, boolean down, float s) {
        // each key glides between up and down instead of snapping
        float v = press.getOrDefault(label, 0f);
        v += ((down ? 1f : 0f) - v) * ease;
        press.put(label, v);
        int fill = ColorUtil.lerp(background.get() ? 0xB00B0B0D : 0x000B0B0D, ColorUtil.withAlpha(accent.get(), 190), v);
        r.fillRoundRect(x, y, w, h, 4 * s, fill);
        r.strokeRoundRect(x, y, w, h, 4 * s, 1f, ColorUtil.withAlpha(accent.get(), Math.round(70 + 185 * v)));
        float ts = 0.85f * s;
        r.drawText(label, x + (w - r.textWidth(label, ts)) / 2f, y + (h - r.lineHeight(ts)) / 2f, ColorUtil.lerp(0xFFB8B8C0, 0xFF0B0B0D, v), ts);
    }

    @Override public void render(Renderer r, GameSnapshot g, int sw, int sh, boolean editing) {
        float s = effectiveScale(sw), k = 22 * s, gap = 3 * s;
        float w = 3 * k + 2 * gap, h = 3.8f * k + 3 * gap;
        float x = posX.getFloat() / 100f * Math.max(0, sw - w), y = posY.getFloat() / 100f * Math.max(0, sh - h);
        setBounds(x, y, w, h);
        Keys keys = g.player().keys();
        ease = lastMs == 0 || g.nowMs() <= lastMs || g.nowMs() - lastMs > 250 ? 1f : 1f - (float) Math.exp(-28f * Math.max(0, g.nowMs() - lastMs) / 1000f);
        lastMs = g.nowMs();
        key(r, x + k + gap, y, k, k, "W", keys.forward(), s);
        float y2 = y + k + gap;
        key(r, x, y2, k, k, "A", keys.left(), s);
        key(r, x + k + gap, y2, k, k, "S", keys.back(), s);
        key(r, x + 2 * (k + gap), y2, k, k, "D", keys.right(), s);
        float y3 = y2 + k + gap;
        key(r, x, y3, w, 0.8f * k, "SPACE", keys.jump(), s);
        float y4 = y3 + 0.8f * k + gap, bw = (w - gap) / 2f;
        key(r, x, y4, bw, k, "LMB", keys.attack(), s);
        key(r, x + bw + gap, y4, bw, k, "RMB", keys.use(), s);
    }
}

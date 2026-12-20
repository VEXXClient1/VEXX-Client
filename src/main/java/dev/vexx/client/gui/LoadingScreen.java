package dev.vexx.client.gui;

import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.util.Smooth;

/**
 * The Vexx loading screen: black background, pulsing V logo, VEXX CLIENT underneath, a silver animated
 * progress bar and the version in the corner. Draws through {@link Renderer}, so it can be tested here and
 * drawn by the game over the vanilla loading overlay.
 */
public final class LoadingScreen {
    private static final int PURPLE = 0xFFD2D2D8, PURPLE_DIM = 0xFF4A4A50;

    private final Smooth shown = new Smooth(0f);
    private float time;
    private float doneFor;

    /** 0 = fully faded out, 1 = fully visible. */
    public float alpha() { return 1f - Math.min(1f, doneFor / 0.8f); }

    public boolean isDone() { return alpha() <= 0f; }

    public float shownProgress() { return shown.get(); }

    /** @param progress the real loading progress, 0 to 1 */
    public void render(Renderer r, int w, int h, float progress, float dt, String version) {
        time += dt;
        shown.setTarget(ColorUtil.clamp01(progress));
        shown.update(dt, 6f);
        if (progress >= 0.999f && shown.get() > 0.98f) doneFor += dt;
        float a = alpha();
        if (a <= 0f) return;

        r.fillRoundRect(0, 0, w, h, 0, ColorUtil.mulAlpha(0xFF000000, a));

        float cx = w / 2f, cy = h / 2f - 28f;
        float pulse = 1f + 0.03f * (float) Math.sin(time * 2.2f);
        float size = Math.min(w, h) * 0.30f * pulse;
        float glow = 0.65f + 0.25f * (float) Math.sin(time * 2.2f);
        r.drawImage("logo", cx - size / 2f, cy - size / 2f, size, size, a);
        r.strokeRoundRect(cx - size / 2f, cy - size / 2f, size, size, size * 0.2f, 1.5f, ColorUtil.mulAlpha(PURPLE, glow * a));

        float ts = Math.max(1.2f, Math.min(w, h) / 220f);
        String title = "VEXX CLIENT";
        r.drawText(title, cx - r.textWidth(title, ts) / 2f, cy + size / 2f + 16f, ColorUtil.mulAlpha(0xFFEDEBF5, a), ts);

        float bw = Math.min(w * 0.42f, 320f), bh = 6f, bx = cx - bw / 2f, by = cy + size / 2f + 16f + r.lineHeight(ts) + 18f;
        r.fillRoundRect(bx, by, bw, bh, 3, ColorUtil.mulAlpha(0xFF1B1B22, a));
        float fw = Math.max(bh, bw * shown.get());
        if (shown.get() > 0.002f) {
            r.pushClip(bx, by, fw, bh);
            r.fillGradientH(bx, by, fw, bh, ColorUtil.mulAlpha(PURPLE_DIM, a), ColorUtil.mulAlpha(PURPLE, a));
            float sx = bx - 60f + ((time * 140f) % (fw + 120f));
            r.fillGradientH(sx, by, 30f, bh, 0x00FFFFFF, ColorUtil.mulAlpha(0x66FFFFFF, a));
            r.fillGradientH(sx + 30f, by, 30f, bh, ColorUtil.mulAlpha(0x66FFFFFF, a), 0x00FFFFFF);
            r.popClip();
        }
        r.strokeRoundRect(bx, by, bw, bh, 3, 1f, ColorUtil.mulAlpha(0xFF3A3A40, a));
        String pct = Math.round(shown.get() * 100f) + "%";
        r.drawText(pct, cx - r.textWidth(pct, 0.9f) / 2f, by + bh + 8f, ColorUtil.mulAlpha(0xFF8E8A9C, a), 0.9f);

        float vs = 0.85f;
        r.drawText(version, w - r.textWidth(version, vs) - 12f, h - r.lineHeight(vs) - 10f, ColorUtil.mulAlpha(0xFF8E8A9C, a), vs);
    }
}

package dev.vexx.client.gui;

import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.util.Smooth;

/**
 * The VEXX title screen: a black and charcoal animated background, the logo, four clean buttons and the version.
 * Drawn through {@link Renderer} so it can be tested here; the game shows it through a Minecraft screen that
 * forwards the mouse and keys.
 */
public final class MainMenu {
    public enum Action { NONE, SINGLEPLAYER, MULTIPLAYER, SETTINGS, QUIT }

    private static final String[] LABELS = {"Singleplayer", "Multiplayer", "Settings", "Quit Game"};
    private static final Action[] ACTIONS = {Action.SINGLEPLAYER, Action.MULTIPLAYER, Action.SETTINGS, Action.QUIT};
    private static final int BG_TOP = 0xFF050506, BG_BOTTOM = 0xFF17171B, PANEL = 0xFF1A1A1F, BORDER = 0xFF34343B, SILVER = 0xFFD2D2D8, TEXT = 0xFFEDEDF0, DIM = 0xFF8A8A94;

    private final Smooth[] hover = new Smooth[4];
    private float time;
    private final boolean[] enabled = {true, true, true, true};
    /** Where the buttons were drawn last frame: x, y, w, h each. For hit tests and for the in-game test. */
    public final float[][] buttons = new float[4][4];

    public MainMenu() { for (int i = 0; i < hover.length; i++) hover[i] = new Smooth(0f); }

    public void setEnabled(Action a, boolean on) { for (int i = 0; i < ACTIONS.length; i++) if (ACTIONS[i] == a) enabled[i] = on; }

    public float time() { return time; }

    public String label(Action a) { for (int i = 0; i < ACTIONS.length; i++) if (ACTIONS[i] == a) return LABELS[i]; return ""; }

    /** Which button is under the pointer, or NONE. Uses the positions from the last render. */
    public Action actionAt(double mx, double my) {
        for (int i = 0; i < 4; i++) {
            float[] b = buttons[i];
            if (b[2] > 0 && enabled[i] && mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) return ACTIONS[i];
        }
        return Action.NONE;
    }

    /** Draws the whole menu. */
    public void render(Renderer r, int w, int h, double mx, double my, float dt, String versionLine) {
        time += dt;
        r.fillGradientV(0, 0, w, h, BG_TOP, BG_BOTTOM);

        // slow drifting light bands
        for (int i = 0; i < 3; i++) {
            float x = ((time * (14f + i * 6f) + i * w * 0.37f) % (w * 1.6f)) - w * 0.3f;
            float bw = w * (0.18f + 0.05f * i);
            r.fillGradientH(x, 0, bw, h, 0x00FFFFFF, 0x0CFFFFFF);
            r.fillGradientH(x + bw, 0, bw, h, 0x0CFFFFFF, 0x00FFFFFF);
        }
        // drifting silver dust: deterministic, so no state and no allocation
        for (int i = 0; i < 60; i++) {
            float sx = hash(i * 3 + 1), sy = hash(i * 3 + 2), sp = 4f + hash(i * 3 + 3) * 14f;
            float x = sx * w + (float) Math.sin(time * 0.3f + i) * 10f;
            float y = ((sy * h - time * sp) % h + h) % h;
            float tw = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(time * (0.6f + hash(i) * 1.4f) + i * 1.7f));
            float s = 1f + hash(i * 7) * 1.6f;
            r.fillRoundRect(x, y, s, s, s / 2f, ColorUtil.mulAlpha(SILVER, 0.18f * tw));
        }
        // edge vignette
        r.fillGradientH(0, 0, w * 0.18f, h, 0xAA000000, 0);
        r.fillGradientH(w * 0.82f, 0, w * 0.18f, h, 0, 0xAA000000);

        float cx = w / 2f;
        float intro = Math.min(1f, time / 0.9f);
        float scale = Math.max(0.6f, Math.min(1.4f, Math.min(w / 854f, h / 480f)));
        float logo = 74f * scale, ly = h * 0.12f + (1f - ease(intro)) * -12f;
        float la = ease(intro);
        r.drawImage("logo", cx - logo / 2f, ly, logo, logo, la);
        float ts = 2.1f * scale;
        String title = "VEXX CLIENT";
        r.drawText(title, cx - r.textWidth(title, ts) / 2f, ly + logo + 8f * scale, ColorUtil.mulAlpha(TEXT, la), ts);
        String sub = "Minecraft 1.21.11  |  Fabric";
        r.drawText(sub, cx - r.textWidth(sub, 0.85f * scale) / 2f, ly + logo + 8f * scale + r.lineHeight(ts) + 4f * scale, ColorUtil.mulAlpha(DIM, la), 0.85f * scale);

        float bw = 210f * scale, bh = 26f * scale, gap = 8f * scale;
        float by0 = ly + logo + 8f * scale + r.lineHeight(ts) + 4f * scale + r.lineHeight(0.85f * scale) + 22f * scale;
        for (int i = 0; i < 4; i++) {
            float appear = ease(Math.max(0f, Math.min(1f, (time - 0.25f - i * 0.1f) / 0.5f)));
            float bx = cx - bw / 2f, by = by0 + i * (bh + gap) + (1f - appear) * 10f;
            boolean over = enabled[i] && mx >= bx && mx < bx + bw && my >= by && my < by + bh;
            hover[i].setTarget(over ? 1f : 0f);
            hover[i].update(dt, 14f);
            float hv = hover[i].get();
            buttons[i][0] = bx; buttons[i][1] = by; buttons[i][2] = bw; buttons[i][3] = bh;
            float grow = hv * 3f * scale;
            int fill = ColorUtil.lerp(PANEL, 0xFF2B2B33, hv);
            Ui.shadow(r, bx - grow, by - 1f * hv, bw + grow * 2f, bh + 2f * hv, 6f, appear);
            r.fillRoundRect(bx - grow, by - 1f * hv, bw + grow * 2f, bh + 2f * hv, 6f, ColorUtil.mulAlpha(fill, appear * (enabled[i] ? 1f : 0.45f)));
            r.strokeRoundRect(bx - grow, by - 1f * hv, bw + grow * 2f, bh + 2f * hv, 6f, 1f, ColorUtil.mulAlpha(ColorUtil.lerp(BORDER, SILVER, hv), appear));
            r.fillRoundRect(bx + 8f * scale, by + bh / 2f - 4f * scale, 2f * scale, 8f * scale, 1f, ColorUtil.mulAlpha(SILVER, appear * (0.25f + 0.75f * hv)));
            float s = 1.0f * scale;
            r.drawText(LABELS[i], cx - r.textWidth(LABELS[i], s) / 2f, by + (bh - r.lineHeight(s)) / 2f + 1f, ColorUtil.mulAlpha(ColorUtil.lerp(0xFFB6B6BE, TEXT, hv), appear * (enabled[i] ? 1f : 0.5f)), s);
        }

        float fa = ease(Math.min(1f, Math.max(0f, (time - 0.6f) / 0.6f)));
        r.drawText(versionLine, 8f, h - r.lineHeight(0.8f) - 6f, ColorUtil.mulAlpha(DIM, fa), 0.8f);
        String hint = "Right Shift opens the VEXX menu in game";
        r.drawText(hint, w - r.textWidth(hint, 0.8f) - 8f, h - r.lineHeight(0.8f) - 6f, ColorUtil.mulAlpha(DIM, fa), 0.8f);
    }

    private static float ease(float t) { return 1f - (1f - t) * (1f - t) * (1f - t); }

    /** Stable pseudo-random number in 0..1 from an integer. */
    private static float hash(int n) {
        int x = n * 0x9E3779B1;
        x ^= x >>> 15; x *= 0x85EBCA6B; x ^= x >>> 13;
        return (x & 0xFFFF) / 65535f;
    }
}

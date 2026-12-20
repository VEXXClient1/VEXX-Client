package dev.vexx.client.hud;

import dev.vexx.client.core.Module;
import dev.vexx.client.core.ModuleManager;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Renderer;
import java.util.ArrayList;
import java.util.List;

/** Draws every enabled HUD element and handles dragging them in the HUD editor. */
public final class HudManager {
    private final ModuleManager modules;
    private HudModule dragging;
    private float grabX, grabY;

    public HudManager(ModuleManager modules) { this.modules = modules; }

    public List<HudModule> elements() {
        List<HudModule> out = new ArrayList<>();
        for (Module m : modules.all()) if (m instanceof HudModule h) out.add(h);
        return out;
    }

    public void render(Renderer r, GameSnapshot game, int screenW, int screenH, boolean editing) {
        for (HudModule h : elements()) {
            if (!h.isActive(game)) continue;
            h.render(r, game, screenW, screenH, editing);
            if (editing && h.bounds()[2] > 0) {
                float[] b = h.bounds();
                int col = h == dragging ? 0xFFFFFFFF : 0x99FFFFFF;
                r.strokeRoundRect(b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4, 6, 1f, col);
            }
        }
    }

    /** @return true if an element was grabbed. */
    public boolean mousePressed(float x, float y) {
        List<HudModule> all = elements();
        for (int i = all.size() - 1; i >= 0; i--) {
            HudModule h = all.get(i);
            if (h.isEnabled() && h.contains(x, y)) {
                dragging = h;
                float[] b = h.bounds();
                grabX = x - b[0];
                grabY = y - b[1];
                return true;
            }
        }
        return false;
    }

    public void mouseDragged(float x, float y, int screenW, int screenH) {
        if (dragging == null) return;
        float[] b = dragging.bounds();
        float freeW = Math.max(1, screenW - b[2]), freeH = Math.max(1, screenH - b[3]);
        dragging.posX.set((double) Math.max(0f, Math.min(100f, (x - grabX) / freeW * 100f)));
        dragging.posY.set((double) Math.max(0f, Math.min(100f, (y - grabY) / freeH * 100f)));
    }

    public void mouseReleased() { dragging = null; }

    public boolean isDragging() { return dragging != null; }
}

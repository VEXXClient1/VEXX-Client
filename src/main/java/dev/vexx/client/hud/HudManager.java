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
    private HudModule dragging, selected;
    private float grabX, grabY;

    public HudManager(ModuleManager modules) { this.modules = modules; }

    private List<HudModule> cached;
    private int cachedFor = -1;

    /** The HUD elements in registration order. Cached, because this is asked for every frame. */
    public List<HudModule> elements() {
        int n = modules.all().size();
        if (cached == null || cachedFor != n) {
            List<HudModule> out = new ArrayList<>();
            for (Module m : modules.all()) if (m instanceof HudModule h) out.add(h);
            cached = java.util.Collections.unmodifiableList(out);
            cachedFor = n;
        }
        return cached;
    }

    public void render(Renderer r, GameSnapshot game, int screenW, int screenH, boolean editing) {
        for (HudModule h : elements()) {
            if (!h.isActive(game)) continue;
            h.render(r, game, screenW, screenH, editing);
            if (editing && h.bounds()[2] > 0) {
                float[] b = h.bounds();
                int col = h == dragging || h == selected ? 0xFFFFFFFF : 0x66FFFFFF;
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
                selected = h;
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

    public HudModule selected() { return selected; }

    /** Moves the selected element by a number of percent. Arrow keys in the HUD editor use this for fine positioning. */
    public boolean nudge(double dxPercent, double dyPercent) {
        if (selected == null) return false;
        selected.posX.set(selected.posX.get() + dxPercent);
        selected.posY.set(selected.posY.get() + dyPercent);
        return true;
    }

    /** Puts the selected element back at its default position. */
    public boolean resetSelected() {
        if (selected == null) return false;
        selected.posX.reset();
        selected.posY.reset();
        return true;
    }

    public void resetAll() {
        for (HudModule h : elements()) { h.posX.reset(); h.posY.reset(); }
    }

    public boolean isDragging() { return dragging != null; }
}

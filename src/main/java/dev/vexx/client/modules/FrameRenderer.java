package dev.vexx.client.modules;

import dev.vexx.client.core.Module;
import dev.vexx.client.util.Profiler;
import dev.vexx.client.core.ModuleManager;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.hud.HudManager;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.Projector;
import dev.vexx.client.visual.UnderHud;

/** Draws everything that sits on top of the game each frame: overlays first, then the HUD. */
public final class FrameRenderer {
    private static final System.Logger LOG = System.getLogger("VexxClient");
    private final ModuleManager modules;
    private final HudManager hud;

    /** Set by the game wiring when it draws {@link UnderHud} overlays itself, beneath the game's HUD. */
    public boolean underHudSeparately;

    /** Draws the overlays that belong beneath the game's HUD. */
    public void renderUnderHud(Renderer r, int screenW, int screenH) {
        for (Module m : modules.all()) {
            if (!(m instanceof UnderHud o) || !m.isEnabled()) continue;
            try {
                o.renderOverlay(r, null, null, screenW, screenH);
            } catch (RuntimeException ex) {
                LOG.log(System.Logger.Level.ERROR, "Module " + m.id + " failed while drawing and was disabled", ex);
                m.setEnabled(false);
            }
        }
    }

    public FrameRenderer(ModuleManager modules, HudManager hud) {
        this.modules = modules;
        this.hud = hud;
    }

    public void render(Renderer r, GameSnapshot game, int screenW, int screenH) {
        if (!game.inWorld()) return;
        Projector p = new Projector(game.camX(), game.camY(), game.camZ(), game.yaw(), game.pitch(), game.fov(), screenW, screenH);
        for (Module m : modules.all()) {
            if (!(m instanceof Overlay o) || !m.isActive(game) || underHudSeparately && m instanceof UnderHud) continue;
            long p0 = Profiler.begin(), a0 = p0 != 0L ? Profiler.beginAlloc() : 0L;
            try {
                o.renderOverlay(r, game, p, screenW, screenH);
                if (p0 != 0L) Profiler.end("overlay:" + m.id, p0, a0);
            } catch (RuntimeException ex) {
                // One broken module must never take the game down: log it and switch just that module off.
                LOG.log(System.Logger.Level.ERROR, "Module " + m.id + " failed while drawing and was disabled", ex);
                m.setEnabled(false);
            }
        }
        long h0 = Profiler.begin(), ha = h0 != 0L ? Profiler.beginAlloc() : 0L;
        hud.render(r, game, screenW, screenH, false);
        Profiler.end("hud:all elements", h0, ha);
    }
}

package dev.vexx.client.modules;

import dev.vexx.client.core.Module;
import dev.vexx.client.core.ModuleManager;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.hud.HudManager;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.Projector;

/** Draws everything that sits on top of the game each frame: overlays first, then the HUD. */
public final class FrameRenderer {
    private static final System.Logger LOG = System.getLogger("VexxClient");
    private final ModuleManager modules;
    private final HudManager hud;

    public FrameRenderer(ModuleManager modules, HudManager hud) {
        this.modules = modules;
        this.hud = hud;
    }

    public void render(Renderer r, GameSnapshot game, int screenW, int screenH) {
        if (!game.inWorld()) return;
        Projector p = new Projector(game.camX(), game.camY(), game.camZ(), game.yaw(), game.pitch(), game.fov(), screenW, screenH);
        for (Module m : modules.all()) {
            if (!(m instanceof Overlay o) || !m.isActive(game)) continue;
            try {
                o.renderOverlay(r, game, p, screenW, screenH);
            } catch (RuntimeException ex) {
                // One broken module must never take the game down: log it and switch just that module off.
                LOG.log(System.Logger.Level.ERROR, "Module " + m.id + " failed while drawing and was disabled", ex);
                m.setEnabled(false);
            }
        }
        hud.render(r, game, screenW, screenH, false);
    }
}

package dev.vexx.client.visual;

import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Renderer;

/** A module that draws on top of the world each frame (ESP, tracers, nametags). */
public interface Overlay {
    void renderOverlay(Renderer r, GameSnapshot game, Projector projector, int screenW, int screenH);
}

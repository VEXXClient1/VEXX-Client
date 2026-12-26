package dev.vexx.client.visual;

import dev.vexx.client.game.GameSnapshot;
import java.util.List;

/** A module that puts real geometry into the world, so blocks and your own body hide it correctly. */
public interface WorldCosmetic {
    /** One flat face: four corners in world space and an ARGB colour. */
    record Face(double[][] v, int argb) {}

    void emitWorld(GameSnapshot game, List<Face> out);

    /** True while something is still on screen after the module was switched off, such as wings folding away. */
    default boolean lingering() { return false; }
}

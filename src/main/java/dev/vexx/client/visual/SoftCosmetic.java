package dev.vexx.client.visual;

import dev.vexx.client.game.GameSnapshot;
import java.util.List;

/** A module that puts smoothly shaded geometry into the world at absolute world positions. */
public interface SoftCosmetic {
    void emitSoft(GameSnapshot game, List<SoftQuad> out);
}

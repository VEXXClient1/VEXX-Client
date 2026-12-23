package dev.vexx.client.visual;

import dev.vexx.client.game.GameSnapshot;
import java.util.List;

/** A module that puts particles into the world. Called once per client tick while the module is active. */
public interface ParticleSource {
    void emit(GameSnapshot game, List<ParticleRequest> out);
}

package dev.vexx.client.modules;

import dev.vexx.client.core.Module;
import dev.vexx.client.util.Profiler;
import dev.vexx.client.core.ModuleManager;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.PlayerActions;
import java.util.HashMap;
import java.util.Map;

/**
 * Runs every active {@link Tickable} module once per game tick. A module is only ticked when {@code isActive}
 * says so, which is where the singleplayer / permitted-server restriction is enforced for all of them at once.
 */
public final class TickRunner {
    private static final System.Logger LOG = System.getLogger("VexxClient");
    private final ModuleManager modules;
    private final Map<String, Boolean> wasActive = new HashMap<>();

    public TickRunner(ModuleManager modules) { this.modules = modules; }

    public void run(GameSnapshot game, PlayerActions actions) {
        if (!game.inWorld()) {
            wasActive.clear();
            return;
        }
        for (Module m : modules.all()) {
            if (!(m instanceof Tickable t)) continue;
            boolean active = m.isActive(game);
            boolean before = wasActive.getOrDefault(m.id, false);
            long p0 = active && Profiler.ON ? Profiler.begin() : 0L;
            long a0 = p0 != 0L ? Profiler.beginAlloc() : 0L;
            try {
                if (active) t.tick(game, actions);
                else if (before) t.deactivated(game, actions);
            } catch (RuntimeException ex) {
                LOG.log(System.Logger.Level.ERROR, "Module " + m.id + " failed and was disabled", ex);
                m.setEnabled(false);
                active = false;
                try {
                    t.deactivated(game, actions);
                } catch (RuntimeException ignored) {
                    // already disabled; nothing more to do
                }
            }
            if (p0 != 0L) Profiler.end("tick:" + m.id, p0, a0);
            wasActive.put(m.id, active);
        }
    }
}

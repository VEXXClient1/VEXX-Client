package dev.vexx.client.core;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Tracks whether each Minecraft hook (a mixin injection) is actually being called by the game.
 *
 * The mixins are written against Minecraft's internals and are set to skip quietly when a method does not match,
 * which is the right thing for stability but means a module can switch on and do nothing without any sign. Each
 * mixin calls {@link #hit} every time it runs. While a module that depends on a hook is on, the game layer calls
 * {@link #expect}; if the hook has still never run a few seconds later the module's settings show a note, so a
 * broken hook is visible immediately instead of looking like a broken module.
 */
public final class HookStatus {
    public enum State {
        /** The game has called the hook at least once. */
        OK,
        /** Nothing is waiting on the hook, or it was only just asked for. */
        PENDING,
        /** A module has been waiting for several seconds and the game has never called the hook. */
        MISSING
    }

    /** How long a module waits for its hook before it is reported as missing. */
    public static final long GRACE_MS = 4000;

    public static final String SKY = "sky", FOV = "fov", TIME = "time", CROSSHAIR = "crosshair";

    /** The instance the game layer and the mixins share. */
    public static final HookStatus GLOBAL = new HookStatus(System::currentTimeMillis);

    private static final class Entry {
        volatile long hits;
        volatile long expectedSince; // 0 = nothing waiting
    }

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final LongSupplier clock;

    public HookStatus(LongSupplier clockMs) { this.clock = clockMs; }

    private Entry entry(String id) {
        Entry e = entries.get(id);
        return e != null ? e : entries.computeIfAbsent(id, k -> new Entry());
    }

    /** Called by a mixin each time the game runs the hook. Cheap enough to call every frame. */
    public void hit(String id) { entry(id).hits++; }

    /** Called every frame while a module that needs this hook is on and the player is in a world. */
    public void expect(String id) {
        Entry e = entry(id);
        if (e.expectedSince == 0) e.expectedSince = Math.max(1, clock.getAsLong());
    }

    /** Called when nothing needs the hook any more (module off, or not in a world), so the wait restarts next time. */
    public void clearExpectation(String id) { entry(id).expectedSince = 0; }

    public long hits(String id) { return entry(id).hits; }

    public State state(String id) {
        Entry e = entry(id);
        if (e.hits > 0) return State.OK;
        if (e.expectedSince == 0) return State.PENDING;
        return clock.getAsLong() - e.expectedSince >= GRACE_MS ? State.MISSING : State.PENDING;
    }
}

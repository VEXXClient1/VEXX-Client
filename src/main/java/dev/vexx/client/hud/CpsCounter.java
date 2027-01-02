package dev.vexx.client.hud;

import java.util.ArrayDeque;

/** Counts mouse clicks per second, from the mouse's own press events so that none are missed between frames. */
public final class CpsCounter {
    private final ArrayDeque<Long> clicks = new ArrayDeque<>();
    private boolean wasDown, events;

    /** A real press from the mouse. Once one has arrived, the per-frame sampling below is no longer used. */
    public void click(long nowMs) {
        events = true;
        clicks.addLast(nowMs);
        prune(nowMs);
    }

    /** Fallback for when the mouse hook is missing: watches the button's state every frame. */
    public void onFrame(boolean down, long nowMs) {
        if (events) { prune(nowMs); return; }
        if (down && !wasDown) clicks.addLast(nowMs);
        wasDown = down;
        prune(nowMs);
    }

    public int cps(long nowMs) {
        prune(nowMs);
        return clicks.size();
    }

    private void prune(long nowMs) {
        while (!clicks.isEmpty() && nowMs - clicks.peekFirst() > 1000) clicks.removeFirst();
    }
}

package dev.vexx.client.hud;

import java.util.ArrayDeque;

/** Counts mouse clicks per second by watching a button's state every frame (a click = up to down). */
public final class CpsCounter {
    private final ArrayDeque<Long> clicks = new ArrayDeque<>();
    private boolean wasDown;

    public void onFrame(boolean down, long nowMs) {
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

package dev.vexx.client.game;

/** Which controls are held this frame. */
public record Keys(boolean forward, boolean back, boolean left, boolean right, boolean jump, boolean sneak,
                   boolean sprint, boolean attack, boolean use) {
    public static final Keys NONE = new Keys(false, false, false, false, false, false, false, false, false);
}

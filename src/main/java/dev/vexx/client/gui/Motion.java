package dev.vexx.client.gui;

/**
 * Every animation speed in the menu, in one place. These are rates for {@link dev.vexx.client.util.Smooth}
 * (higher is snappier). Smooth is exponential and takes the frame time, so an animation lasts the same real
 * time at 30 or 240 FPS. Keep new animations on these names so the whole interface keeps one consistent feel.
 */
public final class Motion {
    private Motion() {}

    /** Menu fade and zoom when it opens or closes. */
    public static final float OPEN = 14f;
    /** Hover highlights, selection, switches: the everyday feel of the menu. */
    public static final float HOVER = 16f;
    /** Slider handles follow the cursor a little behind it. */
    public static final float SLIDER = 24f;
    /** The mouse wheel glides instead of jumping. */
    public static final float SCROLL = 18f;
    /** Lists and panels that fade and slide in after a category, module or search change. */
    public static final float LIST = 15f;
    /** A module's settings opening and closing in the column menu. */
    public static final float EXPAND = 14f;
    /** Loading bar catching up to real progress. */
    public static final float PROGRESS = 6f;

    /** How far (pixels) content slides while it fades in. */
    public static final float SLIDE = 8f;
}

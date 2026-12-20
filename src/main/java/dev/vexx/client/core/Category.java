package dev.vexx.client.core;

/** Module categories, in the order they appear in the GUI. */
public enum Category {
    COMBAT("Combat"),
    CRYSTALS_ANCHORS("Crystals & Anchors"),
    MOVEMENT("Movement"),
    VISUALS("Visuals"),
    DONUT_SMP("Donut SMP"),
    ANIMATIONS_CAMERA("Animations & Camera"),
    HUD("HUD");

    public final String displayName;

    Category(String displayName) {
        this.displayName = displayName;
    }
}

package dev.vexx.client.modules.camera;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.HookDependent;
import dev.vexx.client.core.HookStatus;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;

/** Zooms the view in smoothly. Bind a key to it and press to toggle. */
public final class Zoom extends Module implements HookDependent {
    private final Setting.Num amount = add(new Setting.Num("Zoom", "How many times closer to zoom.", 4, 1.5, 10, 0.5));
    private final Setting.Num smooth = add(new Setting.Num("Smoothness", "How quickly the zoom changes.", 12, 2, 30, 1));

    public Zoom() {
        super("zoom", "Zoom", "Zooms the view in smoothly. Bind a key to toggle it.", Restriction.NONE, Category.ANIMATIONS_CAMERA);
    }

    @Override public String hook() { return HookStatus.FOV; }

    float factor() { return amount.getFloat(); }

    float smoothness() { return smooth.getFloat(); }
}

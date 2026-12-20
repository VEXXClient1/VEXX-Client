package dev.vexx.client.modules.camera;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.HookDependent;
import dev.vexx.client.core.HookStatus;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;

/** Sets the field of view beyond the normal slider range. */
public final class CustomFov extends Module implements HookDependent {
    private final Setting.Num fov = add(new Setting.Num("FOV", "Field of view in degrees.", 90, 30, 140, 1));

    public CustomFov() {
        super("custom_fov", "Custom FOV", "Sets your field of view, including values the normal slider does not allow.", Restriction.NONE,
                Category.ANIMATIONS_CAMERA);
    }

    @Override public String hook() { return HookStatus.FOV; }

    float fov() { return fov.getFloat(); }
}

package dev.vexx.client.modules.camera;

import dev.vexx.client.util.Smooth;

/** Combines Custom FOV and Zoom into the one field-of-view value the game uses. */
public final class FovController {
    private final CustomFov custom;
    private final Zoom zoom;
    private final Smooth factor = new Smooth(1f);
    private long lastNanos;
    private boolean primed;

    public FovController(CustomFov custom, Zoom zoom) {
        this.custom = custom;
        this.zoom = zoom;
    }

    /** @param vanilla the field of view the game would use, in degrees */
    public float apply(float vanilla, long nowNanos) {
        float raw = (nowNanos - lastNanos) / 1_000_000_000f;
        float dt = primed && raw > 0f && raw <= 0.25f ? raw : 0f; // a long pause (alt-tab) must not jump the view
        primed = true;
        lastNanos = nowNanos;
        factor.setTarget(zoom.isEnabled() ? zoom.factor() : 1f);
        factor.update(dt, zoom.smoothness());
        float base = custom.isEnabled() ? custom.fov() : vanilla;
        return base / factor.get();
    }
}

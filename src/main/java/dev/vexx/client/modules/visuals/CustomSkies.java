package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.HookDependent;
import dev.vexx.client.core.HookStatus;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.util.Smooth;
import dev.vexx.client.visual.SkyPreset;
import java.util.ArrayList;
import java.util.List;

/**
 * Sky Mod: replaces the sky colour with a preset and fades smoothly when you change preset. Four scene presets
 * (Sunset, Aurora, Nebula, Lightning) hold one animated look; the classics follow the time of day. Right-click the
 * module in the menu to see every sky side by side.
 *
 * The game layer asks for colours through {@link #zenith} and {@link #horizon}, passing the vanilla colour so
 * intensity can blend the two. Only colours are changed: stars, clouds, fog, sun and moon stay vanilla.
 */
@SuppressWarnings("this-escape")
public final class CustomSkies extends Module implements Previewable, HookDependent {
    public final Setting.Mode preset = add(new Setting.Mode("Preset", "Which sky to use. Right-click the module to browse them with pictures.",
            SkyPreset.SUNSET.name(), SkyPreset.names()));
    public final Setting.Num intensity = add(new Setting.Num("Intensity", "How much of the custom sky to blend in, in percent.", 100, 0, 100, 1));
    public final Setting.Num transition = add(new Setting.Num("Transition speed", "How fast colours change when you switch preset.", 3, 0.5, 10, 0.5));
    public final Setting.Num animSpeed = add(new Setting.Num("Animation speed", "How fast the scene presets drift and move.", 1, 0.2, 3, 0.1));
    public final Setting.Num saturation = add(new Setting.Num("Saturation", "Colour strength in percent. Lower it for a calmer sky.", 100, 0, 150, 5));
    public final Setting.Num brightness = add(new Setting.Num("Brightness", "Overall brightness of the sky in percent.", 100, 50, 150, 5));
    public final Setting.Bool flashes = add(new Setting.Bool("Lightning flashes", "Let the Lightning preset flash. Turn off to keep the storm colours without any flashing.", true));
    public final Setting.Num flashStrength = add(new Setting.Num("Flash strength", "How bright a lightning flash gets, in percent.", 60, 0, 100, 5));

    private final Smooth.Colour zen = new Smooth.Colour(0xFF000000);
    private final Smooth.Colour hor = new Smooth.Colour(0xFF000000);
    private final Smooth.Colour cld = new Smooth.Colour(0xFF000000);
    private long lastNanos;
    private boolean primed;
    private double animTime;
    private float flashNow;
    private int flashColour;

    public CustomSkies() {
        super("custom_skies", "Sky Mod", "Replaces the sky with a custom colour preset: Sunset, Aurora, Nebula, Lightning and more.", Restriction.NONE, Category.VISUALS);
        animSpeed.showWhen(() -> SkyPreset.byName(preset.get()).style() != SkyPreset.Style.NONE);
        flashes.showWhen(() -> preset.get().equals(SkyPreset.LIGHTNING.name()));
        flashStrength.showWhen(() -> preset.get().equals(SkyPreset.LIGHTNING.name()) && flashes.get());
    }

    @Override public String hook() { return HookStatus.SKY; }

    private void advance(long dayTicks, long nowNanos) {
        float dt = 0f;
        if (primed && nowNanos != lastNanos) dt = Math.max(0f, Math.min(0.25f, (nowNanos - lastNanos) / 1_000_000_000f));
        animTime += dt * animSpeed.get();
        SkyPreset.Sample s = SkyPreset.byName(preset.get()).sample(dayTicks, (float) animTime);
        flashNow = flashes.get() ? s.flash() * flashStrength.getFloat() / 100f : 0f;
        flashColour = s.flashColor();
        if (!primed) {
            zen.update(1f, 1000f, s.zenith());
            hor.update(1f, 1000f, s.horizon());
            cld.update(1f, 1000f, s.cloud());
            primed = true;
        } else if (nowNanos != lastNanos) {
            zen.update(dt, transition.getFloat(), s.zenith());
            hor.update(dt, transition.getFloat(), s.horizon());
            cld.update(dt, transition.getFloat(), s.cloud());
        }
        lastNanos = nowNanos;
    }

    /** Saturation and brightness from the settings. Returns the colour untouched at 100% / 100%. */
    private int adjust(int argb) {
        float sat = saturation.getFloat() / 100f, bri = brightness.getFloat() / 100f;
        if (sat == 1f && bri == 1f) return argb;
        float[] hsv = ColorUtil.toHsv(argb);
        return ColorUtil.fromHsv(hsv[0], hsv[1] * sat, Math.min(1f, hsv[2] * bri), ColorUtil.a(argb));
    }

    private int blend(int vanilla, int custom) {
        int c = adjust(custom);
        if (flashNow > 0.002f) c = ColorUtil.lerp(c, flashColour, flashNow); // flashes are applied after smoothing so they stay sharp
        int out = ColorUtil.lerp(vanilla, c, intensity.getFloat() / 100f);
        return ColorUtil.withAlpha(out, ColorUtil.a(vanilla));
    }

    public int zenith(int vanillaArgb, long dayTicks, long nowNanos) {
        advance(dayTicks, nowNanos);
        return blend(vanillaArgb, zen.get());
    }

    public int horizon(int vanillaArgb, long dayTicks, long nowNanos) {
        advance(dayTicks, nowNanos);
        return blend(vanillaArgb, hor.get());
    }

    /**
     * Minecraft 1.21.11 reads the sky, the fog (horizon), the clouds and the sunrise/sunset fan as separate values,
     * so the game layer asks for each one on its own. These all share one smoothed state, so they never disagree.
     */
    public int cloud(int vanillaArgb, long dayTicks, long nowNanos) {
        advance(dayTicks, nowNanos);
        return blend(vanillaArgb, cld.get());
    }

    /** The sunrise/sunset fan keeps the game's own alpha (how visible it is) and takes the preset's glow colour. */
    public int sunriseSunset(int vanillaArgb, long dayTicks, long nowNanos) {
        advance(dayTicks, nowNanos);
        int custom = adjust(SkyPreset.byName(preset.get()).glow());
        int out = ColorUtil.lerp(vanillaArgb, custom, intensity.getFloat() / 100f);
        return ColorUtil.withAlpha(out, ColorUtil.a(vanillaArgb));
    }

    // ---- gallery: the same colours the game would show, so what you pick is what you get ----

    @Override public String previewTitle() { return "Sky Mod"; }

    @Override public List<Previewable.Item> previewItems() {
        List<Previewable.Item> out = new ArrayList<>();
        for (SkyPreset p : SkyPreset.ALL) out.add(new Previewable.Item(p.name(), p.name(), p.description()));
        return out;
    }

    @Override public String previewSelected() { return preset.get(); }

    @Override public void previewChoose(String id) { preset.set(id); }

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        SkyPreset p = SkyPreset.byName(item.id());
        // classic presets sweep through a whole day every 20 seconds; scene presets animate in place
        SkyPreset.Sample s = p.sample((long) (seconds * 1200f) % 24000L, seconds);
        int top = adjust(s.zenith()), bottom = adjust(s.horizon());
        float f = flashes.get() ? s.flash() * flashStrength.getFloat() / 100f : 0f;
        if (f > 0.002f) {
            top = ColorUtil.lerp(top, s.flashColor(), f);
            bottom = ColorUtil.lerp(bottom, s.flashColor(), f);
        }
        float sky = h * 0.80f;
        r.fillGradientV(x, y, w, sky, top, bottom);
        r.fillRoundRect(x, y + sky, w, h - sky, 0, 0xFF08080A);
    }
}

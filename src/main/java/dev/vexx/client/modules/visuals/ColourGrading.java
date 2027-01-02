package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.ColourGrade;
import dev.vexx.client.visual.UnderHud;
import dev.vexx.client.visual.Projector;

/** World colour grading: warm, cool, noir, vintage, midnight or your own tint, with a vignette and brightness control. */
@SuppressWarnings("this-escape")
public final class ColourGrading extends Module implements UnderHud {
    private final Setting.Mode preset = add(new Setting.Mode("Look", "The colour grade.", "Warm", ColourGrade.PRESETS));
    private final Setting.Num intensity = add(new Setting.Num("Intensity", "Strength of the grade, in percent.", 60, 0, 100, 5));
    private final Setting.Num vignette = add(new Setting.Num("Vignette", "Darkening toward the screen edges, in percent.", 25, 0, 100, 5));
    private final Setting.Num brightness = add(new Setting.Num("Brightness", "Lightens (positive) or darkens (negative) the picture.", 0, -50, 50, 5));
    private final Setting.Color custom = add(new Setting.Color("Custom tint", "Tint used by the Custom look.", 0xFF8890B0));

    private final Setting.Bool bars = add(new Setting.Bool("Cinema bars", "Black bars at the top and bottom in the Cinematic look.", false));

    /** What the last frame drew, for tests. */
    public volatile ColourGrade.Look lastLook;

    public ColourGrading() {
        super("colour_grading", "Colour Grading", "Tints and fades the whole picture, with a vignette and brightness control. Drawn over the finished frame, so it is not a shader.", Restriction.NONE, Category.VISUALS);
        custom.showWhen(() -> preset.get().equals("Custom"));
        bars.showWhen(() -> preset.get().equals("Cinematic"));
    }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        var look = ColourGrade.look(preset.get(), custom.get(), intensity.getFloat() / 100f, vignette.getFloat() / 100f, brightness.getFloat() / 100f);
        lastLook = look;
        if (look.tintAlpha() > 0.001f) r.fillRoundRect(0, 0, sw, sh, 0, ColourGrade.alpha(look.tint(), look.tintAlpha()));
        if (look.fade() > 0.001f) r.fillRoundRect(0, 0, sw, sh, 0, ColourGrade.alpha(0x808080, look.fade()));
        if (look.brightness() > 0.001f) r.fillRoundRect(0, 0, sw, sh, 0, ColourGrade.alpha(0xFFFFFF, look.brightness() * 0.5f));
        else if (look.brightness() < -0.001f) r.fillRoundRect(0, 0, sw, sh, 0, ColourGrade.alpha(0x000000, -look.brightness() * 0.8f));
        if (look.vignette() > 0.001f) {
            float a = look.vignette() * 0.75f, ew = sw * 0.22f, eh = sh * 0.28f;
            r.fillGradientH(0, 0, ew, sh, ColourGrade.alpha(0, a), 0);
            r.fillGradientH(sw - ew, 0, ew, sh, 0, ColourGrade.alpha(0, a));
            r.fillGradientV(0, 0, sw, eh, ColourGrade.alpha(0, a), 0);
            r.fillGradientV(0, sh - eh, sw, eh, 0, ColourGrade.alpha(0, a));
        }
        if (bars.get() && preset.get().equals("Cinematic")) {
            float bh = Math.round(sh * 0.09f);
            r.fillRoundRect(0, 0, sw, bh, 0, 0xFF000000);
            r.fillRoundRect(0, sh - bh, sw, bh, 0, 0xFF000000);
        }
    }
}

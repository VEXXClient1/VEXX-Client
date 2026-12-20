package dev.vexx.client.gui;

import dev.vexx.client.util.ColorUtil;
import java.util.List;

/** A GUI colour theme. Vexx (the default) is black and grey; the others are alternatives. */
public record Theme(String name, int background, int panel, int panelAlt, int outline,
                    int accent, int accentDim, int text, int textDim, int hover) {

    public static final Theme VEXX = new Theme("Vexx",
            0xFF050505, 0xFF0D0D0E, 0xFF171719, 0xFF3A3A40,
            0xFFB8B8C0, 0xFF55555C, 0xFFEDEDEF, 0xFF8C8C94, 0xFF1D1D20);

    public static final Theme GRAPHITE = new Theme("Graphite",
            0xFF0F0F11, 0xFF1A1A1D, 0xFF26262A, 0xFF4A4A52,
            0xFFE2E2E8, 0xFF6A6A72, 0xFFF4F4F6, 0xFF9A9AA2, 0xFF2E2E33);

    public static final Theme ECLIPSE = new Theme("Eclipse",
            0xFF0A0A0C, 0xFF151519, 0xFF202026, 0xFF4A3A70,
            0xFFA970FF, 0xFF5E3AA0, 0xFFF2F0F8, 0xFF9692A4, 0xFF26252E);

    public static final Theme AMETHYST = new Theme("Amethyst",
            0xFF07030D, 0xFF110920, 0xFF1B1030, 0xFF4B2A7A,
            0xFFC084FC, 0xFF6B3DAA, 0xFFF5EEFF, 0xFFA595BF, 0xFF241640);

    public static final List<Theme> ALL = List.of(VEXX, GRAPHITE, ECLIPSE, AMETHYST);

    public static Theme byName(String name) {
        for (Theme t : ALL) if (t.name.equals(name)) return t;
        return VEXX;
    }

    public static final String CUSTOM = "Custom";

    /** Names of the built-in themes followed by "Custom". */
    public static String[] names() {
        List<String> n = new java.util.ArrayList<>();
        for (Theme t : ALL) n.add(t.name);
        n.add(CUSTOM);
        return n.toArray(new String[0]);
    }

    /** Builds a full theme from three colours the user picks. Text colours adapt to a light or dark panel. */
    public static Theme custom(int accent, int background, int panel) {
        accent = ColorUtil.withAlpha(accent, 255);
        background = ColorUtil.withAlpha(background, 255);
        panel = ColorUtil.withAlpha(panel, 255);
        boolean light = luminance(panel) > 0.5f;
        int text = light ? 0xFF14121C : 0xFFEDEBF5;
        return new Theme(CUSTOM, background, panel,
                ColorUtil.lerp(panel, light ? 0xFF000000 : 0xFFFFFFFF, 0.06f),
                ColorUtil.lerp(panel, accent, 0.35f),
                accent, ColorUtil.lerp(background, accent, 0.55f),
                text, ColorUtil.lerp(text, panel, 0.45f),
                ColorUtil.lerp(panel, accent, 0.10f));
    }

    public static float luminance(int c) {
        return (0.299f * ColorUtil.r(c) + 0.587f * ColorUtil.g(c) + 0.114f * ColorUtil.b(c)) / 255f;
    }
}

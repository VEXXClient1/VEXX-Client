package dev.vexx.client.visual;

/**
 * Colour grading as a screen overlay: a tint, a fade toward grey, a brightness shift and a vignette.
 * This is not a shader, so it cannot raise contrast or change single hues; it lays translucent colour over the finished picture.
 */
public final class ColourGrade {
    public record Look(int tint, float tintAlpha, float fade, float vignette, float brightness) {}

    public static final String[] PRESETS = {"Warm", "Cool", "Noir", "Vintage", "Midnight", "Cinematic", "Custom"};

    /** Base look of a preset at full strength. intensity, vignette and brightness are 0..1, 0..1 and -1..1. */
    public static Look look(String preset, int custom, float intensity, float vignette, float brightness) {
        float i = Math.max(0, Math.min(1, intensity));
        return switch (preset) {
            case "Warm" -> new Look(0xFFFF9A3C, 0.22f * i, 0.00f, vignette, brightness);
            case "Cool" -> new Look(0xFF3C8CFF, 0.22f * i, 0.00f, vignette, brightness);
            case "Noir" -> new Look(0xFF808080, 0.10f * i, 0.65f * i, vignette, brightness);
            case "Vintage" -> new Look(0xFFC8A064, 0.25f * i, 0.30f * i, vignette, brightness);
            case "Midnight" -> new Look(0xFF1C2A66, 0.30f * i, 0.10f * i, vignette, brightness - 0.12f * i);
            case "Cinematic" -> new Look(0xFF5E6878, 0.14f * i, 0.24f * i, Math.max(vignette, 0.60f * i), brightness - 0.04f * i);
            default -> new Look(custom, 0.30f * i, 0.0f, vignette, brightness);
        };
    }

    public static int alpha(int rgb, float a) {
        return ((int) (Math.max(0f, Math.min(1f, a)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    private ColourGrade() {}
}

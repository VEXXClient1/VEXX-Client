package dev.vexx.client.visual;

import dev.vexx.client.util.ColorUtil;

/**
 * The shared VEXX cosmetic colour themes. Wings, capes, trails, auras, aura rings and hit effects all read their
 * colours from here, so one theme looks like one set.
 */
public record Tones(int primary, int secondary, int highlight) {
    public static final String CUSTOM = "Custom";
    public static final String[] NAMES = {"Silver", "Obsidian", "Frost", "Graphite", "Champagne", CUSTOM};

    public static Tones of(String name, int custom, int custom2) {
        return switch (name) {
            case "Silver" -> new Tones(0xFFD2D2D8, 0xFF8E8E98, 0xFFFFFFFF);
            case "Obsidian" -> new Tones(0xFF26262D, 0xFF4A4A54, 0xFF9A9AA6);
            case "Frost" -> new Tones(0xFFDDE8F2, 0xFF9DB8D2, 0xFFFFFFFF);
            case "Graphite" -> new Tones(0xFF73757E, 0xFF3C3E45, 0xFFC8CAD2);
            case "Champagne" -> new Tones(0xFFD8CDB8, 0xFF97896F, 0xFFFFF4DC);
            default -> new Tones(custom | 0xFF000000, custom2 | 0xFF000000, ColorUtil.lerp(custom | 0xFF000000, 0xFFFFFFFF, 0.45f));
        };
    }
}

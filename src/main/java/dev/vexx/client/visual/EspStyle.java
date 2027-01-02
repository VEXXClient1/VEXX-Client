package dev.vexx.client.visual;

import dev.vexx.client.core.Setting;
import dev.vexx.client.util.ColorUtil;
import java.util.List;

/**
 * The settings every outline-style visual shares (Player ESP, Storage ESP, Chest ESP, Hole ESP, Entity ESP,
 * Block Highlight, Entity Highlight). Each module owns its own instance, so every visual has independent
 * colours and options: a module registers them with {@code for (Setting<?> s : style.all()) add(s);}.
 */
public final class EspStyle {
    public final Setting.Color color;
    public final Setting.Mode style;
    public final Setting.Num fillOpacity;
    public final Setting.Num lineWidth;

    public EspStyle(int defaultColor) { this("", defaultColor); }

    /** {@code prefix} names a second set in the same module, such as "Chest" for "Chest colour". */
    public EspStyle(String prefix, int defaultColor) {
        boolean p = !prefix.isEmpty();
        this.color = new Setting.Color(p ? prefix + " colour" : "Colour", "Colour used for " + (p ? "chests." : "this visual."), defaultColor);
        this.style = new Setting.Mode(p ? prefix + " style" : "Style", "Draw an outline, a filled box, or both.", "Both", "Outline", "Filled", "Both");
        this.fillOpacity = new Setting.Num(p ? prefix + " fill opacity" : "Fill opacity", "How solid the filled part is, in percent.", 25, 0, 100, 1);
        this.lineWidth = new Setting.Num(p ? prefix + " line width" : "Line width", "Thickness of the outline.", 1.5, 0.5, 4.0, 0.25);
    }

    public List<Setting<?>> all() {
        return List.of(color, style, fillOpacity, lineWidth);
    }

    public boolean drawsOutline() { return !style.get().equals("Filled"); }

    public boolean drawsFill() { return !style.get().equals("Outline"); }

    public int outlineColor() { return color.get(); }

    public int fillColor() { return ColorUtil.mulAlpha(color.get(), fillOpacity.getFloat() / 100f); }
}

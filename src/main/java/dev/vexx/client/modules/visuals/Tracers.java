package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Target;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.OverlayUtil;
import dev.vexx.client.visual.Projector;

/** Draws a line from the bottom of the screen (or the crosshair) to each target. */
public final class Tracers extends Module implements Overlay {
    private final Setting.Bool players = add(new Setting.Bool("Players", "Draw lines to players.", true));
    private final Setting.Bool hostile = add(new Setting.Bool("Hostile mobs", "Draw lines to monsters.", false));
    private final Setting.Bool passive = add(new Setting.Bool("Passive mobs", "Draw lines to animals.", false));
    private final Setting.Bool items = add(new Setting.Bool("Items", "Draw lines to dropped items.", false));
    private final Setting.Mode origin = add(new Setting.Mode("Origin", "Where the lines start.", "Bottom", "Bottom", "Crosshair"));
    private final Setting.Mode aim = add(new Setting.Mode("Aim at", "Which part of the target the line ends on.", "Body", "Feet", "Body", "Head"));
    private final Setting.Color color = add(new Setting.Color("Colour", "Line colour.", 0xFFC8C8D0));
    private final Setting.Num thickness = add(new Setting.Num("Thickness", "Line thickness.", 1.5, 0.5, 4, 0.25));
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest distance to draw, in blocks.", 96, 8, 256, 4));
    private final Setting.Bool fade = add(new Setting.Bool("Fade with distance", "Make far-away lines fainter.", true));

    public Tracers() {
        super("tracers", "Tracers", "Draws lines from you to players and mobs, so you can find them. Singleplayer and permitted servers only.", Restriction.PERMITTED_ONLY, Category.VISUALS);
    }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        float ox = sw / 2f, oy = origin.get().equals("Bottom") ? sh : sh / 2f;
        for (Target t : g.targets()) {
            if (!OverlayUtil.kindEnabled(t.kind(), players.get(), hostile.get(), passive.get(), items.get())) continue;
            double d = g.distanceTo(t);
            if (d > range.get()) continue;
            double y = switch (aim.get()) {
                case "Feet" -> t.y();
                case "Head" -> t.y() + t.height();
                default -> t.y() + t.height() / 2.0;
            };
            float[] s = p.project(t.x(), y, t.z());
            float fromY = oy;
            if (s == null) {
                // behind you: a line from the crosshair to the screen edge, since one from the bottom edge to the bottom edge would vanish
                s = p.edgeTowards(t.x(), y, t.z());
                fromY = sh / 2f;
            }
            if (s == null) continue;
            int col = color.get();
            if (fade.get()) col = ColorUtil.mulAlpha(col, (float) Math.max(0.25, 1.0 - d / range.get() * 0.75));
            r.drawLine(ox, fromY, s[0], s[1], thickness.getFloat(), col);
        }
    }
}

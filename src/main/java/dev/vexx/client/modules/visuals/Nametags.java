package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Target;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.OverlayUtil;
import dev.vexx.client.visual.Projector;

/** Draws a readable label (name, health, distance) above players and mobs. */
public final class Nametags extends Module implements Overlay {
    private final Setting.Bool players = add(new Setting.Bool("Players", "Label players.", true));
    private final Setting.Bool mobs = add(new Setting.Bool("Mobs", "Label hostile and passive mobs.", false));
    private final Setting.Bool health = add(new Setting.Bool("Show health", "Include health in the label.", true));
    private final Setting.Bool distance = add(new Setting.Bool("Show distance", "Include distance in the label.", true));
    private final Setting.Bool background = add(new Setting.Bool("Background", "Draw a panel behind the label.", true));
    private final Setting.Num size = add(new Setting.Num("Size", "Label size.", 1.0, 0.6, 2.0, 0.05));
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest distance to label, in blocks.", 96, 8, 256, 4));
    private final Setting.Color color = add(new Setting.Color("Colour", "Outline and accent colour.", 0xFFB8B8C0));

    public Nametags() {
        super("nametags", "Nametags", "Draws a clear label above players and mobs, readable at any distance and through walls. Singleplayer and permitted servers only.", Restriction.PERMITTED_ONLY, Category.VISUALS);
    }

    /** "Steve  20 HP  12m". Pure so it can be tested. */
    public static String label(String name, float health, double distance, boolean showHealth, boolean showDistance) {
        StringBuilder sb = new StringBuilder(name);
        if (showHealth && health >= 0) sb.append("  ").append(Math.round(health)).append(" HP");
        if (showDistance) sb.append("  ").append(Math.round(distance)).append("m");
        return sb.toString();
    }

    /** Labels shrink with distance but stay readable. */
    public static float scaleFor(double distance) {
        return (float) Math.max(0.7, Math.min(1.3, 1.5 - distance * 0.02));
    }

    /** Whether a creature of this sort, this far away, gets a label. */
    public boolean labels(boolean player, boolean mob, double distance) {
        return (player && players.get() || mob && mobs.get()) && distance <= range.get();
    }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        for (Target t : g.targets()) {
            boolean isMob = t.kind() == Target.Kind.HOSTILE || t.kind() == Target.Kind.PASSIVE;
            double d = g.distanceTo(t);
            if (!labels(t.kind() == Target.Kind.PLAYER, isMob, d)) continue;
            float[] s = p.project(t.x(), t.y() + t.height() + 0.35, t.z());
            if (s == null) continue;
            float sc = scaleFor(d) * size.getFloat();
            String text = label(t.name(), t.maxHealth() > 0 ? t.health() : -1, d, health.get(), distance.get());
            float tw = r.textWidth(text, sc), th = r.lineHeight(sc), pad = 3f * sc;
            float x = s[0] - tw / 2f, y = s[1] - th - pad * 2;
            if (background.get()) {
                r.fillRoundRect(x - pad, y - pad, tw + pad * 2, th + pad * 2, 3 * sc, 0xB00D0D11);
                r.strokeRoundRect(x - pad, y - pad, tw + pad * 2, th + pad * 2, 3 * sc, 1f, color.get());
            }
            r.drawText(text, x, y, 0xFFEDEBF5, sc);
        }
    }
}

package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Target;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.hud.HudModule;
import dev.vexx.client.hud.HudModule.Line;
import dev.vexx.client.util.ColorUtil;
import java.util.List;

/** A top-down radar in a screen corner. Up on the radar is the way you are facing. */
public final class Radar extends HudModule {
    private final Setting.Num size = add(new Setting.Num("Size", "Radar size in pixels.", 100, 60, 200, 10));
    private final Setting.Num range = add(new Setting.Num("Range", "How far the radar sees, in blocks.", 48, 16, 128, 4));
    private final Setting.Bool players = add(new Setting.Bool("Players", "Show players.", true));
    private final Setting.Bool mobs = add(new Setting.Bool("Mobs", "Show hostile and passive mobs.", true));
    private final Setting.Bool items = add(new Setting.Bool("Items", "Show dropped items.", false));

    public Radar() {
        super("radar", "Radar", "Shows nearby players and mobs on a small top-down map. Singleplayer and permitted servers only. Drag it in the HUD editor.",
                Restriction.PERMITTED_ONLY, 99, 52, Category.VISUALS);
    }

    static int dotColor(Target.Kind k) {
        return switch (k) {
            case PLAYER -> 0xFFFFFFFF;
            case HOSTILE -> 0xFFFF5C5C;
            case PASSIVE -> 0xFF6FD68C;
            case ITEM -> 0xFFFFD166;
            default -> 0xFFB8B8C0;
        };
    }

    /** Radar position (dx right, dy down, in blocks) of a target for a player looking along yaw. */
    public static double[] relative(GameSnapshot g, Target t) {
        double dx = t.x() - g.camX(), dz = t.z() - g.camZ();
        double yaw = Math.toRadians(g.yaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        return new double[]{dx * rx + dz * rz, -(dx * fx + dz * fz)};
    }

    @Override protected List<Line> lines(GameSnapshot game) { return List.of(); }

    @Override
    public void render(Renderer r, GameSnapshot g, int sw, int sh, boolean editing) {
        float s = size.getFloat() * effectiveScale(sw);
        float x = posX.getFloat() / 100f * Math.max(0, sw - s), y = posY.getFloat() / 100f * Math.max(0, sh - s);
        setBounds(x, y, s, s);
        float cx = x + s / 2f, cy = y + s / 2f, rad = s / 2f - 4f;
        if (background.get()) r.fillRoundRect(x, y, s, s, 6, 0xB00D0D0E);
        r.strokeRoundRect(x, y, s, s, 6, 1f, ColorUtil.withAlpha(accent.get(), 80));
        r.fillRoundRect(cx - 0.5f, y + 4, 1, s - 8, 0, 0x33FFFFFF);
        r.fillRoundRect(x + 4, cy - 0.5f, s - 8, 1, 0, 0x33FFFFFF);
        r.pushClip(x + 1, y + 1, s - 2, s - 2);
        for (Target t : g.targets()) {
            boolean show = switch (t.kind()) {
                case PLAYER -> players.get();
                case HOSTILE, PASSIVE -> mobs.get();
                case ITEM -> items.get();
                default -> false;
            };
            if (!show) continue;
            double[] rel = relative(g, t);
            double scale = rad / range.get();
            double px = rel[0] * scale, py = rel[1] * scale, len = Math.hypot(px, py);
            if (len > rad) {
                px *= rad / len;
                py *= rad / len;
            }
            r.fillRoundRect((float) (cx + px) - 2, (float) (cy + py) - 2, 4, 4, 2, dotColor(t.kind()));
        }
        r.popClip();
        r.fillRoundRect(cx - 2.5f, cy - 2.5f, 5, 5, 2.5f, accent.get());
    }
}

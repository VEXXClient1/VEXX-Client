package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Target;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.Projector;

/** A top-down radar in a screen corner. Up on the radar is the way you are facing. */
public final class Radar extends Module implements Overlay {
    private final Setting.Num size = add(new Setting.Num("Size", "Radar size in pixels.", 100, 60, 200, 10));
    private final Setting.Num range = add(new Setting.Num("Range", "How far the radar sees, in blocks.", 48, 16, 128, 4));
    private final Setting.Mode corner = add(new Setting.Mode("Corner", "Where the radar sits.", "Top right", "Top right", "Top left", "Bottom right", "Bottom left"));
    private final Setting.Bool players = add(new Setting.Bool("Players", "Show players.", true));
    private final Setting.Bool mobs = add(new Setting.Bool("Mobs", "Show hostile and passive mobs.", true));
    private final Setting.Bool items = add(new Setting.Bool("Items", "Show dropped items.", false));

    public Radar() {
        super("radar", "Radar", "Shows nearby players and mobs on a small top-down map. Singleplayer and permitted servers only.", Restriction.PERMITTED_ONLY, Category.VISUALS);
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

    /** Returns the radar's top-left corner. */
    public float[] origin(int sw, int sh) {
        float s = size.getFloat(), m = 10f;
        boolean right = corner.get().endsWith("right"), top = corner.get().startsWith("Top");
        return new float[]{right ? sw - s - m : m, top ? m : sh - s - m};
    }

    /** Radar position (dx right, dy down, in blocks) of a target for a player looking along yaw. */
    public static double[] relative(GameSnapshot g, Target t) {
        double dx = t.x() - g.camX(), dz = t.z() - g.camZ();
        double yaw = Math.toRadians(g.yaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        return new double[]{dx * rx + dz * rz, -(dx * fx + dz * fz)};
    }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        float s = size.getFloat();
        float[] o = origin(sw, sh);
        float cx = o[0] + s / 2f, cy = o[1] + s / 2f, rad = s / 2f - 4f;
        r.fillRoundRect(o[0], o[1], s, s, 6, 0xB00D0D0E);
        r.strokeRoundRect(o[0], o[1], s, s, 6, 1f, 0xFF3A3A40);
        r.fillRoundRect(cx - 0.5f, o[1] + 4, 1, s - 8, 0, 0x33FFFFFF);
        r.fillRoundRect(o[0] + 4, cy - 0.5f, s - 8, 1, 0, 0x33FFFFFF);
        r.pushClip(o[0] + 1, o[1] + 1, s - 2, s - 2);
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
        r.fillRoundRect(cx - 2.5f, cy - 2.5f, 5, 5, 2.5f, 0xFFB8B8C0);
    }
}

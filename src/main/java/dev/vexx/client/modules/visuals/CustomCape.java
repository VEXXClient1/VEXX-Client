package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.models.ModelDraw;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.SelfPose;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.List;

/** A cloth cape that streams behind you when you move and ripples when you stand. Drawn by the client; only you see it. */
@SuppressWarnings("this-escape")
public final class CustomCape extends Module implements WorldCosmetic {
    public static final int COLS = 6, ROWS = 9;

    private final Setting.Mode style = add(new Setting.Mode("Pattern", "Look of the cloth.", "Gradient", "Plain", "Gradient", "Striped", "Checker"));
    private final Setting.Color colour = add(new Setting.Color("Colour", "Main colour.", 0xFF2B2B33));
    private final Setting.Color colour2 = add(new Setting.Color("Second colour", "Used by the patterns.", 0xFFB8B8C0));
    private final Setting.Bool trim = add(new Setting.Bool("Trim", "A light edge along the bottom and sides.", true));
    private final Setting.Num length = add(new Setting.Num("Length", "Length in blocks.", 1.0, 0.5, 1.5, 0.05));
    private final Setting.Num flow = add(new Setting.Num("Flow", "How much the cloth ripples and streams.", 1.0, 0.0, 2.0, 0.1));

    private final SelfPose.Speed speed = new SelfPose.Speed();
    private double lean;
    private long lastMs;
    /** What the last frame drew, for tests. */
    public volatile int lastQuadCount;
    public volatile double lastLeanDeg;

    public CustomCape() {
        super("custom_cape", "Custom Cape", "A cloth cape in your own colours that streams behind you as you move. Visible to you in third person. Client side only.", Restriction.NONE, Category.VISUALS);
    }

    /** Cloth vertices in model pixels (x across, y up from the feet, z forward) for a given lean (radians) and time. */
    public static double[][][] mesh(double leanRad, double seconds, double lengthBlocks, double flow) {
        double seg = lengthBlocks * 16.0 / ROWS, width = 10.0;
        double[][][] m = new double[ROWS + 1][COLS + 1][];
        double y = 24.0, z = -2.3, theta = 0;
        for (int k = 0; k <= ROWS; k++) {
            double f = (double) k / ROWS;
            if (k > 0) {
                theta = leanRad * Math.pow(f, 1.2);
                y -= seg * Math.cos(theta);
                z -= seg * Math.sin(theta);
            }
            for (int j = 0; j <= COLS; j++) {
                double fx = (double) j / COLS - 0.5;
                double ripple = Math.sin(seconds * 2.8 + j * 0.9 + k * 0.55) * 0.9 * flow * f;
                double sway = Math.sin(seconds * 1.3 + k * 0.3) * 0.8 * flow * f * f;
                m[k][j] = new double[]{fx * width * (1.0 + 0.12 * f) + sway, y, z - ripple};
            }
        }
        return m;
    }

    @Override
    public void emitWorld(GameSnapshot g, List<WorldCosmetic.Face> out) {
        double v = speed.update(g);
        long now = g.nowMs();
        double dt = lastMs == 0 ? 0 : Math.min(0.1, (now - lastMs) / 1000.0);
        lastMs = now;
        double target = 0.12 + (0.2 + 0.85 * Math.min(1.0, v / 6.0)) * Math.min(1.5, 0.5 + 0.5 * flow.get());
        lean += (target - lean) * Math.min(1.0, dt * 6.0);
        lastLeanDeg = Math.toDegrees(lean);
        if (!g.inWorld() || !g.player().thirdPerson()) return;

        double[][][] mesh = mesh(lean, now / 1000.0, length.get(), flow.get());
        double yaw = Math.toRadians(g.player().bodyYaw()), cy = Math.cos(yaw), sy = Math.sin(yaw), s = 1.0 / 16.0;
        double oy = g.playerY() + (g.player().sneaking() ? -0.12 : 0);
        double[][][] w = new double[ROWS + 1][COLS + 1][];
        for (int k = 0; k <= ROWS; k++) for (int j = 0; j <= COLS; j++) {
            double[] a = mesh[k][j];
            w[k][j] = new double[]{g.playerX() + a[0] * s * cy - a[2] * s * sy, oy + a[1] * s, g.playerZ() + a[0] * s * sy + a[2] * s * cy};
        }
        int c1 = colour.get() | 0xFF000000, c2 = colour2.get() | 0xFF000000;
        int count = 0;
        for (int k = 0; k < ROWS; k++) for (int j = 0; j < COLS; j++) {
            double[][] q = {w[k][j], w[k][j + 1], w[k + 1][j + 1], w[k + 1][j]};
            double ux = q[1][0] - q[0][0], uy = q[1][1] - q[0][1], uz = q[1][2] - q[0][2];
            double vx = q[3][0] - q[0][0], vy = q[3][1] - q[0][1], vz = q[3][2] - q[0][2];
            double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nl < 1e-9) continue;
            double light = Math.abs((nx * 0.35 + ny * 0.85 + nz * 0.40) / nl) / Math.sqrt(0.35 * 0.35 + 0.85 * 0.85 + 0.4 * 0.4);
            int col = switch (style.get()) {
                case "Plain" -> c1;
                case "Striped" -> j % 2 == 0 ? c1 : c2;
                case "Checker" -> (j + k) % 2 == 0 ? c1 : c2;
                default -> ColorUtil.lerp(c1, c2, (float) k / ROWS);
            };
            if (trim.get() && (k == ROWS - 1 || j == 0 || j == COLS - 1)) col = ColorUtil.lerp(col, 0xFFFFFFFF, 0.55f);
            out.add(new WorldCosmetic.Face(q, 0xFF000000 | (ModelDraw.shade(col, 0.55 + 0.45 * light) & 0xFFFFFF)));
            count++;
        }
        lastQuadCount = count;
    }
}

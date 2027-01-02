package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.models.ModelDraw;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.Scene3D;
import dev.vexx.client.visual.SelfPose;
import dev.vexx.client.visual.Tones;
import java.util.ArrayList;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.List;

/** A cloth cape that streams behind you when you move and ripples when you stand. Drawn by the client; only you see it. */
@SuppressWarnings("this-escape")
public final class CustomCape extends Module implements WorldCosmetic, Previewable {
    public static final int COLS = 10, ROWS = 16;
    public static final String[] PATTERNS = {"Plain", "Gradient", "Striped", "Checker", "Chevron", "Emblem"};

    private final Setting.Mode style = add(new Setting.Mode("Pattern", "Look of the cloth.", "Gradient", PATTERNS));
    private final Setting.Mode theme = add(new Setting.Mode("Colours", "Colour theme. Custom uses your two colours below.", Tones.CUSTOM, Tones.NAMES));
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
        colour.showWhen(() -> theme.get().equals(Tones.CUSTOM));
        colour2.showWhen(() -> theme.get().equals(Tones.CUSTOM));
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

        int before = out.size();
        build(out, mesh(lean, now / 1000.0, length.get(), flow.get()), style.get(), tones(), g.playerX(),
                g.playerY() + (g.player().sneaking() ? -0.12 : 0), g.playerZ(), g.player().bodyYaw());
        lastQuadCount = (out.size() - before) / 2;
    }

    private Tones tones() {
        // the cloth has its own two custom colours, so "Custom" means exactly those
        return Tones.of(theme.get(), colour.get(), colour2.get());
    }

    public String theme() { return theme.get(); }

    public void setTheme(String name) { theme.set(name); }

    /** The two cloth colours a theme paints with: the background and the figure on it. */
    private static int[] cloth(String themeName, Tones t) {
        if (themeName.equals(Tones.CUSTOM)) return new int[]{t.primary(), t.secondary()};
        boolean dark = themeName.equals("Obsidian") || themeName.equals("Graphite");
        int base = dark ? t.primary() : ColorUtil.lerp(t.secondary(), 0xFF000000, 0.6f);
        return new int[]{base, dark ? t.highlight() : t.primary()};
    }

    /** Turns a cloth mesh into world faces for a player standing at (x, y, z) facing {@code yawDeg}. */
    private void build(List<WorldCosmetic.Face> out, double[][][] mesh, String pattern, Tones tones, double x, double y, double z, double yawDeg) {
        build(out, mesh, pattern, cloth(theme.get(), tones), x, y, z, yawDeg);
    }

    private void build(List<WorldCosmetic.Face> out, double[][][] mesh, String pattern, int[] c, double x, double y, double z, double yawDeg) {
        double yaw = Math.toRadians(yawDeg), cy = Math.cos(yaw), sy = Math.sin(yaw), s = 1.0 / 16.0;
        double[][][] w = new double[ROWS + 1][COLS + 1][];
        for (int k = 0; k <= ROWS; k++) for (int j = 0; j <= COLS; j++) {
            double[] a = mesh[k][j];
            w[k][j] = new double[]{x + a[0] * s * cy - a[2] * s * sy, y + a[1] * s, z + a[0] * s * sy + a[2] * s * cy};
        }
        for (int k = 0; k < ROWS; k++) for (int j = 0; j < COLS; j++) {
            double[][] q = {w[k][j], w[k][j + 1], w[k + 1][j + 1], w[k + 1][j]};
            double ux = q[1][0] - q[0][0], uy = q[1][1] - q[0][1], uz = q[1][2] - q[0][2];
            double vx = q[3][0] - q[0][0], vy = q[3][1] - q[0][1], vz = q[3][2] - q[0][2];
            double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nl < 1e-9) continue;
            double light = Math.abs((nx * 0.35 + ny * 0.85 + nz * 0.40) / nl) / Math.sqrt(0.35 * 0.35 + 0.85 * 0.85 + 0.4 * 0.4);
            int argb = 0xFF000000 | (ModelDraw.shade(cell(pattern, j, k, c[0], c[1]), 0.55 + 0.45 * light) & 0xFFFFFF);
            out.add(new WorldCosmetic.Face(q, argb));
            out.add(new WorldCosmetic.Face(new double[][]{q[3], q[2], q[1], q[0]}, argb));
        }
    }

    private int cell(String pattern, int j, int k, int c1, int c2) {
        int fromMiddle = j < COLS / 2 ? COLS / 2 - 1 - j : j - COLS / 2; // 0 at the two centre columns
        int col = switch (pattern) {
            case "Plain" -> c1;
            case "Striped" -> (j / 2) % 2 == 0 ? c1 : c2;
            case "Checker" -> (j / 2 + k / 2) % 2 == 0 ? c1 : c2;
            case "Chevron" -> Math.floorMod(k + fromMiddle, 6) < 2 ? c2 : c1;
            case "Emblem" -> { // a V in the upper middle of the cloth
                // each arm runs from the outer edge at the top down to the middle
                int arm = Math.max(0, 4 - (k - 2) / 2);
                yield k >= 2 && k <= 11 && (fromMiddle == arm || fromMiddle == arm - 1 && k >= 4) ? c2 : c1;
            }
            default -> ColorUtil.lerp(c1, c2, (float) k / (ROWS - 1));
        };
        return trim.get() && (k == ROWS - 1 || j == 0 || j == COLS - 1) ? ColorUtil.lerp(col, 0xFFFFFFFF, 0.55f) : col;
    }

    // ---- previews in the menu ----

    @Override public String previewTitle() { return "Cape"; }

    @Override public List<Previewable.Item> previewItems() {
        List<Previewable.Item> items = new ArrayList<>();
        String[] about = {"One solid colour.", "Fades from one colour to the other.", "Vertical stripes.", "A checkerboard weave.",
                "Repeating chevrons.", "The VEXX V."};
        for (int i = 0; i < PATTERNS.length; i++) items.add(new Previewable.Item("p:" + PATTERNS[i], PATTERNS[i], about[i]));
        for (String n : Tones.NAMES) items.add(new Previewable.Item("c:" + n, n, n.equals(Tones.CUSTOM) ? "Your two custom colours." : "The " + n + " theme."));
        return items;
    }

    @Override public String previewSelected() { return "p:" + style.get(); }

    @Override public boolean isSelected(String id) { return id.equals("p:" + style.get()) || id.equals("c:" + theme.get()); }

    @Override public boolean enableOnChoose() { return true; }

    @Override public void previewChoose(String id) {
        if (id.startsWith("p:")) style.set(id.substring(2));
        else if (id.startsWith("c:")) theme.set(id.substring(2));
    }

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        boolean patternCard = item.id().startsWith("p:");
        String pattern = patternCard ? item.id().substring(2) : style.get();
        String themeName = patternCard ? theme.get() : item.id().substring(2);
        List<WorldCosmetic.Face> faces = new ArrayList<>();
        build(faces, mesh(0.3, seconds, length.get(), flow.get()), pattern, cloth(themeName, Tones.of(themeName, colour.get(), colour2.get())), 0, 0, 0, 0);
        Scene3D.camera(Scene3D.swing(seconds) * 0.75, 0.12, 1.05, 2.3).draw(r, x, y, w, h, faces, null);
    }
}

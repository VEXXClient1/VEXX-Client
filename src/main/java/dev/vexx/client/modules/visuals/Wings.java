package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.models.ModelDraw;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.ModelFaces;
import dev.vexx.client.visual.SelfPose;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.ArrayList;
import java.util.List;

/**
 * Cosmetic 3D wings on your back, with a flapping animation. They are drawn by the client in third person (like the
 * other model drawing in Vexx), so only you see them.
 */
@SuppressWarnings("this-escape")
public final class Wings extends Module implements WorldCosmetic, Previewable {
    public static final String[] SCHEMES = {"Silver", "Obsidian", "Frost", "Custom"};

    private final Setting.Mode style = add(new Setting.Mode("Style", "Shape of the wings.", "Feathered", "Feathered", "Blade"));
    private final Setting.Mode scheme = add(new Setting.Mode("Colours", "Colour scheme.", "Silver", SCHEMES));
    private final Setting.Color custom = add(new Setting.Color("Custom colour", "Colour used by the Custom scheme.", 0xFFB8B8C0));
    private final Setting.Num size = add(new Setting.Num("Size", "Size of the wings.", 1.0, 0.5, 2.0, 0.1));
    private final Setting.Num flapRange = add(new Setting.Num("Flap range", "How far the wings swing, in degrees.", 14, 0, 35, 1));
    private final Setting.Num flapSpeed = add(new Setting.Num("Flap speed", "Flaps per second while standing still; faster as you move.", 0.8, 0.2, 3.0, 0.1));

    private final SelfPose.Speed speed = new SelfPose.Speed();
    private double phase;
    private long lastMs;
    /** When the wings began unfolding: -1 means "on the next frame", 0 means already open. */
    private long unfoldStart;
    /** What the last frame drew, for tests. */
    public volatile int lastQuadCount;
    public volatile double lastFlapDeg;
    /** How far the wings had opened on the last drawn frame, 0 to 1. */
    public volatile double lastUnfold;
    public static final double UNFOLD_MS = 900;

    public Wings() {
        super("wings", "Wings", "Flapping 3D wings on your back. Visible to you in third person. Client side only.", Restriction.NONE, Category.VISUALS);
    }

    @Override protected void onEnable() { unfoldStart = -1; lastUnfold = 0; }

    static int[] palette(String scheme, int custom) {
        return switch (scheme) {
            case "Obsidian" -> new int[]{0xFF1A1A1F, 0xFF34343B};
            case "Frost" -> new int[]{0xFFDDE8F2, 0xFF9DB8D2};
            case "Custom" -> new int[]{custom | 0xFF000000, ColorUtil.lerp(custom | 0xFF000000, 0xFFFFFFFF, 0.35f)};
            default -> new int[]{0xFFD2D2D8, 0xFF8E8E98};
        };
    }

    /** One flat piece of a wing in model pixels (16 to a block): four corners {x out, y up, z}, which palette colour and how bright. */
    record Piece(double[][] v, int colour, double shade) {}

    private static final List<Piece> FEATHERED = shape("Feathered"), BLADE = shape("Blade");
    /** Where each wing joins the back (x is mirrored for the other side). */
    private static final double ROOT_X = 1.5, ROOT_Y = 21.5;

    /** The right-hand wing (x positive). The left one is its mirror image. */
    static List<Piece> shape(String style) {
        List<Piece> out = new ArrayList<>();
        double[][] bone = {{ROOT_X, ROOT_Y}, {6, 26}, {11, 28}, {17, 25.5}};
        if (style.equals("Blade")) {
            double[] at = {0.35, 0.5, 0.65, 0.8, 0.93, 1.0}, len = {11, 14, 16, 16, 14, 11}, angle = {8, 22, 38, 55, 72, 92};
            for (int k = 0; k < at.length; k++) feather(out, along(bone, at[k]), len[k], angle[k], 1.5, -3.0 - 0.06 * k, k % 2, 1.0 - 0.04 * (k % 2), 0.02);
        } else {
            for (int k = 0; k < 8; k++) { // secondaries: under the arm, nearly straight down
                double f = k / 7.0;
                feather(out, along(bone, 0.04 + 0.6 * f), 8.5 + 4.0 * f, 2 + 30 * f, 1.7, -3.0 - 0.05 * k, 1, 0.92 + 0.08 * (k % 2), 0.45);
            }
            for (int k = 0; k < 7; k++) { // primaries: the long outer fan
                double f = k / 6.0;
                feather(out, along(bone, 0.66 + 0.34 * f), 13.5 - 3.0 * Math.abs(f - 0.45), 36 + 52 * f, 1.5, -3.45 - 0.05 * k, k % 2 == 0 ? 0 : 1, 0.96, 0.3);
            }
            for (int k = 0; k < 11; k++) { // coverts: the short row that hides the roots of the long ones
                double f = k / 10.0;
                feather(out, along(bone, 0.02 + 0.9 * f), 4.5 + 1.5 * Math.sin(Math.PI * f), 6 + 62 * f, 1.3, -3.9 - 0.03 * k, 0, 0.9 + 0.1 * (k % 2), 0.55);
            }
        }
        for (int k = 0; k < bone.length - 1; k++) { // the leading edge
            double[] a = bone[k], b = bone[k + 1];
            double t0 = 1.5 - 0.35 * k, t1 = 1.5 - 0.35 * (k + 1);
            out.add(new Piece(new double[][]{{a[0], a[1] + t0 * 0.6, -4.3}, {b[0], b[1] + t1 * 0.6, -4.3}, {b[0], b[1] - t1, -4.3}, {a[0], a[1] - t0, -4.3}}, 0, 1.0));
        }
        return List.copyOf(out);
    }

    /** A point a fraction of the way along the bone. */
    private static double[] along(double[][] bone, double f) {
        double g = Math.max(0, Math.min(0.999999, f)) * (bone.length - 1);
        int k = (int) g;
        double t = g - k;
        return new double[]{bone[k][0] + (bone[k + 1][0] - bone[k][0]) * t, bone[k][1] + (bone[k + 1][1] - bone[k][1]) * t};
    }

    /** A feather hanging from {@code base} at an angle from straight down (turning outward): a broad vane, then a pointed tip. */
    private static void feather(List<Piece> out, double[] base, double length, double angleDeg, double half, double z, int colour, double shade, double tip) {
        double a = Math.toRadians(angleDeg), dx = Math.sin(a), dy = -Math.cos(a), nx = -dy, ny = dx;
        double mx = base[0] + dx * length * 0.68, my = base[1] + dy * length * 0.68;
        double ex = base[0] + dx * length, ey = base[1] + dy * length;
        double[] a1 = {base[0] + nx * half * 0.75, base[1] + ny * half * 0.75, z}, a2 = {base[0] - nx * half * 0.75, base[1] - ny * half * 0.75, z};
        double[] m1 = {mx + nx * half, my + ny * half, z}, m2 = {mx - nx * half, my - ny * half, z};
        double[] e1 = {ex + nx * half * tip, ey + ny * half * tip, z}, e2 = {ex - nx * half * tip, ey - ny * half * tip, z};
        out.add(new Piece(new double[][]{a1, m1, m2, a2}, colour, shade));
        out.add(new Piece(new double[][]{m1, e1, e2, m2}, colour, shade * 0.78));
    }

    private static List<Piece> pieces(String style) { return style.equals("Blade") ? BLADE : FEATHERED; }

    /** Turns a right-wing point about the root by the flap angle; the outer parts also sweep back. Side -1 mirrors it. */
    private static double[] pose(double[] p, int side, double flapRad, double scale) {
        double x = (p[0] - ROOT_X) * scale, y = (p[1] - ROOT_Y) * scale;
        double rx = x * Math.cos(flapRad) - y * Math.sin(flapRad), ry = x * Math.sin(flapRad) + y * Math.cos(flapRad);
        double sweep = Math.max(0, x) * 0.22;
        return new double[]{side * (ROOT_X + rx), ROOT_Y + ry, -2.6 + (p[2] + 2.6) * scale - sweep};
    }

    @Override
    public void emitWorld(GameSnapshot g, List<WorldCosmetic.Face> out) {
        double v = speed.update(g);
        if (!g.inWorld() || !g.player().thirdPerson()) return;
        double t = g.nowMs() / 1000.0;
        double moving = Math.min(1.0, v / 4.0);
        // the phase is accumulated so a change of speed never makes the wings jump
        double dt = lastMs == 0 ? 0 : Math.min(0.1, (g.nowMs() - lastMs) / 1000.0);
        lastMs = g.nowMs();
        phase += dt * Math.PI * 2 * flapSpeed.get() * (1.0 + 1.2 * moving);
        // a quicker downstroke and a slower lift reads like a real wing beat
        double flap = flapRange.get() * (1.0 + 0.7 * moving) * Math.sin(phase + 0.35 * Math.sin(phase));
        if (unfoldStart == -1) unfoldStart = g.nowMs();
        double u = unfoldStart == 0 ? 1 : Math.min(1.0, (g.nowMs() - unfoldStart) / UNFOLD_MS);
        double unfold = u * u * (3 - 2 * u); // eases out of the folded pose and settles into the open one
        lastUnfold = unfold;
        lastFlapDeg = flap;
        double unit = size.get() / 16.0, grow = 0.35 + 0.65 * unfold, flapRad = Math.toRadians(flap + 45 * (1 - unfold));
        double yaw = Math.toRadians(g.player().bodyYaw()), cy = Math.cos(yaw), sy = Math.sin(yaw);
        double oy = g.playerY() + (g.player().sneaking() ? -0.12 : 0);
        int[] colours = palette(scheme.get(), custom.get());
        int count = 0;
        for (int side = -1; side <= 1; side += 2) {
            for (Piece piece : pieces(style.get())) {
                double[][] w = new double[4][];
                for (int i = 0; i < 4; i++) {
                    double[] m = pose(piece.v()[i], side, flapRad, grow);
                    w[i] = new double[]{g.playerX() + m[0] * unit * cy - m[2] * unit * sy, oy + m[1] * unit, g.playerZ() + m[0] * unit * sy + m[2] * unit * cy};
                }
                int argb = 0xFF000000 | (ModelDraw.shade(colours[piece.colour()], piece.shade()) & 0xFFFFFF);
                out.add(new WorldCosmetic.Face(w, argb));
                out.add(new WorldCosmetic.Face(new double[][]{w[3], w[2], w[1], w[0]}, argb)); // seen from the front too
                count++;
            }
        }
        lastQuadCount = count;
    }

    // ---- previews in the menu ----

    @Override public String previewTitle() { return "Wing styles"; }

    @Override public List<Previewable.Item> previewItems() {
        List<Previewable.Item> items = new ArrayList<>();
        for (String st : new String[]{"Feathered", "Blade"}) {
            for (String sc : SCHEMES) items.add(new Previewable.Item(st + "/" + sc, st + " " + sc, st.equals("Blade") ? "Sharp blades in " + sc + "." : "Layered feathers in " + sc + "."));
        }
        return items;
    }

    @Override public String previewSelected() { return style.get() + "/" + scheme.get(); }

    @Override public void previewChoose(String id) {
        String[] parts = id.split("/");
        style.set(parts[0]);
        scheme.set(parts[1]);
    }

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        String[] parts = item.id().split("/");
        int[] colours = palette(parts[1], custom.get());
        r.fillGradientV(x, y, w, h, 0xFF17181C, 0xFF08080A);
        float k = Math.min(w / 60f, h / 40f), cx = x + w / 2, top = y + h * 0.5f;
        r.fillRoundRect(cx - 3 * k, top - 8 * k, 6 * k, 18 * k, 2, 0xFF3A3A40); // a stand-in back
        double flap = Math.toRadians(8 * Math.sin(seconds * Math.PI * 2 * flapSpeed.get()));
        for (int side = -1; side <= 1; side += 2) {
            for (Piece piece : pieces(parts[0])) {
                float[] q = new float[8];
                for (int i = 0; i < 4; i++) {
                    double[] m = pose(piece.v()[i], side, flap, 1.0);
                    q[i * 2] = (float) (cx + m[0] * k);
                    q[i * 2 + 1] = (float) (top - (m[1] - ROOT_Y) * k);
                }
                r.fillQuad(q[0], q[1], q[2], q[3], q[4], q[5], q[6], q[7], 0xFF000000 | (ModelDraw.shade(colours[piece.colour()], piece.shade()) & 0xFFFFFF));
            }
        }
    }
}

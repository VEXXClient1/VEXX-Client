package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.models.ModelDraw;
import dev.vexx.client.visual.Scene3D;
import dev.vexx.client.visual.SelfPose;
import dev.vexx.client.visual.Tones;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.ArrayList;
import java.util.List;

/**
 * Cosmetic 3D wings on your back. They fold out when they appear and fold away when they leave, flap while they are
 * open, and are drawn by the client in third person, so only you see them.
 */
@SuppressWarnings("this-escape")
public final class Wings extends Module implements WorldCosmetic, Previewable {
    public static final String[] STYLES = {"Feathered", "Blade"};
    public static final String[] SHOW = {"Always", "Moving", "Standing still", "In the air"};

    private final Setting.Mode style = add(new Setting.Mode("Style", "Shape of the wings.", "Feathered", STYLES));
    private final Setting.Mode scheme = add(new Setting.Mode("Colours", "Colour theme.", "Silver", Tones.NAMES));
    private final Setting.Color custom = add(new Setting.Color("Custom colour", "Outer colour of the Custom theme.", 0xFFB8B8C0));
    private final Setting.Color custom2 = add(new Setting.Color("Custom second colour", "Inner colour of the Custom theme.", 0xFF6E6E78));
    private final Setting.Num size = add(new Setting.Num("Size", "Size of the wings.", 1.0, 0.5, 2.0, 0.1));
    private final Setting.Num flapRange = add(new Setting.Num("Flap range", "How far the wings swing, in degrees.", 14, 0, 35, 1));
    private final Setting.Num flapSpeed = add(new Setting.Num("Flap speed", "Flaps per second while standing still; faster as you move.", 0.8, 0.2, 3.0, 0.1));
    private final Setting.Num foldSpeed = add(new Setting.Num("Unfold speed", "How quickly the wings open and close.", 1.0, 0.4, 2.5, 0.1));
    private final Setting.Mode show = add(new Setting.Mode("Show", "When the wings are out. They fold away smoothly the rest of the time.", "Always", SHOW));
    private final Setting.Num opacity = add(new Setting.Num("Opacity", "How solid the wings are, in percent.", 100, 20, 100, 5));
    private final Setting.Bool frontView = add(new Setting.Bool("Show in front view", "Keep the wings when the camera looks at your face.", true));

    private final SelfPose.Speed speed = new SelfPose.Speed();
    private double phase, open, openVelocity, lastY;
    private long lastMs, airUntil, moveUntil;
    /** What the last frame drew, for tests. */
    public volatile int lastQuadCount;
    public volatile double lastFlapDeg;
    /** How far the wings had opened on the last frame, 0 to 1. */
    public volatile double lastUnfold;

    public Wings() {
        super("wings", "Wings", "Flapping 3D wings on your back. Visible to you in third person. Right-click to preview.", Restriction.NONE, Category.VISUALS);
        custom.showWhen(() -> scheme.get().equals(Tones.CUSTOM));
        custom2.showWhen(() -> scheme.get().equals(Tones.CUSTOM));
    }

    @Override public boolean lingering() { return open > 0; }

    /** One flat piece of a wing in model pixels (16 to a block): four corners {x out, y up, z}, which tone and how bright. */
    record Piece(double[][] v, int colour, double shade) {}

    /** Where each wing joins the back (x is mirrored for the other side). */
    private static final double ROOT_X = 1.5, ROOT_Y = 21.5;
    private static final double[][] BONE_OPEN = {{ROOT_X, ROOT_Y}, {6, 26}, {11, 28}, {17, 25.5}};
    private static final double[][] BONE_FOLDED = {{ROOT_X, ROOT_Y}, {3.0, 24.8}, {4.0, 27.0}, {5.4, 22.5}};

    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    /** The right-hand wing (x positive) at a given openness. The left one is its mirror image. */
    static List<Piece> shape(String style, double openness) {
        List<Piece> out = new ArrayList<>();
        double arm = smooth(openness * 1.25);
        double[][] bone = new double[4][];
        for (int k = 0; k < 4; k++) {
            bone[k] = new double[]{BONE_FOLDED[k][0] + (BONE_OPEN[k][0] - BONE_FOLDED[k][0]) * arm,
                    BONE_FOLDED[k][1] + (BONE_OPEN[k][1] - BONE_FOLDED[k][1]) * arm};
        }
        if (style.equals("Blade")) {
            double[] at = {0.35, 0.5, 0.65, 0.8, 0.93, 1.0}, len = {11, 14, 16, 16, 14, 11}, angle = {8, 22, 38, 55, 72, 92};
            for (int k = 0; k < at.length; k++) {
                double fan = fan(openness, (double) k / at.length);
                feather(out, along(bone, at[k]), len[k] * (0.7 + 0.3 * fan), angle[k] * (0.1 + 0.9 * fan), 1.5, -3.0 - 0.06 * k, k % 2, 1.0 - 0.04 * (k % 2), 0.02);
            }
        } else {
            for (int k = 0; k < 8; k++) { // secondaries: under the arm, nearly straight down
                double f = k / 7.0, fan = fan(openness, f * 0.5);
                feather(out, along(bone, 0.04 + 0.6 * f), (8.5 + 4.0 * f) * (0.75 + 0.25 * fan), (2 + 30 * f) * (0.15 + 0.85 * fan), 1.7,
                        -3.0 - 0.05 * k, 1, 0.92 + 0.08 * (k % 2), 0.45);
            }
            for (int k = 0; k < 7; k++) { // primaries: the long outer fan
                double f = k / 6.0, fan = fan(openness, 0.4 + 0.6 * f);
                feather(out, along(bone, 0.66 + 0.34 * f), (13.5 - 3.0 * Math.abs(f - 0.45)) * (0.7 + 0.3 * fan), (36 + 52 * f) * (0.1 + 0.9 * fan), 1.5,
                        -3.45 - 0.05 * k, k % 2 == 0 ? 0 : 1, 0.96, 0.3);
            }
            for (int k = 0; k < 11; k++) { // coverts: the short row that hides the roots of the long ones
                double f = k / 10.0, fan = fan(openness, f * 0.7);
                feather(out, along(bone, 0.02 + 0.9 * f), 4.5 + 1.5 * Math.sin(Math.PI * f), (6 + 62 * f) * (0.2 + 0.8 * fan), 1.3,
                        -3.9 - 0.03 * k, 0, 0.9 + 0.1 * (k % 2), 0.55);
            }
        }
        for (int k = 0; k < bone.length - 1; k++) { // the leading edge
            double[] a = bone[k], b = bone[k + 1];
            double t0 = 1.5 - 0.35 * k, t1 = 1.5 - 0.35 * (k + 1);
            out.add(new Piece(new double[][]{{a[0], a[1] + t0 * 0.6, -4.3}, {b[0], b[1] + t1 * 0.6, -4.3}, {b[0], b[1] - t1, -4.3}, {a[0], a[1] - t0, -4.3}}, 2, 0.92));
        }
        return out;
    }

    /** Each feather starts to spread a little after the one before it, so the wing opens like a fan. */
    private static double fan(double openness, double order) { return smooth(openness * 1.35 - 0.35 * order); }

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

    /** Turns a right-wing point about the root by the flap angle; the outer parts also sweep back. Side -1 mirrors it. */
    private static double[] pose(double[] p, int side, double flapRad, double scale) {
        double x = (p[0] - ROOT_X) * scale, y = (p[1] - ROOT_Y) * scale;
        double rx = x * Math.cos(flapRad) - y * Math.sin(flapRad), ry = x * Math.sin(flapRad) + y * Math.cos(flapRad);
        double sweep = Math.max(0, x) * 0.22;
        return new double[]{side * (ROOT_X + rx), ROOT_Y + ry, -2.6 + (p[2] + 2.6) * scale - sweep};
    }

    /** The shape of both wings without their colours, so that cards differing only in colour can share it. */
    private record Mesh(List<double[][]> quads, int[] colour, double[] shade) {}

    private static Mesh mesh(String style, double openness, double flapDeg, double scale, double x, double y, double z, double yawDeg) {
        double unit = scale / 16.0, grow = 0.6 + 0.4 * smooth(openness), flapRad = Math.toRadians(flapDeg);
        double yaw = Math.toRadians(yawDeg), cy = Math.cos(yaw), sy = Math.sin(yaw);
        List<Piece> pieces = shape(style, openness);
        List<double[][]> quads = new ArrayList<>(pieces.size() * 2);
        int[] colour = new int[pieces.size() * 2];
        double[] shade = new double[pieces.size() * 2];
        int n = 0;
        for (int side = -1; side <= 1; side += 2) {
            for (Piece piece : pieces) {
                double[][] w = new double[4][];
                for (int i = 0; i < 4; i++) {
                    double[] m = pose(piece.v()[i], side, flapRad, grow);
                    w[i] = new double[]{x + m[0] * unit * cy - m[2] * unit * sy, y + m[1] * unit, z + m[0] * unit * sy + m[2] * unit * cy};
                }
                colour[n] = piece.colour();
                shade[n++] = piece.shade();
                quads.add(w);
            }
        }
        return new Mesh(quads, colour, shade);
    }

    private static void paint(List<WorldCosmetic.Face> out, Mesh mesh, Tones tones, double alpha) {
        int[] colours = {tones.primary(), tones.secondary(), tones.highlight()};
        int a = (int) Math.round(255 * Math.max(0, Math.min(1, alpha))) << 24;
        for (int i = 0; i < mesh.quads().size(); i++) {
            double[][] w = mesh.quads().get(i);
            int argb = a | (ModelDraw.shade(colours[mesh.colour()[i]], mesh.shade()[i]) & 0xFFFFFF);
            out.add(new WorldCosmetic.Face(w, argb));
            out.add(new WorldCosmetic.Face(new double[][]{w[3], w[2], w[1], w[0]}, argb)); // seen from the front too
        }
    }

    /** Builds both wings for a player standing at (x, y, z) facing {@code yawDeg}. */
    private static void build(List<WorldCosmetic.Face> out, String style, Tones tones, double openness, double flapDeg, double scale,
                              double alpha, double x, double y, double z, double yawDeg) {
        paint(out, mesh(style, openness, flapDeg, scale, x, y, z, yawDeg), tones, alpha);
    }

    // one mesh per style: all the cards of one frame pose their wings the same way
    private final java.util.HashMap<String, Mesh> cardMeshes = new java.util.HashMap<>();
    private double cardFlap, cardScale;

    private Mesh cardMesh(String st, double flapDeg, double scale) {
        if (flapDeg != cardFlap || scale != cardScale) {
            cardMeshes.clear();
            cardFlap = flapDeg;
            cardScale = scale;
        }
        return cardMeshes.computeIfAbsent(st, k -> mesh(k, 1.0, flapDeg, scale, 0, 0, 0, 0));
    }

    @Override public void releasePreviews() { cardMeshes.clear(); }

    /** Open feathered wings on a player at the origin, for the theme preview. */
    static void preview(List<WorldCosmetic.Face> out, Tones tones, float seconds) {
        build(out, "Feathered", tones, 1.0, 10 * Math.sin(seconds * 5), 0.85, 1.0, 0, 0, 0, 0);
    }

    private boolean wanted(GameSnapshot g, double v) {
        if (!isEnabled()) return false;
        long now = g.nowMs();
        if (lastMs != 0 && Math.abs(g.playerY() - lastY) > 0.02) airUntil = now + 350;
        if (v > 0.6) moveUntil = now + 350; // a short grace, so the wings do not twitch at the edges of a state
        lastY = g.playerY();
        return switch (show.get()) {
            case "Moving" -> now < moveUntil;
            case "Standing still" -> now >= moveUntil && now >= airUntil;
            case "In the air" -> now < airUntil;
            default -> true;
        };
    }

    @Override
    public void emitWorld(GameSnapshot g, List<WorldCosmetic.Face> out) {
        if (!g.inWorld()) { open = 0; openVelocity = 0; lastMs = 0; lastUnfold = 0; return; }
        double v = speed.update(g);
        double target = wanted(g, v) ? 1 : 0;
        double dt = lastMs == 0 ? 0 : Math.max(0, Math.min(0.1, (g.nowMs() - lastMs) / 1000.0));
        lastMs = g.nowMs();
        // a critically damped spring: smooth from rest, no overshoot, and it can turn round halfway without a jump
        double w = 7.0 * foldSpeed.get(), d = open - target, c = openVelocity + w * d, decay = Math.exp(-w * dt);
        open = target + (d + c * dt) * decay;
        openVelocity = (openVelocity - w * c * dt) * decay;
        if (Math.abs(open - target) < 0.004) { open = target; openVelocity = 0; }
        open = Math.max(0, Math.min(1, open));
        lastUnfold = open;

        double moving = Math.min(1.0, v / 4.0);
        // the phase is accumulated so a change of speed never makes the wings jump
        phase += dt * Math.PI * 2 * flapSpeed.get() * (1.0 + 1.2 * moving);
        // a quicker downstroke and a slower lift reads like a real wing beat
        double flap = flapRange.get() * (1.0 + 0.7 * moving) * Math.sin(phase + 0.35 * Math.sin(phase)) * open;
        lastFlapDeg = flap;
        lastQuadCount = 0;
        if (open <= 0 || !g.player().thirdPerson()) return;
        if (!frontView.get() && !SelfPose.backVisible(g)) return;
        int before = out.size();
        // switched off, the last stretch of the fold also fades
        double fade = isEnabled() || open > 0.35 ? 1 : open / 0.35;
        build(out, style.get(), tones(), open, flap + 40 * (1 - open), size.get(), opacity.get() / 100.0 * fade,
                g.playerX(), g.playerY() + (g.player().sneaking() ? -0.12 : 0), g.playerZ(), g.player().bodyYaw());
        lastQuadCount = (out.size() - before) / 2;
    }

    private Tones tones() { return Tones.of(scheme.get(), custom.get(), custom2.get()); }

    /** The colour theme in use. */
    public String theme() { return scheme.get(); }

    public void setTheme(String name) { scheme.set(name); }

    // ---- previews in the menu ----

    @Override public String previewTitle() { return "Wings"; }

    @Override public List<Previewable.Item> previewItems() {
        List<Previewable.Item> items = new ArrayList<>();
        for (String st : STYLES) items.add(new Previewable.Item("s:" + st, st, st.equals("Blade") ? "Long sharp blades." : "Layered feathers."));
        for (String sc : Tones.NAMES) items.add(new Previewable.Item("c:" + sc, sc, sc.equals(Tones.CUSTOM) ? "Your two custom colours." : "The " + sc + " theme."));
        return items;
    }

    @Override public String previewSelected() { return "s:" + style.get(); }

    @Override public boolean isSelected(String id) { return id.equals("s:" + style.get()) || id.equals("c:" + scheme.get()); }

    @Override public boolean enableOnChoose() { return true; }

    @Override public void previewChoose(String id) {
        if (id.startsWith("s:")) style.set(id.substring(2));
        else if (id.startsWith("c:")) scheme.set(id.substring(2));
    }

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        boolean shapeCard = item.id().startsWith("s:");
        String st = shapeCard ? item.id().substring(2) : style.get();
        Tones t = shapeCard ? tones() : Tones.of(item.id().substring(2), custom.get(), custom2.get());
        List<WorldCosmetic.Face> faces = new ArrayList<>();
        paint(faces, cardMesh(st, flapRange.get() * Math.sin(seconds * Math.PI * 2 * flapSpeed.get()), size.get()), t, opacity.get() / 100.0);
        Scene3D.camera(Scene3D.swing(seconds), 0.12, 1.3, 3.8 * Math.max(1.0, 0.4 + 0.6 * size.get())).draw(r, x, y, w, h, faces, null);
    }
}

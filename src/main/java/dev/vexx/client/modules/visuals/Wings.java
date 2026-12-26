package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.models.ModelDef;
import dev.vexx.client.models.ModelDraw;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.ModelFaces;
import dev.vexx.client.visual.SelfPose;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.List;

/**
 * Cosmetic 3D wings on your back, with a flapping animation. They are drawn by the client in third person (like the
 * other model drawing in Vexx), so only you see them.
 */
@SuppressWarnings("this-escape")
public final class Wings extends Module implements WorldCosmetic {
    public static final String[] SCHEMES = {"Silver", "Obsidian", "Frost", "Custom"};

    private final Setting.Mode style = add(new Setting.Mode("Style", "Shape of the wings.", "Feathered", "Feathered", "Blade"));
    private final Setting.Mode scheme = add(new Setting.Mode("Colours", "Colour scheme.", "Silver", SCHEMES));
    private final Setting.Color custom = add(new Setting.Color("Custom colour", "Colour used by the Custom scheme.", 0xFFB8B8C0));
    private final Setting.Num size = add(new Setting.Num("Size", "Size of the wings.", 1.0, 0.5, 2.0, 0.1));
    private final Setting.Num flapRange = add(new Setting.Num("Flap range", "How far the wings swing, in degrees.", 14, 0, 35, 1));
    private final Setting.Num flapSpeed = add(new Setting.Num("Flap speed", "Flaps per second while standing still; faster as you move.", 0.8, 0.2, 3.0, 0.1));

    private final SelfPose.Speed speed = new SelfPose.Speed();
    private ModelDef cached;
    private String cachedKey = "";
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

    public ModelDef model() {
        String key = style.get() + "/" + scheme.get() + "/" + (scheme.get().equals("Custom") ? custom.get() : 0);
        if (!key.equals(cachedKey)) { cached = build(style.get(), palette(scheme.get(), custom.get())); cachedKey = key; }
        return cached;
    }

    /** Builds the wing pair. Model pixels, 16 to a block; the root is on the upper back. */
    static ModelDef build(String style, int[] c) {
        var b = ModelDef.builder("wings", "Wings", "Wings");
        boolean blade = style.equals("Blade");
        double[] len = blade ? new double[]{16, 23, 21, 14} : new double[]{12, 16, 19, 18, 15, 11};
        double[] roll = blade ? new double[]{-6, 14, 34, 54} : new double[]{-22, -9, 4, 17, 30, 43};
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < len.length; i++) {
                b.feather((side < 0 ? "r" : "l") + i, side, side * 2.2, 21.5, -2.9, len[i], blade ? 2.0 : 3.0, blade ? 0.7 : 0.8, roll[i], c[i % 2]);
            }
        }
        return b.build();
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
        var quads = ModelDraw.quads(model(), g.playerX(), g.playerY() + (g.player().sneaking() ? -0.12 : 0), g.playerZ(), g.player().bodyYaw(),
                size.get() * (0.35 + 0.65 * unfold) / 16.0, 0, flap + 45 * (1 - unfold), ModelFaces.eye(g.camX(), g.camY(), g.camZ()));
        lastQuadCount = quads.size();
        ModelFaces.add(out, quads, 1f);
    }
}

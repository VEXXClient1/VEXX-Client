package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Target;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.models.ModelDef;
import dev.vexx.client.models.ModelDraw;
import dev.vexx.client.models.ModelLibrary;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.Projector;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws a custom 3D character over other players. Right-click the module in the menu to see all the models as pictures.
 * The characters are drawn on top of the game (like the ESP modules). While the module is active the game's own model
 * for those players is skipped (see EntityRenderManagerMixin), so only the custom character shows.
 */
@SuppressWarnings("this-escape")
public final class CustomModels extends Module implements Overlay, Previewable {
    private final Setting.Mode model = add(new Setting.Mode("Model", "Which character to show. Right-click the module to browse them with pictures.",
            ModelLibrary.all().get(0).name, ModelLibrary.names()));
    private final Setting.Num scale = add(new Setting.Num("Scale", "Size of the characters.", 1.0, 0.5, 2.0, 0.1));
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest player to draw, in blocks.", 48, 8, 128, 4));
    private final Setting.Bool animate = add(new Setting.Bool("Walk animation", "Swing arms and legs while the player moves.", true));

    private static final class Motion {
        double x, z, phase, amount;
        long ms;
        boolean seen;
    }

    private final Map<Integer, Motion> motion = new HashMap<>();

    public CustomModels() {
        super("custom_models", "Custom Models", "Shows other players as custom 3D characters, drawn over walls. Right-click to browse the models. Singleplayer and permitted servers only.",
                Restriction.PERMITTED_ONLY, Category.VISUALS);
    }

    /**
     * True when a player this far away is being drawn as a custom model, so the game should skip its own model
     * for them. Players beyond {@link #range} are not drawn by this module, so they keep the normal look.
     */
    public boolean replaces(double distance) { return distance <= range.get(); }

    public ModelDef current() { return ModelLibrary.byName(model.get()); }

    /** Updates and returns the swing angle (radians) for a player from how fast they are moving. */
    public double swingFor(Target t, long nowMs) {
        Motion m = motion.computeIfAbsent(t.id(), k -> {
            Motion n = new Motion();
            n.x = t.x();
            n.z = t.z();
            n.ms = nowMs;
            return n;
        });
        m.seen = true;
        double dt = (nowMs - m.ms) / 1000.0;
        if (dt > 0.001) {
            double speed = Math.hypot(t.x() - m.x, t.z() - m.z) / dt;
            if (dt > 0.5 || speed > 20) speed = 0; // a teleport or a long gap is not walking
            m.amount += (Math.min(1.0, speed / 4.3) - m.amount) * Math.min(1.0, dt * 10);
            m.phase += speed * dt * 1.6;
            m.x = t.x();
            m.z = t.z();
            m.ms = nowMs;
        }
        return animate.get() ? m.amount * 0.9 * Math.sin(m.phase * Math.PI) : 0;
    }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        for (Motion m : motion.values()) m.seen = false;
        List<Target> players = new ArrayList<>();
        for (Target t : g.targets()) if (t.kind() == Target.Kind.PLAYER && g.distanceTo(t) <= range.get()) players.add(t);
        players.sort(Comparator.comparingDouble((Target t) -> g.distanceTo(t)).reversed()); // far first, near on top
        ModelDef def = current();
        ModelDraw.View view = ModelDraw.worldView(p, g.camX(), g.camY(), g.camZ());
        for (Target t : players) {
            double swing = swingFor(t, g.nowMs());
            ModelDraw.render(r, def, t.x(), t.y(), t.z(), t.yaw(), scale.get() / 16.0, swing, view);
        }
        motion.values().removeIf(m -> !m.seen);
    }

    // ---- gallery ----

    @Override public String previewTitle() { return "Custom Models"; }

    @Override public List<Previewable.Item> previewItems() {
        List<Previewable.Item> out = new ArrayList<>();
        for (ModelDef m : ModelLibrary.all()) out.add(new Previewable.Item(m.id, m.name, m.description));
        return out;
    }

    @Override public String previewSelected() { return current().id; }

    @Override public void previewChoose(String id) { model.set(ModelLibrary.byId(id).name); }

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        ModelDef m = ModelLibrary.byId(item.id());
        float feet = y + h - 8, cx = x + w / 2f;
        r.fillRoundRect(cx - w * 0.28f, feet - 3, w * 0.56f, 7, 3.5f, 0x40000000);
        float ppb = (h - 18) / (float) Math.max(1.0, m.heightBlocks());
        double spin = seconds * 40 + (item.id().hashCode() & 255);
        double walk = 0.5 * Math.sin(seconds * 3);
        ModelDraw.render(r, m, 0, 0, 0, spin, 1 / 16.0, walk, ModelDraw.pictureView(cx, feet, ppb, 0.28));
    }
}

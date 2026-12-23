package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.models.ModelDef;
import dev.vexx.client.models.ModelDraw;
import dev.vexx.client.visual.ModelFaces;
import dev.vexx.client.visual.SelfPose;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.List;

/** Translucent silhouettes left where you were a moment ago, fading out. Drawn by the client; only you see them. */
@SuppressWarnings("this-escape")
public final class Afterimages extends Module implements WorldCosmetic {
    private record Sample(double x, double y, double z, float yaw, double swing, long ms) {}

    private final Setting.Num count = add(new Setting.Num("Images", "How many afterimages at once.", 5, 2, 10, 1));
    private final Setting.Num interval = add(new Setting.Num("Spacing", "Milliseconds between images.", 90, 40, 300, 10));
    private final Setting.Num opacity = add(new Setting.Num("Opacity", "How solid the newest image is, in percent.", 55, 10, 100, 5));
    private final Setting.Color colour = add(new Setting.Color("Colour", "Colour of the silhouettes.", 0xFFB8B8C0));
    private final Setting.Bool onlyMoving = add(new Setting.Bool("Only when moving", "Leave images only while you move.", true));

    private final ArrayDeque<Sample> history = new ArrayDeque<>();
    private final SelfPose.Speed speed = new SelfPose.Speed();
    private double phase;
    private long lastMs;
    private ModelDef cached;
    private int cachedColour;
    /** What the last frame drew, for tests. */
    public volatile int lastDrawn;

    public Afterimages() {
        super("afterimages", "Afterimages", "Fading silhouettes of where you just were. Drawn by the client, so only you see them.", Restriction.NONE, Category.VISUALS);
    }

    private ModelDef model() {
        if (cached == null || cachedColour != colour.get()) {
            int c = colour.get() | 0xFF000000;
            cached = ModelDef.builder("ghost", "Ghost", "Silhouette").humanoid(c, c, c, c).build();
            cachedColour = colour.get();
        }
        return cached;
    }

    public int stored() { return history.size(); }

    @Override
    public void emitWorld(GameSnapshot g, List<WorldCosmetic.Face> out) {
        if (!g.inWorld()) return;
        double v = speed.update(g);
        long now = g.nowMs();
        if (lastMs != 0) phase += v * (now - lastMs) / 1000.0 * 1.6;
        lastMs = now;
        long gap = interval.getInt(), life = gap * count.getInt();
        Sample last = history.peekLast();
        boolean moved = last == null || Math.hypot(g.playerX() - last.x, g.playerZ() - last.z) > 0.15 || Math.abs(g.playerY() - last.y) > 0.15;
        if ((moved || !onlyMoving.get()) && (last == null || now - last.ms >= gap)) {
            history.addLast(new Sample(g.playerX(), g.playerY(), g.playerZ(), g.player().bodyYaw(), 0.5 * Math.min(1.0, v / 4.3) * Math.sin(phase * Math.PI), now));
        }
        while (!history.isEmpty() && now - history.peekFirst().ms > life) history.pollFirst();

        int drawn = 0;
        var view = ModelFaces.eye(g.camX(), g.camY(), g.camZ());
        ModelDef def = model();
        for (Iterator<Sample> it = history.iterator(); it.hasNext(); ) {
            Sample s = it.next();
            if (Math.hypot(s.x - g.camX(), s.z - g.camZ()) < 0.8) continue; // the camera is inside it
            if (Math.hypot(s.x - g.playerX(), s.z - g.playerZ()) < 0.35 && Math.abs(s.y - g.playerY()) < 0.35) continue; // where you stand now
            float a = (float) (opacity.get() / 100.0 * (1.0 - (double) (now - s.ms) / life));
            if (a <= 0.02f) continue;
            ModelFaces.add(out, ModelDraw.quads(def, s.x, s.y, s.z, s.yaw, 1.0 / 16.0, s.swing, view), a);
            drawn++;
        }
        lastDrawn = drawn;
    }
}

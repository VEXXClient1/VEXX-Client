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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Marks where a nearby player disappeared. A player who vanishes close to you is recorded as a "logout spot"
 * (it may also be a death or a teleport: the game does not tell us which). Spots expire and are removed when the
 * player is seen again.
 */
public final class LogoutSpots extends Module implements Overlay {
    public record Spot(String name, double x, double y, double z, float width, float height, long atMs) {}

    private final Setting.Num vanishRange = add(new Setting.Num("Record within", "Only record players who vanish this close, in blocks.", 48, 8, 128, 4));
    private final Setting.Num keepMinutes = add(new Setting.Num("Keep for", "How long a spot stays, in minutes.", 5, 1, 30, 1));
    private final Setting.Color color = add(new Setting.Color("Colour", "Marker colour.", 0xFFFFB347));

    private final Map<Integer, Target> last = new HashMap<>();
    private final List<Spot> spots = new ArrayList<>();
    private double lastCx, lastCz;
    private boolean have;

    public LogoutSpots() {
        super("logout_spots", "Logout Spots", "Marks where nearby players disappeared (log-outs, deaths or teleports). Singleplayer and permitted servers only.", Restriction.PERMITTED_ONLY,
                Category.DONUT_SMP, Category.VISUALS);
    }

    public List<Spot> spots() { return List.copyOf(spots); }

    /** Forgets everything: positions mean nothing in another world, dimension or server. */
    public void reset() {
        spots.clear();
        last.clear();
        have = false;
    }

    /** Updates the tracking from this frame's targets. Separate from drawing so it can be tested. */
    public void track(GameSnapshot g) {
        if (have && Math.hypot(g.camX() - lastCx, g.camZ() - lastCz) > 40) last.clear(); // teleport or dimension change
        have = true;
        lastCx = g.camX();
        lastCz = g.camZ();

        Map<Integer, Target> now = new HashMap<>();
        for (Target t : g.targets()) if (t.kind() == Target.Kind.PLAYER) now.put(t.id(), t);
        for (Target old : last.values()) {
            if (now.containsKey(old.id())) continue;
            double d = Math.hypot(old.x() - g.camX(), old.z() - g.camZ());
            if (d <= vanishRange.get()) spots.add(new Spot(old.name(), old.x(), old.y(), old.z(), old.width(), old.height(), g.nowMs()));
        }
        for (Target t : now.values()) spots.removeIf(s -> s.name().equals(t.name()));
        long keep = (long) (keepMinutes.get() * 60_000);
        spots.removeIf(s -> g.nowMs() - s.atMs() > keep);
        last.clear();
        last.putAll(now);
    }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        track(g);
        for (Spot s : spots) {
            Target box = new Target(0, Target.Kind.OTHER, s.x(), s.y(), s.z(), s.width(), s.height(), s.name(), -1, -1);
            float[] b = OverlayUtil.screenRect(p, box);
            if (b == null) continue;
            r.strokeRoundRect(b[0], b[1], b[2] - b[0], b[3] - b[1], 2, 1.5f, color.get());
            long secs = (g.nowMs() - s.atMs()) / 1000;
            String text = s.name() + "  " + secs / 60 + ":" + String.format("%02d", secs % 60) + " ago";
            r.drawText(text, (b[0] + b[2]) / 2f - r.textWidth(text, 0.85f) / 2f, b[1] - r.lineHeight(0.85f) - 3, color.get(), 0.85f);
        }
    }
}

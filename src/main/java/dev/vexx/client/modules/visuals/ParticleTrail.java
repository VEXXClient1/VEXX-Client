package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.visual.ParticleRequest;
import dev.vexx.client.visual.ParticleSource;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Random;

/** A trail of particles left along the path you move. The colour animates along the trail. Client side only. */
@SuppressWarnings("this-escape")
public final class ParticleTrail extends Module implements ParticleSource, WorldCosmetic {
    private final Setting.Mode style = add(new Setting.Mode("Style", "Look of the trail.", "Ribbon", "Ribbon", "Sparkle", "Footsteps"));
    private final Setting.Color colour = add(new Setting.Color("Colour", "Start colour of the trail.", 0xFFB8B8C0));
    private final Setting.Color colour2 = add(new Setting.Color("Second colour", "The trail animates between the two colours.", 0xFFFFFFFF));
    private final Setting.Num spacing = add(new Setting.Num("Spacing", "Distance between particles, in blocks.", 0.25, 0.1, 1.0, 0.05));
    private final Setting.Num height = add(new Setting.Num("Height", "Height above your feet, in blocks.", 0.9, 0.0, 2.0, 0.1));
    private final Setting.Num size = add(new Setting.Num("Particle size", "Size of each particle.", 0.9, 0.3, 2.0, 0.1));

    private final Setting.Num life = add(new Setting.Num("Ribbon time", "Seconds the Ribbon style stays visible.", 0.9, 0.3, 3.0, 0.1));

    private record Point(double x, double y, double z, long ms) {}

    private final ArrayDeque<Point> ribbon = new ArrayDeque<>();
    /** Ribbon segments drawn in the last frame, for tests. */
    public volatile int lastSegments;

    private final Random rng = new Random(11);
    private double lastX, lastY, lastZ, carry;
    private boolean have;
    private long tick;

    public ParticleTrail() {
        super("particle_trail", "Particle Trail", "Leaves a glowing ribbon, sparkles or footsteps behind you as you move. Client side only.", Restriction.NONE, Category.VISUALS);
    }

    @Override
    public void emit(GameSnapshot g, List<ParticleRequest> out) {
        if (!g.inWorld()) { have = false; return; }
        if (style.get().equals("Ribbon")) { have = false; return; } // the ribbon is real geometry, see emitWorld
        tick++;
        double x = g.playerX(), y = g.playerY(), z = g.playerZ();
        if (!have) { lastX = x; lastY = y; lastZ = z; have = true; carry = 0; return; }
        double dx = x - lastX, dy = y - lastY, dz = z - lastZ, dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > 8) { lastX = x; lastY = y; lastZ = z; carry = 0; return; } // teleport
        if (dist < 0.02) return;
        double step = spacing.get();
        double pos = step - carry;
        int count = 0;
        String s = style.get();
        boolean steps = s.equals("Footsteps");
        double stepGap = steps ? Math.max(step, 0.7) : step;
        for (; pos <= dist && count < 24; pos += stepGap, count++) {
            double f = pos / dist;
            double px = lastX + dx * f, py = lastY + dy * f, pz = lastZ + dz * f;
            double mix = 0.5 + 0.5 * Math.sin((tick - (1 - f)) * 0.12 + pos * 0.8);
            int c = ParticleAura.blend(colour.get(), colour2.get(), mix);
            float sz = size.getFloat();
            switch (s) {
                case "Sparkle" -> out.add(new ParticleRequest(ParticleRequest.Kind.END_ROD, px + (rng.nextDouble() - 0.5) * 0.3, py + height.get() + (rng.nextDouble() - 0.5) * 0.4,
                        pz + (rng.nextDouble() - 0.5) * 0.3, 0, 0.01, 0, c, sz, false));
                case "Footsteps" -> out.add(new ParticleRequest(ParticleRequest.Kind.DUST, px, py + 0.05, pz, 0, 0, 0, c, sz * 1.4f, false));
                default -> { }
            }
        }
        carry = (carry + dist) % stepGap;
        lastX = x; lastY = y; lastZ = z;
    }

    @Override
    public void emitWorld(GameSnapshot g, List<WorldCosmetic.Face> out) {
        lastSegments = 0;
        if (!g.inWorld() || !style.get().equals("Ribbon")) { ribbon.clear(); return; }
        long now = g.nowMs(), keep = (long) (life.get() * 1000);
        double x = g.playerX(), y = g.playerY() + height.get(), z = g.playerZ();
        Point last = ribbon.peekLast();
        if (last != null && Math.abs(last.x - x) + Math.abs(last.y - y) + Math.abs(last.z - z) > 8) { ribbon.clear(); last = null; } // teleport
        if (last == null || Math.hypot(Math.hypot(x - last.x, z - last.z), y - last.y) > 0.08) ribbon.addLast(new Point(x, y, z, now));
        while (!ribbon.isEmpty() && now - ribbon.peekFirst().ms > keep) ribbon.pollFirst();
        if (ribbon.size() < 2) return;

        double half = 0.09 * size.get();
        Point a = null;
        int segments = 0;
        double[] prevSide = null;
        for (Point b : ribbon) {
            if (a != null) {
                double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
                double cx = g.camX() - b.x, cy = g.camY() - b.y, cz = g.camZ() - b.z;
                double sx = dy * cz - dz * cy, sy = dz * cx - dx * cz, sz = dx * cy - dy * cx; // turned to face the camera
                double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
                if (len < 1e-9) { a = b; continue; }
                double[] side = {sx / len, sy / len, sz / len};
                if (prevSide == null) prevSide = side;
                double fa = Math.max(0, 1.0 - (double) (now - a.ms) / keep), fb = Math.max(0, 1.0 - (double) (now - b.ms) / keep);
                int c = ParticleAura.blend(colour.get(), colour2.get(), 0.5 + 0.5 * Math.sin((now - b.ms) * 0.006 - now * 0.004));
                // a wide faint band for the glow and a narrow bright core
                segment(out, a, b, prevSide, side, half * 2.6 * fa, half * 2.6 * fb, c, (int) (55 * fb));
                segment(out, a, b, prevSide, side, half * fa, half * fb, c, (int) (215 * fb));
                prevSide = side;
                segments++;
            }
            a = b;
        }
        lastSegments = segments;
    }

    private static void segment(List<WorldCosmetic.Face> out, Point a, Point b, double[] sa, double[] sb, double wa, double wb, int rgb, int alpha) {
        if (alpha <= 2) return;
        out.add(new WorldCosmetic.Face(new double[][]{
                {a.x + sa[0] * wa, a.y + sa[1] * wa, a.z + sa[2] * wa}, {b.x + sb[0] * wb, b.y + sb[1] * wb, b.z + sb[2] * wb},
                {b.x - sb[0] * wb, b.y - sb[1] * wb, b.z - sb[2] * wb}, {a.x - sa[0] * wa, a.y - sa[1] * wa, a.z - sa[2] * wa}},
                (alpha << 24) | (rgb & 0xFFFFFF)));
    }
}

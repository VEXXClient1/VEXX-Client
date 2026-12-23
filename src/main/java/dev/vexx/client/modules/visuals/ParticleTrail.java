package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.visual.ParticleRequest;
import dev.vexx.client.visual.ParticleSource;
import java.util.List;
import java.util.Random;

/** A trail of particles left along the path you move. The colour animates along the trail. Client side only. */
@SuppressWarnings("this-escape")
public final class ParticleTrail extends Module implements ParticleSource {
    private final Setting.Mode style = add(new Setting.Mode("Style", "Look of the trail.", "Ribbon", "Ribbon", "Sparkle", "Footsteps"));
    private final Setting.Color colour = add(new Setting.Color("Colour", "Start colour of the trail.", 0xFFB8B8C0));
    private final Setting.Color colour2 = add(new Setting.Color("Second colour", "The trail animates between the two colours.", 0xFFFFFFFF));
    private final Setting.Num spacing = add(new Setting.Num("Spacing", "Distance between particles, in blocks.", 0.25, 0.1, 1.0, 0.05));
    private final Setting.Num height = add(new Setting.Num("Height", "Height above your feet, in blocks.", 0.9, 0.0, 2.0, 0.1));
    private final Setting.Num size = add(new Setting.Num("Particle size", "Size of each particle.", 0.9, 0.3, 2.0, 0.1));

    private final Random rng = new Random(11);
    private double lastX, lastY, lastZ, carry;
    private boolean have;
    private long tick;

    public ParticleTrail() {
        super("particle_trail", "Particle Trail", "Leaves an animated trail of particles behind you as you move. Client side only.", Restriction.NONE, Category.VISUALS);
    }

    @Override
    public void emit(GameSnapshot g, List<ParticleRequest> out) {
        if (!g.inWorld()) { have = false; return; }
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
                default -> out.add(new ParticleRequest(ParticleRequest.Kind.DUST, px, py + height.get(), pz, 0, 0, 0, c, sz, false));
            }
        }
        carry = (carry + dist) % stepGap;
        lastX = x; lastY = y; lastZ = z;
    }
}

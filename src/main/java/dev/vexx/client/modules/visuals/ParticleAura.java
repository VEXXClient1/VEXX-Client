package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.visual.ParticleRequest;
import dev.vexx.client.visual.ParticleSource;
import java.util.List;
import java.util.Random;

/** A cosmetic particle aura around you. Real Minecraft particles, client side only: nobody else sees them. */
@SuppressWarnings("this-escape")
public final class ParticleAura extends Module implements ParticleSource {
    private final Setting.Mode style = add(new Setting.Mode("Style", "Shape of the aura.", "Orbit", "Orbit", "Halo", "Helix", "Embers"));
    private final Setting.Color colour = add(new Setting.Color("Colour", "Main colour of the particles.", 0xFFB8B8C0));
    private final Setting.Color colour2 = add(new Setting.Color("Second colour", "Particles blend from the main colour to this one.", 0xFFFFFFFF));
    private final Setting.Num amount = add(new Setting.Num("Amount", "Particles per tick.", 3, 1, 10, 1));
    private final Setting.Num radius = add(new Setting.Num("Radius", "Distance from you, in blocks.", 0.9, 0.4, 2.5, 0.1));
    private final Setting.Num speed = add(new Setting.Num("Speed", "How fast the aura turns.", 1.0, 0.2, 3.0, 0.1));
    private final Setting.Num size = add(new Setting.Num("Particle size", "Size of each particle.", 0.8, 0.3, 2.0, 0.1));

    private final Random rng = new Random(7);
    private long tick;

    public ParticleAura() {
        super("particle_aura", "Particle Aura", "A ring, halo, helix or cloud of particles around you. Client side only.", Restriction.NONE, Category.VISUALS);
    }

    public static int blend(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    @Override
    public void emit(GameSnapshot g, List<ParticleRequest> out) {
        if (!g.inWorld()) return;
        tick++;
        int n = amount.getInt();
        double r = radius.get(), sp = speed.get(), t = tick * 0.12 * sp;
        float sz = size.getFloat();
        String s = style.get();
        for (int i = 0; i < n; i++) {
            double k = (double) i / n;
            double mix = 0.5 + 0.5 * Math.sin(t * 0.5 + k * 6.28);
            int c = blend(colour.get(), colour2.get(), mix);
            switch (s) {
                case "Halo" -> {
                    double a = t * 1.5 + k * 6.2832;
                    out.add(new ParticleRequest(ParticleRequest.Kind.DUST, g.playerX() + Math.cos(a) * r * 0.6, g.playerY() + 2.15, g.playerZ() + Math.sin(a) * r * 0.6, 0, 0, 0, c, sz, false));
                }
                case "Helix" -> {
                    double a = t * 1.2 + (i % 2) * Math.PI + k * 0.7;
                    double h = ((tick * 0.04 * sp + k) % 1.0) * 2.0;
                    out.add(new ParticleRequest(ParticleRequest.Kind.DUST, g.playerX() + Math.cos(a) * r, g.playerY() + h, g.playerZ() + Math.sin(a) * r, 0, 0, 0, c, sz, false));
                }
                case "Embers" -> {
                    double a = rng.nextDouble() * 6.2832, d = r * (0.4 + 0.6 * rng.nextDouble());
                    out.add(new ParticleRequest(ParticleRequest.Kind.END_ROD, g.playerX() + Math.cos(a) * d, g.playerY() + rng.nextDouble() * 1.2, g.playerZ() + Math.sin(a) * d, 0, 0.02 + 0.02 * rng.nextDouble(), 0, c, sz, false));
                }
                default -> { // Orbit
                    double a = t * 1.3 + k * 6.2832;
                    out.add(new ParticleRequest(ParticleRequest.Kind.DUST, g.playerX() + Math.cos(a) * r, g.playerY() + 0.95 + Math.sin(t * 0.9 + k * 6.2832) * 0.45, g.playerZ() + Math.sin(a) * r, 0, 0, 0, c, sz, false));
                }
            }
        }
    }
}

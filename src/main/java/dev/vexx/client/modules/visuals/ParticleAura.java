package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.Scene3D;
import dev.vexx.client.visual.Shapes;
import dev.vexx.client.visual.Tones;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.ArrayList;
import java.util.List;

/** Light moving around you in one of six shapes. A pure function of time, so the menu shows exactly what the world does. */
@SuppressWarnings("this-escape")
public final class ParticleAura extends Module implements WorldCosmetic, Previewable {
    public static final String[] STYLES = {"Orbit", "Halo", "Helix", "Embers", "Constellation", "Vortex"};

    private final Setting.Mode style = add(new Setting.Mode("Style", "Shape of the aura.", "Orbit", STYLES));
    private final Setting.Mode theme = add(new Setting.Mode("Colours", "Colour theme. Custom uses your two colours below.", Tones.CUSTOM, Tones.NAMES));
    private final Setting.Color colour = add(new Setting.Color("Colour", "Main colour.", 0xFFB8B8C0));
    private final Setting.Color colour2 = add(new Setting.Color("Second colour", "Some pieces use this one.", 0xFFFFFFFF));
    private final Setting.Num amount = add(new Setting.Num("Amount", "How many pieces.", 3, 1, 10, 1));
    private final Setting.Num radius = add(new Setting.Num("Radius", "Distance from you, in blocks.", 0.9, 0.4, 2.5, 0.1));
    private final Setting.Num speed = add(new Setting.Num("Speed", "How fast the aura turns.", 1.0, 0.2, 3.0, 0.1));
    private final Setting.Num size = add(new Setting.Num("Particle size", "Size of each piece.", 0.8, 0.3, 2.0, 0.1));
    private final Setting.Num opacity = add(new Setting.Num("Opacity", "How bright the aura is, in percent.", 90, 20, 100, 5));
    private final Setting.Bool firstPerson = add(new Setting.Bool("Show in first person", "Also draw it while you look through your own eyes.", false));

    /** Faces drawn in the last frame, for tests. */
    public volatile int lastFaces;

    public ParticleAura() {
        super("particle_aura", "Particle Aura", "Orbiting sparks, halo, helix, embers, stars or a vortex around you. Right-click to preview.", Restriction.NONE, Category.VISUALS);
        colour.showWhen(() -> theme.get().equals(Tones.CUSTOM));
        colour2.showWhen(() -> theme.get().equals(Tones.CUSTOM));
    }

    public static int blend(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    public String theme() { return theme.get(); }

    public void setTheme(String name) { theme.set(name); }

    private Tones tones() { return Tones.of(theme.get(), colour.get(), colour2.get()); }

    @Override protected void onDisable() { lastFaces = 0; }

    @Override
    public void emitWorld(GameSnapshot g, List<WorldCosmetic.Face> out) {
        lastFaces = 0;
        if (!g.inWorld() || (!g.player().thirdPerson() && !firstPerson.get())) return;
        int before = out.size();
        build(out, style.get(), tones(), g.playerX(), g.playerY(), g.playerZ(), (g.nowMs() % 3_600_000L) / 1000.0,
                new double[]{g.camX(), g.camY(), g.camZ()});
        lastFaces = out.size() - before;
    }

    /** The aura around a player standing at (x, y, z) at a moment in time, seen from {@code eye}. */
    public void build(List<WorldCosmetic.Face> out, String kind, Tones t, double x, double y, double z, double seconds, double[] eye) {
        int n = amount.getInt();
        double r = radius.get(), time = seconds * speed.get(), sz = size.get(), a = opacity.get() / 100.0;
        switch (kind) {
            case "Halo" -> {
                double top = y + 2.2 + 0.04 * Math.sin(time * 2);
                int segments = 36;
                for (int i = 0; i < segments; i++) {
                    double a0 = i * Math.PI * 2 / segments, a1 = (i + 1) * Math.PI * 2 / segments;
                    double[] p0 = {x + Math.cos(a0) * r * 0.45, top, z + Math.sin(a0) * r * 0.45};
                    double[] p1 = {x + Math.cos(a1) * r * 0.45, top, z + Math.sin(a1) * r * 0.45};
                    Shapes.band(out, p0, p1, eye, 0.07 * sz, 0.07 * sz, Shapes.alpha(t.secondary(), 0.3 * a));
                    Shapes.band(out, p0, p1, eye, 0.022 * sz, 0.022 * sz, Shapes.alpha(t.primary(), a));
                }
                for (int i = 0; i < n; i++) {
                    double ang = time * 1.6 + i * Math.PI * 2 / n;
                    Shapes.star(out, new double[]{x + Math.cos(ang) * r * 0.45, top, z + Math.sin(ang) * r * 0.45}, eye, 0.07 * sz, time, t.primary(), t.highlight(), a);
                }
            }
            case "Helix" -> {
                int per = 10 + n * 2;
                for (int strand = 0; strand < 2; strand++) {
                    for (int i = 0; i < per; i++) {
                        double k = ((double) i / per + time * 0.18) % 1.0;
                        double ang = k * Math.PI * 4 + strand * Math.PI;
                        double fade = Math.sin(Math.PI * k);
                        Shapes.glow(out, new double[]{x + Math.cos(ang) * r * 0.75, y + 0.05 + k * 2.1, z + Math.sin(ang) * r * 0.75}, eye,
                                0.05 * sz * (0.5 + 0.5 * fade), strand == 0 ? t.primary() : t.secondary(), t.highlight(), a * fade);
                    }
                }
            }
            case "Embers" -> {
                for (int i = 0; i < n * 9; i++) {
                    double k = (Shapes.noise(i, 1) + time * (0.18 + 0.14 * Shapes.noise(i, 2))) % 1.0;
                    double ang = Shapes.noise(i, 3) * Math.PI * 2 + Math.sin(time + i) * 0.25;
                    double d = r * (0.45 + 0.55 * Shapes.noise(i, 4)) * (1 - 0.3 * k);
                    double[] c = {x + Math.cos(ang) * d, y + k * 2.2, z + Math.sin(ang) * d};
                    double fade = Math.sin(Math.PI * k);
                    Shapes.diamond(out, c, eye, 0.022 * sz, 0.07 * sz * (1 - 0.5 * k), 0, Shapes.alpha(i % 3 == 0 ? t.highlight() : t.primary(), a * fade));
                    Shapes.diamond(out, c, eye, 0.06 * sz, 0.12 * sz, 0, Shapes.alpha(t.secondary(), 0.22 * a * fade));
                }
            }
            case "Constellation" -> {
                int stars = 4 + n;
                double[][] p = new double[stars][];
                for (int i = 0; i < stars; i++) {
                    double ang = time * 0.35 + i * Math.PI * 2 / stars;
                    double h = 0.35 + 1.55 * Shapes.noise(i, 6) + 0.07 * Math.sin(time * 1.4 + i);
                    double d = r * (0.85 + 0.3 * Shapes.noise(i, 7));
                    p[i] = new double[]{x + Math.cos(ang) * d, y + h, z + Math.sin(ang) * d};
                }
                for (int i = 0; i < stars; i++) Shapes.band(out, p[i], p[(i + 1) % stars], eye, 0.006 * sz, 0.006 * sz, Shapes.alpha(t.secondary(), 0.55 * a));
                for (int i = 0; i < stars; i++) {
                    double twinkle = 0.7 + 0.3 * Math.sin(time * 2.6 + i * 1.7);
                    Shapes.star(out, p[i], eye, 0.075 * sz * twinkle, 0, t.primary(), t.highlight(), a);
                }
            }
            case "Vortex" -> {
                int arms = 2 + n / 3, segments = 18;
                for (int arm = 0; arm < arms; arm++) {
                    double[] prev = null;
                    for (int i = 0; i <= segments; i++) {
                        double k = (double) i / segments;
                        double ang = time * 2.4 + arm * Math.PI * 2 / arms + k * 3.4;
                        double d = r * (0.35 + 0.9 * k);
                        double[] p = {x + Math.cos(ang) * d, y + 0.06 + 0.55 * k * k, z + Math.sin(ang) * d};
                        if (prev != null) {
                            double fade = Math.sin(Math.PI * k);
                            Shapes.band(out, prev, p, eye, 0.09 * sz * fade, 0.09 * sz * fade, Shapes.alpha(t.secondary(), 0.3 * a * fade));
                            Shapes.band(out, prev, p, eye, 0.028 * sz * fade, 0.028 * sz * fade, Shapes.alpha(t.primary(), a * fade));
                        }
                        prev = p;
                    }
                }
            }
            default -> { // Orbit: sparks circling on a tilted path, each with a short tail
                int count = 2 + n;
                for (int i = 0; i < count; i++) {
                    double[] prev = null;
                    for (int tail = 6; tail >= 0; tail--) {
                        double ang = time * 1.7 + i * Math.PI * 2 / count - tail * 0.09;
                        double[] p = {x + Math.cos(ang) * r, y + 1.0 + Math.sin(ang * 2 + i * 1.9) * 0.4, z + Math.sin(ang) * r};
                        if (prev != null) Shapes.band(out, prev, p, eye, 0.035 * sz * (1 - (tail + 1) / 7.0), 0.035 * sz * (1 - tail / 7.0),
                                Shapes.alpha(t.secondary(), a * (1 - tail / 7.0)));
                        prev = p;
                    }
                    Shapes.glow(out, prev, eye, 0.055 * sz, t.primary(), t.highlight(), a);
                }
            }
        }
    }

    // ---- previews in the menu ----

    @Override public String previewTitle() { return "Particle aura"; }

    @Override public List<Previewable.Item> previewItems() {
        List<Previewable.Item> items = new ArrayList<>();
        String[] about = {"Sparks with tails circling you.", "A ring of light above your head.", "Two strands climbing around you.",
                "Slow rising embers.", "Linked stars drifting around you.", "Spinning arms of light at your feet."};
        for (int i = 0; i < STYLES.length; i++) items.add(new Previewable.Item("s:" + STYLES[i], STYLES[i], about[i]));
        for (String n : Tones.NAMES) items.add(new Previewable.Item("c:" + n, n, n.equals(Tones.CUSTOM) ? "Your two custom colours." : "The " + n + " theme."));
        return items;
    }

    @Override public String previewSelected() { return "s:" + style.get(); }

    @Override public boolean isSelected(String id) { return id.equals("s:" + style.get()) || id.equals("c:" + theme.get()); }

    @Override public boolean enableOnChoose() { return true; }

    @Override public void previewChoose(String id) {
        if (id.startsWith("s:")) style.set(id.substring(2));
        else if (id.startsWith("c:")) theme.set(id.substring(2));
    }

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        boolean styleCard = item.id().startsWith("s:");
        String kind = styleCard ? item.id().substring(2) : style.get();
        Tones t = styleCard ? tones() : Tones.of(item.id().substring(2), colour.get(), colour2.get());
        Scene3D cam = Scene3D.camera(Scene3D.swing(seconds), 0.3, 1.15, Math.max(2.8, radius.get() * 2.8));
        List<WorldCosmetic.Face> faces = new ArrayList<>();
        build(faces, kind, t, 0, 0, 0, seconds, cam.eye());
        cam.draw(r, x, y, w, h, null, faces);
    }
}

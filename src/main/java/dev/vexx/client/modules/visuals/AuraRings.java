package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.visual.SoftCosmetic;
import dev.vexx.client.visual.SoftQuad;
import dev.vexx.client.visual.Scene3D;
import dev.vexx.client.visual.Tones;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.ArrayList;
import java.util.List;

/** Soft glowing rings around your feet and body, seen in third person. Drawn by the client; only you see them. */
@SuppressWarnings("this-escape")
public final class AuraRings extends Module implements SoftCosmetic, Previewable {
    public final Setting.Mode style = add(new Setting.Mode("Style", "Shape of the aura.", "Ground", "Ground", "Orbit", "Pulse"));
    public final Setting.Mode theme = add(new Setting.Mode("Colours", "Colour theme. Custom uses the colour below.", Tones.CUSTOM, Tones.NAMES));
    public final Setting.Color colour = add(new Setting.Color("Colour", "Colour of the light.", 0xFFD8DCE6));
    public final Setting.Num opacity = add(new Setting.Num("Opacity", "How bright the rings are, in percent.", 70, 10, 100, 5));
    public final Setting.Num radius = add(new Setting.Num("Radius", "Distance from you, in blocks.", 0.8, 0.4, 2.0, 0.1));
    public final Setting.Num speed = add(new Setting.Num("Speed", "How fast it moves.", 1.0, 0.2, 3.0, 0.1));

    private static final int SEGMENTS = 48;

    public AuraRings() {
        super("aura_rings", "Aura Rings", "Smooth rings of light around you. Visible to you in third person. Right-click to preview.", Restriction.NONE, Category.VISUALS);
        colour.showWhen(() -> theme.get().equals(Tones.CUSTOM));
    }

    /** The rings around a player standing at (x, y, z) at a moment in time. */
    public List<SoftQuad> rings(String kind, double x, double y, double z, double seconds) {
        List<SoftQuad> out = new ArrayList<>();
        double t = seconds * speed.get(), r = radius.get();
        float a = opacity.getFloat() / 100f;
        switch (kind) {
            case "Orbit" -> {
                for (int i = 0; i < 2; i++) {
                    double h = 0.95 + 0.55 * Math.sin(t * 1.1 + i * Math.PI);
                    ring(out, x, y + h, z, r * 0.85, 0.07, t * 2.0 + i * Math.PI, a, true);
                }
            }
            case "Pulse" -> {
                for (int i = 0; i < 3; i++) {
                    double k = (t * 0.6 + i / 3.0) % 1.0;
                    ring(out, x, y + 0.03, z, r * (0.3 + 1.1 * k), 0.16, 0, a * (float) Math.sin(Math.PI * k), false);
                }
            }
            default -> {
                float breath = 0.8f + 0.2f * (float) Math.sin(t * 2.0);
                ring(out, x, y + 0.03, z, r, 0.22, 0, a * breath, false);
                ring(out, x, y + 0.035, z, r * 1.2, 0.06, t * 1.4, a, true);
            }
        }
        return out;
    }

    /** A flat ring that fades at both edges. With a tail it also fades around the circle, like a comet. */
    private void ring(List<SoftQuad> out, double x, double y, double z, double r, double width, double turn, float alpha, boolean tail) {
        int rgb = Tones.of(theme.get(), colour.get(), colour.get()).primary() & 0xFFFFFF;
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = turn + i * Math.PI * 2 / SEGMENTS, a1 = turn + (i + 1) * Math.PI * 2 / SEGMENTS;
            int c0 = argb(alpha * (tail ? (float) i / SEGMENTS : 1f), rgb), c1 = argb(alpha * (tail ? (float) (i + 1) / SEGMENTS : 1f), rgb);
            for (int side = -1; side <= 1; side += 2) {
                double edge = r + side * width;
                out.add(new SoftQuad(new double[][]{
                        {x + Math.cos(a0) * r, y, z + Math.sin(a0) * r}, {x + Math.cos(a1) * r, y, z + Math.sin(a1) * r},
                        {x + Math.cos(a1) * edge, y, z + Math.sin(a1) * edge}, {x + Math.cos(a0) * edge, y, z + Math.sin(a0) * edge}},
                        new int[]{c0, c1, rgb, rgb}));
            }
        }
    }

    private static int argb(float a, int rgb) { return (Math.round(Math.max(0f, Math.min(1f, a)) * 255f) << 24) | rgb; }

    @Override public void emitSoft(GameSnapshot g, List<SoftQuad> out) {
        if (!g.inWorld() || !g.player().thirdPerson()) return;
        out.addAll(rings(style.get(), g.playerX(), g.playerY(), g.playerZ(), (g.nowMs() % 3_600_000L) / 1000.0));
    }

    @Override public String previewTitle() { return "Aura ring styles"; }

    @Override public List<Previewable.Item> previewItems() {
        return List.of(new Previewable.Item("Ground", "Ground", "A breathing circle of light with a comet edge."),
                new Previewable.Item("Orbit", "Orbit", "Two thin rings that glide up and down your body."),
                new Previewable.Item("Pulse", "Pulse", "Ripples that spread out from your feet."));
    }

    @Override public String previewSelected() { return style.get(); }

    @Override public boolean enableOnChoose() { return true; }

    @Override public void previewChoose(String id) { style.set(id); }

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        List<WorldCosmetic.Face> faces = new ArrayList<>();
        // a menu quad has one colour, so each soft face uses the average of its corners
        for (SoftQuad q : rings(item.id(), 0, 0, 0, seconds)) {
            int alpha = 0;
            for (int c : q.argb()) alpha += ColorUtil.a(c);
            faces.add(new WorldCosmetic.Face(q.v(), ColorUtil.withAlpha(q.argb()[0], alpha / 4)));
        }
        Scene3D.camera(Scene3D.swing(seconds), 0.42, 0.9, Math.max(2.6, radius.get() * 3.2)).draw(r, x, y, w, h, null, faces);
    }
}

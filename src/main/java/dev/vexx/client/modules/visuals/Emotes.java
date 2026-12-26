package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.EmotePose;
import java.util.ArrayList;
import java.util.List;

/**
 * Poses your own character with an emote, seen in third person. Only your screen shows it: nothing is sent to the
 * server. The pose eases in and out, and can stand down while you walk.
 */
@SuppressWarnings("this-escape")
public final class Emotes extends Module implements Previewable {
    public final Setting.Mode emote = add(new Setting.Mode("Emote", "Which emote to play. Right-click the module for moving pictures.", "Wave", EmotePose.NAMES));
    public final Setting.Num speed = add(new Setting.Num("Speed", "How fast the emote moves.", 1.0, 0.4, 2.5, 0.1));
    public final Setting.Bool stopWhenMoving = add(new Setting.Bool("Stop when moving", "Lowers your arms while you walk or run.", true));

    private float weight;
    private long lastMs;

    public Emotes() {
        super("emotes", "Emotes", "Wave, salute, cheer, clap or dab. Visible to you in third person. Set a keybind to toggle it.", Restriction.NONE, Category.VISUALS);
    }

    /**
     * How strongly to apply the emote right now, 0 to 1. Call once per drawn frame; it moves toward 1 while the
     * emote should play and back to 0 otherwise, at the same speed at any frame rate.
     */
    public float weight(long nowMs, boolean moving) {
        float target = isEnabled() && !(moving && stopWhenMoving.get()) ? 1f : 0f;
        double dt = lastMs == 0 ? 0 : Math.max(0, Math.min(0.25, (nowMs - lastMs) / 1000.0));
        lastMs = nowMs;
        // lowering to walk is quicker than raising, so the arms are out of the way when you set off
        weight += (target - weight) * (float) (1 - Math.exp(-(target < weight ? 16 : 9) * dt));
        if (Math.abs(target - weight) < 0.002f) weight = target;
        return weight;
    }

    /** How much of the emote was applied on the last drawn frame, for tests. */
    public float currentWeight() { return weight; }

    public EmotePose pose(long nowMs) {
        return EmotePose.at(emote.get(), (nowMs % 3_600_000L) / 1000.0 * speed.get());
    }

    @Override public String previewTitle() { return "Emotes"; }

    @Override public List<Previewable.Item> previewItems() {
        List<Previewable.Item> out = new ArrayList<>();
        for (String n : EmotePose.NAMES) out.add(new Previewable.Item(n, n, "The " + n.toLowerCase() + " emote."));
        return out;
    }

    @Override public String previewSelected() { return emote.get(); }

    @Override public void previewChoose(String id) { emote.set(id); }

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        r.fillGradientV(x, y, w, h, 0xFF17181C, 0xFF08080A);
        EmotePose p = EmotePose.at(item.id(), seconds * speed.get());
        float u = h / 36f, cx = x + w / 2f, hip = y + h - 13 * u, shoulder = hip - 11 * u;
        float t = Math.max(2f, 2.6f * u);
        r.drawLine(cx - 2 * u, hip, cx - 2 * u, hip + 11 * u, t, 0xFF55565E);
        r.drawLine(cx + 2 * u, hip, cx + 2 * u, hip + 11 * u, t, 0xFF55565E);
        r.fillRoundRect(cx - 4 * u, shoulder - u, 8 * u, 12 * u, u, 0xFF8A8C96);
        r.fillRoundRect(cx - 3.5f * u + p.headRoll() * 4 * u, shoulder - 9 * u + p.headPitch() * 2 * u, 7 * u, 7 * u, u, 0xFFD8DAE0);
        arm(r, cx - 5 * u, shoulder, p.rightPitch(), p.rightYaw(), p.rightRoll(), u, t);
        arm(r, cx + 5 * u, shoulder, p.leftPitch(), p.leftYaw(), p.leftRoll(), u, t);
    }

    /** A front view of one arm: the player faces the viewer, so their right arm is on the left of the picture. */
    private static void arm(Renderer r, float sx, float sy, float pitch, float yaw, float roll, float u, float t) {
        double len = 10 * u;
        // hanging straight down, then swung forward (pitch), turned (yaw) and lifted sideways (roll)
        double ax = 0, ay = Math.cos(pitch), az = -Math.sin(pitch);
        double bx = ax * Math.cos(yaw) - az * Math.sin(yaw);
        double cx = bx * Math.cos(roll) - ay * Math.sin(roll), cy = bx * Math.sin(roll) + ay * Math.cos(roll);
        r.drawLine(sx, sy, (float) (sx + cx * len), (float) (sy + cy * len), t, 0xFFB8BAC4);
    }
}

package dev.vexx.client.hud;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.util.ColorUtil;
import java.util.List;

/**
 * A movable on-screen element. Position is stored as a percentage of the free screen space, so an element
 * can never be pushed off-screen and keeps its place when the window size changes.
 */
// add() only stores the setting in a list, so letting `this` reach it during construction is safe.
@SuppressWarnings("this-escape")
public abstract class HudModule extends Module {
    public record Line(String label, String value) {}

    public final Setting.Num posX;
    public final Setting.Num posY;
    public final Setting.Num scale = add(new Setting.Num("Scale", "Size of this element.", 1.0, 0.6, 2.0, 0.05));
    public final Setting.Bool background = add(new Setting.Bool("Background", "Draw a panel behind the text.", true));
    public final Setting.Color accent = add(new Setting.Color("Colour", "Colour of the values and the outline.", 0xFFB8B8C0));

    protected boolean showLogo;
    private float bx, by, bw, bh;
    private float appear = 0.35f;
    private long lastDrawMs;

    protected HudModule(String id, String name, String description, double defaultX, double defaultY, Category... alsoListedIn) {
        this(id, name, description, Restriction.NONE, defaultX, defaultY, alsoListedIn);
    }

    protected HudModule(String id, String name, String description, Restriction restriction, double defaultX, double defaultY, Category... alsoListedIn) {
        super(id, name, description, restriction, Category.HUD, alsoListedIn);
        posX = add(new Setting.Num("Position X", "Horizontal position, in percent of the screen.", defaultX, 0, 100, 0.5));
        posY = add(new Setting.Num("Position Y", "Vertical position, in percent of the screen.", defaultY, 0, 100, 0.5));
    }

    protected abstract List<Line> lines(GameSnapshot game);

    private volatile List<Line> shown = List.of();
    /** What this element showed the last time it was drawn (the real lines, not the editor preview). For tests. */
    public List<Line> shownLines() { return shown; }

    /** What the HUD editor shows when the element has nothing to display right now. */
    protected List<Line> previewLines() { return List.of(new Line(name, "")); }

    /** Lets a subclass that draws itself (Keystrokes) report where it ended up. */
    protected final void setBounds(float x, float y, float w, float h) {
        bx = x;
        by = y;
        bw = w;
        bh = h;
    }

    public void render(Renderer r, GameSnapshot game, int screenW, int screenH) { render(r, game, screenW, screenH, false); }

    public void render(Renderer r, GameSnapshot game, int screenW, int screenH, boolean editing) {
        List<Line> lines = lines(game);
        shown = lines;
        if (lines.isEmpty()) {
            if (!editing) {
                bw = 0;
                bh = 0;
                return;
            }
            lines = previewLines();
        }
        float s = effectiveScale(screenW);
        float lh = r.lineHeight(0.9f * s), pad = 6f * s;
        boolean icon = !showLogo && HudIcons.has(id);
        float logo = showLogo ? 16f * s + 4f * s : icon ? 9f * s + 5f * s : 0f;
        float textW = 0;
        for (Line l : lines) {
            float w = r.textWidth(l.label(), 0.9f * s) + (l.value().isEmpty() ? 0 : r.textWidth(" ", 0.9f * s) * 1.5f + r.textWidth(l.value(), 0.9f * s));
            textW = Math.max(textW, w);
        }
        bw = pad * 2 + logo + textW;
        bh = pad * 2 + lines.size() * lh + Math.max(0, lines.size() - 1) * 2f * s;
        bx = posX.getFloat() / 100f * Math.max(0, screenW - bw);
        by = posY.getFloat() / 100f * Math.max(0, screenH - bh);

        // fade and slide in when the element (re)appears, at the same speed at any frame rate
        long now = game.nowMs();
        if (lastDrawMs == 0 || now - lastDrawMs > 250) appear = 0.35f;
        else appear += (1f - appear) * (1f - (float) Math.exp(-12f * Math.max(0, now - lastDrawMs) / 1000f));
        lastDrawMs = now;
        float a = editing ? 1f : appear;
        float slide = (1f - a) * 6f * s * (posX.getFloat() < 50f ? -1f : 1f);
        float dx = bx + slide;

        if (background.get()) {
            r.fillRoundRect(dx + s, by + 1.5f * s, bw, bh, 5 * s, ColorUtil.mulAlpha(0x50000000, a)); // soft shadow
            r.fillRoundRect(dx, by, bw, bh, 5 * s, ColorUtil.mulAlpha(0xC80B0B0D, a));
            r.strokeRoundRect(dx, by, bw, bh, 5 * s, 1f, ColorUtil.mulAlpha(ColorUtil.withAlpha(accent.get(), 70), a));
            r.fillRoundRect(dx + 2f * s, by + 4f * s, 1.5f * s, bh - 8f * s, s, ColorUtil.mulAlpha(ColorUtil.withAlpha(accent.get(), 210), a));
        }
        if (showLogo) r.drawImage("mark", dx + pad, by + (bh - 16f * s) / 2f, 16f * s, 16f * s, a);
        if (icon) HudIcons.draw(r, id, dx + pad, by + (bh - 9f * s) / 2f, 9f * s, ColorUtil.mulAlpha(ColorUtil.withAlpha(accent.get(), 220), a));
        float y = by + pad;
        for (Line l : lines) {
            float x = dx + pad + logo;
            if (l.value().isEmpty()) {
                r.drawText(l.label(), x, y, ColorUtil.mulAlpha(0xFFEDEDEF, a), 0.9f * s);
            } else {
                r.drawText(l.label(), x, y, ColorUtil.mulAlpha(0xFF8C8C94, a), 0.9f * s);
                r.drawText(l.value(), x + r.textWidth(l.label(), 0.9f * s) + r.textWidth(" ", 0.9f * s) * 1.5f, y, ColorUtil.mulAlpha(accent.get(), a), 0.9f * s);
            }
            y += lh + 2f * s;
        }
    }

    /**
     * The element's own scale, shrunk on small GUI sizes. Minecraft's GUI scale can leave a 1080p screen only 480 units wide, where
     * full-size elements at percentage positions would pile on top of each other.
     */
    protected final float effectiveScale(int screenW) { return scale.getFloat() * Math.min(1f, screenW / 700f); }

    /** Bounds from the last render: {x, y, w, h}. */
    public float[] bounds() { return new float[]{bx, by, bw, bh}; }

    public boolean contains(float x, float y) {
        return bw > 0 && x >= bx && x <= bx + bw && y >= by && y <= by + bh;
    }
}

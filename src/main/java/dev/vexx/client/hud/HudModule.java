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
        float logo = showLogo ? 16f * s + 4f * s : 0f;
        float textW = 0;
        for (Line l : lines) {
            float w = r.textWidth(l.label(), 0.9f * s) + (l.value().isEmpty() ? 0 : r.textWidth(" ", 0.9f * s) * 1.5f + r.textWidth(l.value(), 0.9f * s));
            textW = Math.max(textW, w);
        }
        bw = pad * 2 + logo + textW;
        bh = pad * 2 + lines.size() * lh + Math.max(0, lines.size() - 1) * 2f * s;
        bx = posX.getFloat() / 100f * Math.max(0, screenW - bw);
        by = posY.getFloat() / 100f * Math.max(0, screenH - bh);

        if (background.get()) {
            r.fillRoundRect(bx, by, bw, bh, 5 * s, 0xC00D0D11);
            r.strokeRoundRect(bx, by, bw, bh, 5 * s, 1f, ColorUtil.withAlpha(accent.get(), 170));
        }
        if (showLogo) r.drawImage("mark", bx + pad, by + (bh - 16f * s) / 2f, 16f * s, 16f * s, 1f);
        float y = by + pad;
        for (Line l : lines) {
            float x = bx + pad + logo;
            if (l.value().isEmpty()) {
                r.drawText(l.label(), x, y, 0xFFEDEBF5, 0.9f * s);
            } else {
                r.drawText(l.label(), x, y, 0xFF8E8A9C, 0.9f * s);
                r.drawText(l.value(), x + r.textWidth(l.label(), 0.9f * s) + r.textWidth(" ", 0.9f * s) * 1.5f, y, accent.get(), 0.9f * s);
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

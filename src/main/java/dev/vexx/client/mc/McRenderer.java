package dev.vexx.client.mc;

// NOT COMPILED here. Names and descriptors were checked against the Yarn 1.21.11 mappings (tools/yarn_check.py, tools/mixin_check.py).

import dev.vexx.client.gui.LineSpans;
import dev.vexx.client.mixin.DrawContextAccessor;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.gui.RoundRectSpans;
import dev.vexx.client.util.ColorUtil;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;

/** Draws the Vexx GUI, HUD and overlays with Minecraft's DrawContext. */
public final class McRenderer implements Renderer {
    /** Vexx's "1.0" text size, relative to Minecraft's 9px font. */
    private static final float FONT = 1.15f;
    private static final Identifier LOGO = Identifier.of("vexxclient", "textures/gui/logo.png");
    private static final Identifier MARK = Identifier.of("vexxclient", "textures/gui/mark.png");
    private static final int LOGO_SIZE = 512;

    private final DrawContext ctx;
    private final TextRenderer text;

    public McRenderer(DrawContext ctx) {
        this.ctx = ctx;
        this.text = MinecraftClient.getInstance().textRenderer;
    }

    /**
     * Fills cached spans moved to (ox, oy) as one GUI element. One ctx.fill per span made every rounded panel,
     * shadow and line into dozens of elements, which is what dominated the cost of a menu frame.
     */
    private void spans(List<int[]> spans, int ox, int oy, int color) {
        int n = spans.size();
        if (n == 0) return;
        float[] xy = new float[n * 8];
        int[] colors = new int[n];
        for (int i = 0; i < n; i++) {
            int[] s = spans.get(i);
            rect(xy, i, ox + s[0], oy + s[1], ox + s[2], oy + s[3]);
            colors[i] = color;
        }
        submit(xy, colors, n);
    }

    private static void rect(float[] xy, int i, float x1, float y1, float x2, float y2) {
        int k = i * 8;
        xy[k] = x1; xy[k + 1] = y1;
        xy[k + 2] = x1; xy[k + 3] = y2;
        xy[k + 4] = x2; xy[k + 5] = y2;
        xy[k + 6] = x2; xy[k + 7] = y1;
    }

    @Override public void fillRoundRect(float x, float y, float w, float h, float radius, int color) {
        if (ColorUtil.a(color) == 0) return;
        int iw = Math.round(w), ih = Math.round(h);
        spans(RoundRectSpans.fillRelative(iw, ih, radius), Math.round(x), Math.round(y), color);
    }

    @Override public void strokeRoundRect(float x, float y, float w, float h, float radius, float thickness, int color) {
        if (ColorUtil.a(color) == 0) return;
        int iw = Math.round(w), ih = Math.round(h);
        spans(RoundRectSpans.strokeRelative(iw, ih, radius, thickness), Math.round(x), Math.round(y), color);
    }

    @Override public void drawLine(float x1, float y1, float x2, float y2, float thickness, int color) {
        if (ColorUtil.a(color) == 0) return;
        // Clipped to the screen and merged into runs: a tracer costs a few draw calls instead of one per pixel.
        spans(LineSpans.spans(x1, y1, x2, y2, thickness, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight()), 0, 0, color);
    }

    @Override public void fillGradientH(float x, float y, float w, float h, int left, int right) {
        int slices = Math.max(1, Math.min(64, Math.round(w)));
        float[] xy = new float[slices * 8];
        int[] colors = new int[slices];
        int n = 0;
        for (int i = 0; i < slices; i++) {
            int x1 = Math.round(x + w * i / slices), x2 = Math.round(x + w * (i + 1) / slices);
            if (x2 <= x1) continue;
            rect(xy, n, x1, Math.round(y), x2, Math.round(y + h));
            colors[n++] = ColorUtil.lerp(left, right, (i + 0.5f) / slices);
        }
        submit(xy, colors, n);
    }

    @Override public void fillGradientV(float x, float y, float w, float h, int top, int bottom) {
        ctx.fillGradient(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), top, bottom);
    }

    @Override public void drawText(String s, float x, float y, int color, float scale) {
        // Minecraft treats a text colour with alpha below 4 as fully opaque, so a fade would flash at its ends.
        if (ColorUtil.a(color) < 4 || s.isEmpty()) return;
        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(scale * FONT, scale * FONT);
        ctx.drawText(text, s, 0, 0, color, false);
        m.popMatrix();
    }

    @Override public float textWidth(String s, float scale) { return text.getWidth(s) * scale * FONT; }

    @Override public float lineHeight(float scale) { return 9f * scale * FONT; }

    @Override public void drawImage(String id, float x, float y, float w, float h, float alpha) {
        Identifier tex = "logo".equals(id) ? LOGO : "mark".equals(id) ? MARK : null;
        if (tex == null || alpha <= 0f) return;
        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(w / LOGO_SIZE, h / LOGO_SIZE);
        int tint = ColorUtil.argb(Math.round(255 * ColorUtil.clamp01(alpha)), 255, 255, 255);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0f, 0f, LOGO_SIZE, LOGO_SIZE, LOGO_SIZE, LOGO_SIZE, tint);
        m.popMatrix();
    }

    /** Quad batches made since start, for the in-game tests. */
    public static volatile long quadBatches;
    /** The clips in force, mirrored here because batched elements carry their own scissor rectangle. */
    private final java.util.ArrayList<ScreenRect> clips = new java.util.ArrayList<>();

    @Override public void fillQuad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, int color) {
        fillQuads(new float[]{x1, y1, x2, y2, x3, y3, x4, y4}, new int[]{color}, 1);
    }

    @Override public void fillQuads(float[] xy, int[] colors, int count) {
        if (count <= 0) return;
        quadBatches++;
        submit(xy, colors, count);
    }

    /** Adds the quads to the GUI as a single element, clipped like everything else. */
    private void submit(float[] xy, int[] colors, int count) {
        if (count <= 0) return;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < count * 8; i += 2) {
            minX = Math.min(minX, xy[i]);
            maxX = Math.max(maxX, xy[i]);
            minY = Math.min(minY, xy[i + 1]);
            maxY = Math.max(maxY, xy[i + 1]);
        }
        Matrix3x2f pose = new Matrix3x2f(ctx.getMatrices());
        ScreenRect area = new ScreenRect((int) Math.floor(minX), (int) Math.floor(minY),
                (int) Math.ceil(maxX - minX) + 1, (int) Math.ceil(maxY - minY) + 1).transformEachVertex(pose);
        ScreenRect clip = clips.isEmpty() ? null : clips.get(clips.size() - 1);
        if (clip != null) {
            area = clip.intersection(area);
            if (area == null) return;
        }
        ((DrawContextAccessor) ctx).vexx$state().addSimpleElement(new QuadBatch(pose, xy, colors, count, clip, area));
    }

    @Override public void pushClip(float x, float y, float w, float h) {
        int x1 = Math.round(x), y1 = Math.round(y), x2 = Math.round(x + w), y2 = Math.round(y + h);
        ctx.enableScissor(x1, y1, x2, y2);
        ScreenRect next = new ScreenRect(x1, y1, x2 - x1, y2 - y1).transformEachVertex(ctx.getMatrices());
        if (!clips.isEmpty()) {
            ScreenRect both = clips.get(clips.size() - 1).intersection(next);
            next = both != null ? both : ScreenRect.empty();
        }
        clips.add(next);
    }

    @Override public void popClip() {
        ctx.disableScissor();
        if (!clips.isEmpty()) clips.remove(clips.size() - 1);
    }
}

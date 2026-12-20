package dev.vexx.client.mc;

// NOT COMPILED here. Names and descriptors were checked against the Yarn 1.21.11 mappings (tools/yarn_check.py, tools/mixin_check.py).

import dev.vexx.client.gui.LineSpans;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.gui.RoundRectSpans;
import dev.vexx.client.util.ColorUtil;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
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

    /** Fills cached spans moved to (ox, oy). The span lists are shared, so nothing is allocated per call. */
    private void spans(List<int[]> spans, int ox, int oy, int color) {
        for (int[] s : spans) ctx.fill(ox + s[0], oy + s[1], ox + s[2], oy + s[3], color);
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
        for (int[] s : LineSpans.spans(x1, y1, x2, y2, thickness, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight())) {
            ctx.fill(s[0], s[1], s[2], s[3], color);
        }
    }

    @Override public void fillGradientH(float x, float y, float w, float h, int left, int right) {
        int slices = Math.max(1, Math.min(64, Math.round(w)));
        for (int i = 0; i < slices; i++) {
            int x1 = Math.round(x + w * i / slices), x2 = Math.round(x + w * (i + 1) / slices);
            if (x2 > x1) ctx.fill(x1, Math.round(y), x2, Math.round(y + h), ColorUtil.lerp(left, right, (i + 0.5f) / slices));
        }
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

    @Override public void pushClip(float x, float y, float w, float h) {
        ctx.enableScissor(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h));
    }

    @Override public void popClip() { ctx.disableScissor(); }
}

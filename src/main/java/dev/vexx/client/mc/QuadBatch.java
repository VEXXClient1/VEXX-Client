package dev.vexx.client.mc;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.TextureSetup;
import org.joml.Matrix3x2f;

/**
 * Many coloured quads submitted to the GUI as a single element. The comp_ method names are the ones these interface
 * methods have in Minecraft 1.21.11, where Yarn gives them no name of their own.
 */
record QuadBatch(Matrix3x2f pose, float[] xy, int[] colors, int count, ScreenRect scissor, ScreenRect area) implements SimpleGuiElementRenderState {
    @Override public void setupVertices(VertexConsumer out) {
        for (int i = 0; i < count; i++) {
            int k = i * 8;
            double twiceArea = 0;
            for (int v = 0; v < 4; v++) {
                int n = (v + 1) % 4;
                twiceArea += (double) xy[k + v * 2] * xy[k + n * 2 + 1] - (double) xy[k + n * 2] * xy[k + v * 2 + 1];
            }
            // the GUI pipeline only draws one winding, the one vanilla's own rectangles use
            for (int step = 0; step < 4; step++) {
                int v = twiceArea <= 0 ? step : 3 - step;
                out.vertex(pose, xy[k + v * 2], xy[k + v * 2 + 1]).color(colors[i]);
            }
        }
    }

    @Override public RenderPipeline comp_4055() { return RenderPipelines.GUI; }
    @Override public TextureSetup comp_4056() { return TextureSetup.empty(); }
    @Override public ScreenRect comp_4069() { return scissor; }
    @Override public ScreenRect comp_4274() { return area; }
}

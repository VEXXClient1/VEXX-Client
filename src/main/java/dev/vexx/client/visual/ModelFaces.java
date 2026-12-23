package dev.vexx.client.visual;

import dev.vexx.client.models.ModelDraw;
import java.util.List;

/** Turns box models into world faces. */
public final class ModelFaces {
    private ModelFaces() {}

    public static void add(List<WorldCosmetic.Face> out, List<ModelDraw.Quad> quads, float alpha) {
        int a = (int) (Math.max(0f, Math.min(1f, alpha)) * 255) << 24;
        for (ModelDraw.Quad q : quads) out.add(new WorldCosmetic.Face(q.world(), a | (ModelDraw.shade(q.color(), q.shade()) & 0xFFFFFF)));
    }

    /** A view that only knows where the eye is, which is all face culling needs. */
    public static ModelDraw.View eye(double x, double y, double z) {
        return new ModelDraw.View() {
            @Override public float[] project(double a, double b, double c) { return null; }
            @Override public double[] eye() { return new double[]{x, y, z}; }
        };
    }
}

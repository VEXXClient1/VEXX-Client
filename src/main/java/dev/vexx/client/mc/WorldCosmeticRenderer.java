package dev.vexx.client.mc;

import dev.vexx.client.core.Module;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.modules.ModuleRegistry;
import dev.vexx.client.modules.visuals.SkyAtmosphere;
import dev.vexx.client.util.Profiler;
import dev.vexx.client.visual.SoftCosmetic;
import dev.vexx.client.visual.SoftQuad;
import dev.vexx.client.visual.BulkCosmetic;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Draws the world cosmetics (wings, cape, afterimages, ribbon trail) with depth testing. */
public final class WorldCosmeticRenderer {
    /** Faces handed to the game since start, and in the last frame. For the in-game tests. */
    public static volatile long facesTotal;
    public static volatile int facesLastFrame;

    /** When set, the faces of each frame are kept in {@link #lastFrame}. For the in-game tests. */
    public static volatile boolean record;
    public static volatile List<WorldCosmetic.Face> lastFrame = List.of();

    private static final List<WorldCosmetic.Face> FACES = new ArrayList<>();
    private static final List<SoftQuad> SOFT = new ArrayList<>();
    /** Sky faces and soft cosmetic faces drawn in the last frame. For the in-game tests. */
    public static volatile int skyFacesLastFrame, softFacesLastFrame;

    private WorldCosmeticRenderer() {}

    /** The sky dome follows the camera and sits beyond the loaded terrain, so hills and buildings hide it. */
    private static void renderSky(MinecraftClient mc, WorldRenderContext context, ModuleRegistry registry) {
        SkyAtmosphere sky = registry.atmosphere;
        if (!sky.isEnabled() || !VexxClient.isOverworld(mc.world)) { skyFacesLastFrame = 0; return; }
        long ticks = registry.timeChanger.apply(mc.world.getTimeOfDay());
        List<SoftQuad> dome = sky.dome(ticks, System.currentTimeMillis());
        skyFacesLastFrame = dome.size();
        double radius = Math.max(128, mc.options.getViewDistance().getValue() * 16 * 2.5);
        draw(context, dome, 0, 0, 0, radius);
    }

    private static void draw(WorldRenderContext context, List<SoftQuad> quads, double ox, double oy, double oz, double scale) {
        Matrix4f matrix = context.matrices().peek().getPositionMatrix();
        VertexConsumer out = context.consumers().getBuffer(RenderLayers.debugQuads());
        for (SoftQuad q : quads) {
            for (int i = 0; i < 4; i++) {
                double[] v = q.v()[i];
                out.vertex(matrix, (float) (v[0] * scale - ox), (float) (v[1] * scale - oy), (float) (v[2] * scale - oz)).color(q.argb()[i]);
            }
        }
    }

    static void render(WorldRenderContext context, ModuleRegistry registry) {
        long sp = Profiler.begin(), sa = sp != 0L ? Profiler.beginAlloc() : 0L;
        try { renderAll(context, registry); } finally { Profiler.end("world cosmetics, per frame", sp, sa); }
    }

    private static void drawBulk(MinecraftClient mc, WorldRenderContext context, BulkCosmetic c, GameSnapshot g) {
        Vec3d cam = context.worldState().cameraRenderState.pos;
        Matrix4f matrix = context.matrices().peek().getPositionMatrix();
        // the camera's own direction, which in third person is not the player's
        var camera = mc.gameRenderer.getCamera();
        BulkCosmetic.View view = BulkCosmetic.View.of(camera.getYaw(), camera.getPitch(), mc.options.getFov().getValue() * 1.25,
                (double) mc.getWindow().getFramebufferWidth() / Math.max(1, mc.getWindow().getFramebufferHeight()));
        VertexConsumer[] out = new VertexConsumer[1];
        // the game measures from the camera position used for this frame, not the snapshot's
        c.emitBulk(g.withCamera(cam.x, cam.y, cam.z), view, (xyz, at, dx, dy, dz, argb) -> {
            if (out[0] == null) out[0] = context.consumers().getBuffer(RenderLayers.debugQuads());
            for (int i = at; i < at + 12; i += 3) out[0].vertex(matrix, xyz[i] + dx, xyz[i + 1] + dy, xyz[i + 2] + dz).color(argb);
        });
    }

    /** The textured Fake Base has its own buffers on the graphics card; they are freed when it is not shown. */
    private static void drawTextured(MinecraftClient mc, WorldRenderContext context, ModuleRegistry registry) {
        var view = registry.fakeBase.texturedView();
        if (view == null) {
            TexturedBase.release();
            return;
        }
        long t = Profiler.begin(), a = t != 0L ? Profiler.beginAlloc() : 0L;
        try {
            TexturedBase.render(mc, registry.fakeBase, view, context.matrices().peek().getPositionMatrix(),
                    context.worldState().cameraRenderState.pos);
        } finally {
            Profiler.end("fake base, textured", t, a);
        }
        registry.fakeBase.lastFaces = TexturedBase.quadsDrawn;
    }

    private static void renderAll(WorldRenderContext context, ModuleRegistry registry) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;
        GameSnapshot g = null;
        FACES.clear();
        SOFT.clear();
        renderSky(mc, context, registry);
        for (Module m : registry.manager.all()) {
            if (!(m instanceof WorldCosmetic c) || !(m.isEnabled() || c.lingering())) continue;
            if (g == null) g = McGameView.snapshot(mc, mc.getRenderTickCounter().getTickProgress(false), false, false);
            if (m.isActive(g) || !m.isEnabled()) c.emitWorld(g, FACES);
        }
        for (Module m : registry.manager.all()) {
            if (!(m instanceof SoftCosmetic c) || !m.isEnabled()) continue;
            if (g == null) g = McGameView.snapshot(mc, mc.getRenderTickCounter().getTickProgress(false), false, false);
            if (m.isActive(g)) c.emitSoft(g, SOFT);
        }
        softFacesLastFrame = SOFT.size();
        if (!SOFT.isEmpty()) {
            Vec3d eye = context.worldState().cameraRenderState.pos;
            draw(context, SOFT, eye.x, eye.y, eye.z, 1.0);
        }
        facesLastFrame = FACES.size();
        if (record) lastFrame = List.copyOf(FACES);
        for (Module m : registry.manager.all()) {
            if (!(m instanceof BulkCosmetic c) || !m.isEnabled()) continue;
            if (g == null) g = McGameView.snapshot(mc, mc.getRenderTickCounter().getTickProgress(false), false, false);
            if (m.isActive(g)) drawBulk(mc, context, c, g);
        }
        drawTextured(mc, context, registry);
        if (FACES.isEmpty()) return;
        facesTotal += FACES.size();
        Vec3d cam = context.worldState().cameraRenderState.pos;
        Matrix4f matrix = context.matrices().peek().getPositionMatrix();
        VertexConsumer out = context.consumers().getBuffer(RenderLayers.debugQuads());
        for (WorldCosmetic.Face f : FACES) {
            for (double[] v : f.v()) {
                out.vertex(matrix, (float) (v[0] - cam.x), (float) (v[1] - cam.y), (float) (v[2] - cam.z)).color(f.argb());
            }
        }
    }
}

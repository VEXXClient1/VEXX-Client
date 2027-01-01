package dev.vexx.client.mc;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.vexx.client.fakebase.BaseLayout;
import dev.vexx.client.fakebase.BaseMesh;
import dev.vexx.client.fakebase.PreviewMath;
import dev.vexx.client.modules.visuals.FakeBase;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.BlockRenderLayers;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.Vector2f;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.EmptyBlockView;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Fake Base drawn with the game's own block models and textures. The shapes are uploaded to the graphics card
 * once and drawn from there, so moving, turning, raising and slicing the preview rebuild nothing. It only ever
 * draws: nothing is put into the world.
 */
public final class TexturedBase {
    /** For the in-game tests: how often the shapes were built, what they cost and what was drawn last. */
    public static volatile int builds, quadsDrawn, chestAndShulkerBlocks, fallbackBlocks;
    public static volatile long buildMicros, gpuBytes;

    private static final int STRIDE = 24; // position 12, texture 8, colour 4

    private static final RenderPipeline DEPTH = textured("depth").withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
            .withDepthWrite(true).withColorWrite(false, false).build();
    private static final RenderPipeline COLOUR = textured("colour").withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
            .withDepthWrite(false).withBlend(BlendFunction.TRANSLUCENT).build();
    /** Fully solid: one pass that writes depth and colour together, so every face is sent only once. */
    private static final RenderPipeline SOLID = textured("solid").withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
            .withDepthWrite(true).withBlend(BlendFunction.TRANSLUCENT).build();
    private static final RenderPipeline LINES = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of("vexxclient", "pipeline/preview_lines"))
            .withVertexShader("core/position_color").withFragmentShader("core/position_color")
            .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
            .withCull(false).withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST).withDepthWrite(false)
            .withDepthBias(-1.0f, -12.0f).withBlend(BlendFunction.TRANSLUCENT).build();

    private static RenderPipeline.Builder textured(String name) {
        return RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                .withLocation(Identifier.of("vexxclient", "pipeline/preview_" + name))
                .withVertexShader("core/position_tex_color").withFragmentShader("core/position_tex_color")
                .withSampler("Sampler0")
                .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                .withCull(true);
    }

    /** One quad while building: four corners, their texture places and colours, and the layer it belongs to. */
    private record Quad(float[] xyz, float[] uv, int[] argb, int y) {}

    private record Kind(Identifier texture, boolean translucent) {}

    /** Quads of one texture on the graphics card: the main ones sorted by layer, then the "caps" seen when sliced. */
    private record Batch(Kind kind, GpuBuffer buffer, int[] upTo, int mainQuads, int[] capFrom) {}

    private static final List<Batch> batches = new ArrayList<>();
    private static GpuBuffer lines;
    private static int lineQuads;
    private static Object builtLayout, builtSprite;
    private static boolean builtMirror;
    private static String builtLines = "";

    private TexturedBase() {}

    /** Frees what is held on the graphics card. */
    public static void release() {
        for (Batch b : batches) b.buffer().close();
        batches.clear();
        if (lines != null) lines.close();
        lines = null;
        lineQuads = 0;
        builtLayout = null;
        builtSprite = null;
        builtLines = "";
        quadsDrawn = 0;
        gpuBytes = 0;
    }

    static void render(MinecraftClient mc, FakeBase base, FakeBase.TexturedView v, Matrix4f poseMatrix, Vec3d camera) {
        BaseLayout layout = v.layout();
        // a resource pack change moves every texture, which shows up as a new sprite object
        Sprite probe = mc.getBlockRenderManager().getModel(Blocks.STONE.getDefaultState()).particleSprite();
        if (builtLayout != layout || builtMirror != v.mirror() || builtSprite != probe) {
            long t = System.nanoTime();
            release();
            build(mc, layout, v.mirror());
            builtLayout = layout;
            builtMirror = v.mirror();
            builtSprite = probe;
            buildMicros = (System.nanoTime() - t) / 1000;
            builds++;
        }
        int layers = Math.min(v.layers(), layout.sizeY);
        String wantLines = layout.name + "|" + v.mirror() + "|" + layers + "|" + v.outlines() + "|" + v.frame();
        if (!wantLines.equals(builtLines)) {
            buildLines(base, layout, v.mirror(), layers, v.outlines(), v.frame());
            builtLines = wantLines;
        }

        Matrix4f model = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMatrix)
                .translate((float) (v.x() - camera.x), (float) (v.y() - camera.y + 0.002), (float) (v.z() - camera.z));
        double[] move = PreviewMath.turnOffset(layout.sizeX, layout.sizeZ, v.turns());
        model.translate((float) move[0], 0, (float) move[1]).rotateY((float) PreviewMath.turnAngle(v.turns()));

        int most = lineQuads;
        for (Batch b : batches) most = Math.max(most, (int) (b.buffer().size() / (STRIDE * 4)));
        if (most == 0) return;
        RenderSystem.ShapeIndexBuffer sequence = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
        GpuBuffer indices = sequence.getIndexBuffer(most * 6);
        GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms()
                .write(model, new Vector4f(1, 1, 1, v.alpha()), new Vector3f(), new Matrix4f());

        int drawn = 0;
        boolean solidPass = !v.seeThrough() && v.alpha() >= 1f;
        if (!v.seeThrough() && !solidPass) {
            // first only depth, so that each pixel shows the nearest block once, whatever order the faces are in
            for (Batch b : batches) if (!b.kind().translucent()) pass(mc, DEPTH, b, layers, indices, sequence, uniforms);
        }
        for (Batch b : batches) if (!b.kind().translucent()) drawn += pass(mc, solidPass ? SOLID : COLOUR, b, layers, indices, sequence, uniforms);
        for (Batch b : batches) if (b.kind().translucent()) drawn += pass(mc, COLOUR, b, layers, indices, sequence, uniforms);
        if (lines != null) {
            GpuBufferSlice solid = RenderSystem.getDynamicUniforms()
                    .write(model, new Vector4f(1, 1, 1, 1), new Vector3f(), new Matrix4f());
            try (RenderPass pass = open(mc)) {
                pass.setPipeline(LINES);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", solid);
                pass.setVertexBuffer(0, lines);
                pass.setIndexBuffer(indices, sequence.getIndexType());
                pass.drawIndexed(0, 0, lineQuads * 6, 1);
            }
            drawn += lineQuads;
        }
        quadsDrawn = drawn;
    }

    private static RenderPass open(MinecraftClient mc) {
        return RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "VEXX Fake Base",
                mc.getFramebuffer().getColorAttachmentView(), OptionalInt.empty(),
                mc.getFramebuffer().getDepthAttachmentView(), OptionalDouble.empty());
    }

    private static int pass(MinecraftClient mc, RenderPipeline pipeline, Batch b, int layers, GpuBuffer indices,
                            RenderSystem.ShapeIndexBuffer sequence, GpuBufferSlice uniforms) {
        int main = b.upTo()[layers], capStart = b.capFrom()[layers - 1], capEnd = b.capFrom()[layers];
        if (main == 0 && capEnd == capStart) return 0;
        AbstractTexture texture = mc.getTextureManager().getTexture(b.kind().texture());
        try (RenderPass pass = open(mc)) {
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", uniforms);
            pass.bindTexture("Sampler0", texture.getGlTextureView(), texture.getSampler());
            pass.setVertexBuffer(0, b.buffer());
            pass.setIndexBuffer(indices, sequence.getIndexType());
            if (main > 0) pass.drawIndexed(0, 0, main * 6, 1);
            if (capEnd > capStart) pass.drawIndexed(0, (b.mainQuads() + capStart) * 6, (capEnd - capStart) * 6, 1);
        }
        return main + capEnd - capStart;
    }

    // ---- building ----

    private static final class Builder {
        final Map<Kind, List<Quad>> main = new LinkedHashMap<>(), caps = new LinkedHashMap<>();
        final Map<Long, BlockState> blocks = new HashMap<>();
        final int sizeX;
        final boolean mirror;

        Builder(int sizeX, boolean mirror) {
            this.sizeX = sizeX;
            this.mirror = mirror;
        }

        BlockState at(int x, int y, int z) { return blocks.getOrDefault(key(x, y, z), Blocks.AIR.getDefaultState()); }

        /** Corners are in layout space; mirroring flips them and reverses the order so they still face outwards. */
        void add(Identifier texture, boolean translucent, boolean cap, int layer, float[] xyz, float[] uv, int[] argb) {
            if (mirror) {
                float[] p = new float[12], t = new float[8];
                int[] c = new int[4];
                for (int i = 0; i < 4; i++) {
                    int from = 3 - i;
                    p[i * 3] = sizeX - xyz[from * 3];
                    p[i * 3 + 1] = xyz[from * 3 + 1];
                    p[i * 3 + 2] = xyz[from * 3 + 2];
                    t[i * 2] = uv[from * 2];
                    t[i * 2 + 1] = uv[from * 2 + 1];
                    c[i] = argb[from];
                }
                xyz = p;
                uv = t;
                argb = c;
            }
            (cap ? caps : main).computeIfAbsent(new Kind(texture, translucent), k -> new ArrayList<>()).add(new Quad(xyz, uv, argb, layer));
        }
    }

    private static long key(int x, int y, int z) { return ((x + 512L) << 40) | ((y + 512L) << 20) | (z + 512L); }

    private static BlockState parse(String text) {
        try {
            return BlockArgumentParser.block(Registries.BLOCK, text, false).blockState();
        } catch (Exception ex) { // a block from another version: show it as stone
            return Blocks.STONE.getDefaultState();
        }
    }

    private static void build(MinecraftClient mc, BaseLayout layout, boolean mirror) {
        Builder out = new Builder(layout.sizeX, mirror);
        Map<String, BlockState> states = new HashMap<>();
        for (BaseLayout.Block b : layout.blocks) out.blocks.put(key(b.x(), b.y(), b.z()), states.computeIfAbsent(b.state(), TexturedBase::parse));
        int special = 0, fallback = 0;
        Random random = Random.create();
        List<BlockModelPart> parts = new ArrayList<>();
        for (BaseLayout.Block b : layout.blocks) {
            BlockState state = out.at(b.x(), b.y(), b.z());
            if (state.isAir() || state.isOf(Blocks.BARRIER) || state.isOf(Blocks.LIGHT) || state.isOf(Blocks.STRUCTURE_VOID)) continue;
            boolean fluid = fluid(mc, out, b, state);
            if (state.getBlock() instanceof net.minecraft.block.FluidBlock) continue;
            BlockStateModel model = mc.getBlockRenderManager().getModel(state);
            boolean translucent = BlockRenderLayers.getBlockLayer(state).isTranslucent();
            random.setSeed((b.x() * 3129871L) ^ (b.z() * 116129781L) ^ b.y());
            parts.clear();
            model.addParts(random, parts);
            boolean any = false;
            for (BlockModelPart part : parts) {
                for (Direction side : Direction.values()) {
                    List<BakedQuad> quads = part.getQuads(side);
                    if (quads.isEmpty()) continue;
                    any = true;
                    BlockState beside = out.at(b.x() + side.getOffsetX(), b.y() + side.getOffsetY(), b.z() + side.getOffsetZ());
                    boolean shown = Block.shouldDrawSide(state, beside, side);
                    // a face hidden only by the block above reappears when the layers above are not shown
                    if (!shown && side != Direction.UP) continue;
                    for (BakedQuad q : quads) model(mc, out, b, state, q, translucent, !shown);
                }
                for (BakedQuad q : part.getQuads(null)) {
                    any = true;
                    model(mc, out, b, state, q, translucent, false);
                }
            }
            if (any || fluid) continue;
            if (EntityShapes.emit(state, new EntityShapes.Sink() {
                @Override public void quad(Identifier texture, float[] xyz, float[] uv, Direction face) {
                    tinted(texture, xyz, uv, face, 0xFFFFFF);
                }

                @Override public void tinted(Identifier texture, float[] xyz, float[] uv, Direction face, int rgb) {
                    for (int i = 0; i < 12; i += 3) {
                        xyz[i] += b.x();
                        xyz[i + 1] += b.y();
                        xyz[i + 2] += b.z();
                    }
                    int c = TexturedBase.tinted(rgb, shadeOf(face));
                    out.add(texture, false, false, b.y(), xyz, uv, new int[]{c, c, c, c});
                }
            })) {
                special++;
            } else {
                fallback++;
                plain(out, b, state, model.particleSprite());
            }
        }
        chestAndShulkerBlocks = special;
        fallbackBlocks = fallback;
        upload(out, layout.sizeY);
    }

    private static float shadeOf(Direction face) {
        return switch (face) {
            case UP -> 1.0f;
            case DOWN -> 0.5f;
            case NORTH, SOUTH -> 0.8f;
            default -> 0.6f;
        };
    }

    private static int grey(float f) {
        int v = Math.max(0, Math.min(255, Math.round(f * 255)));
        return 0xFF000000 | v << 16 | v << 8 | v;
    }

    private static int tinted(int rgb, float f) {
        return 0xFF000000 | (int) (((rgb >> 16) & 255) * f) << 16 | (int) (((rgb >> 8) & 255) * f) << 8 | (int) ((rgb & 255) * f);
    }

    /** One quad of the block's own model, with the game's face shading and soft shadows in corners. */
    private static void model(MinecraftClient mc, Builder out, BaseLayout.Block b, BlockState state, BakedQuad q, boolean translucent, boolean cap) {
        boolean glows = q.lightEmission() > 0 || state.getLuminance() >= 8;
        float shade = !q.shade() || glows ? 1.0f : shadeOf(q.face());
        int rgb = 0xFFFFFF;
        if (q.hasTint()) {
            int c = mc.getBlockColors().getColor(state, null, null, q.tintIndex());
            if (c != -1) rgb = c & 0xFFFFFF;
        }
        float[] xyz = new float[12], uv = new float[8];
        int[] argb = new int[4];
        boolean cube = !glows && state.isOpaqueFullCube();
        for (int i = 0; i < 4; i++) {
            var p = q.getPosition(i);
            long t = q.getTexcoords(i);
            xyz[i * 3] = b.x() + p.x();
            xyz[i * 3 + 1] = b.y() + p.y();
            xyz[i * 3 + 2] = b.z() + p.z();
            uv[i * 2] = Vector2f.getX(t);
            uv[i * 2 + 1] = Vector2f.getY(t);
            float light = shade;
            if (cube) light *= PreviewMath.cornerLight(q.face().getAxis().ordinal(), q.face().getOffsetX(), q.face().getOffsetY(), q.face().getOffsetZ(),
                    p.x(), p.y(), p.z(), (dx, dy, dz) -> out.at(b.x() + dx, b.y() + dy, b.z() + dz).isOpaqueFullCube());
            argb[i] = tinted(rgb, light);
        }
        out.add(q.sprite().getAtlasId(), translucent, cap, b.y(), xyz, uv, argb);
    }

    /** Water and lava, including the water inside waterlogged blocks. */
    private static boolean fluid(MinecraftClient mc, Builder out, BaseLayout.Block b, BlockState state) {
        FluidState f = state.getFluidState();
        if (f.isEmpty()) return false;
        Sprite sprite = mc.getBlockRenderManager().getModel(f.getBlockState().getBlock().getDefaultState()).particleSprite();
        boolean water = !f.getBlockState().isOf(Blocks.LAVA);
        boolean deeper = out.at(b.x(), b.y() + 1, b.z()).getFluidState().getFluid().matchesType(f.getFluid());
        float h = deeper ? 1 : Math.min(1, f.getHeight());
        for (Direction side : Direction.values()) {
            BlockState beside = out.at(b.x() + side.getOffsetX(), b.y() + side.getOffsetY(), b.z() + side.getOffsetZ());
            boolean same = beside.getFluidState().getFluid().matchesType(f.getFluid());
            boolean hidden = same || (beside.isOpaqueFullCube() && !(side == Direction.UP && h < 1));
            if (hidden && !(side == Direction.UP && same)) continue;
            float[] xyz = PreviewMath.face(side.ordinal(), 0.001f, 0, 0.001f, 0.999f, h, 0.999f);
            float[] uv = faceTexture(sprite, side, xyz);
            for (int i = 0; i < 12; i += 3) {
                xyz[i] += b.x();
                xyz[i + 1] += b.y();
                xyz[i + 2] += b.z();
            }
            int c = tinted(water ? 0x3F76E4 : 0xFFFFFF, water ? shadeOf(side) : 1);
            out.add(sprite.getAtlasId(), water, hidden, b.y(), xyz, uv, new int[]{c, c, c, c});
        }
        return true;
    }

    /** Blocks the game draws with special code that is not copied here: their outline, with their own material. */
    private static void plain(Builder out, BaseLayout.Block b, BlockState state, Sprite sprite) {
        for (Box box : state.getOutlineShape(EmptyBlockView.INSTANCE, net.minecraft.util.math.BlockPos.ORIGIN).getBoundingBoxes()) {
            for (Direction side : Direction.values()) {
                float[] xyz = PreviewMath.face(side.ordinal(), (float) box.minX, (float) box.minY, (float) box.minZ,
                        (float) box.maxX, (float) box.maxY, (float) box.maxZ);
                float[] uv = faceTexture(sprite, side, xyz);
                for (int i = 0; i < 12; i += 3) {
                    xyz[i] += b.x();
                    xyz[i + 1] += b.y();
                    xyz[i + 2] += b.z();
                }
                int c = grey(shadeOf(side));
                out.add(sprite.getAtlasId(), false, false, b.y(), xyz, uv, new int[]{c, c, c, c});
            }
        }
    }

    private static float[] faceTexture(Sprite sprite, Direction side, float[] xyz) {
        float[] uv = new float[8];
        for (int i = 0; i < 4; i++) {
            float x = xyz[i * 3], y = xyz[i * 3 + 1], z = xyz[i * 3 + 2];
            float u = side.getAxis() == Direction.Axis.X ? z : x, v = side.getAxis() == Direction.Axis.Y ? z : 1 - y;
            uv[i * 2] = sprite.getFrameU(Math.max(0, Math.min(1, u)));
            uv[i * 2 + 1] = sprite.getFrameV(Math.max(0, Math.min(1, v)));
        }
        return uv;
    }

    private static void upload(Builder out, int sizeY) {
        List<Kind> kinds = new ArrayList<>(out.main.keySet());
        for (Kind k : out.caps.keySet()) if (!kinds.contains(k)) kinds.add(k);
        long bytes = 0;
        for (Kind kind : kinds) {
            List<Quad> main = out.main.getOrDefault(kind, new ArrayList<>()), caps = out.caps.getOrDefault(kind, new ArrayList<>());
            main.sort(Comparator.comparingInt(Quad::y));
            caps.sort(Comparator.comparingInt(Quad::y));
            int[] upTo = counts(main, sizeY), capFrom = counts(caps, sizeY);
            int total = main.size() + caps.size();
            try (BufferAllocator memory = new BufferAllocator(total * 4 * STRIDE + 256)) {
                BufferBuilder buffer = new BufferBuilder(memory, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
                for (List<Quad> list : List.of(main, caps)) {
                    for (Quad q : list) {
                        for (int i = 0; i < 4; i++) {
                            buffer.vertex(q.xyz()[i * 3], q.xyz()[i * 3 + 1], q.xyz()[i * 3 + 2])
                                    .texture(q.uv()[i * 2], q.uv()[i * 2 + 1]).color(q.argb()[i]);
                        }
                    }
                }
                try (BuiltBuffer built = buffer.end()) {
                    bytes += (long) total * 4 * STRIDE;
                    batches.add(new Batch(kind, RenderSystem.getDevice().createBuffer(() -> "VEXX Fake Base", GpuBuffer.USAGE_VERTEX, built.getBuffer()),
                            upTo, main.size(), capFrom));
                }
            }
        }
        gpuBytes = bytes;
    }

    /** For each number of layers, how many of the layer-sorted quads lie below it. */
    private static int[] counts(List<Quad> sorted, int sizeY) {
        int[] below = new int[sizeY + 1];
        for (Quad q : sorted) below[Math.max(0, Math.min(sizeY - 1, q.y())) + 1]++;
        for (int i = 1; i <= sizeY; i++) below[i] += below[i - 1];
        return below;
    }

    private static void buildLines(FakeBase base, BaseLayout layout, boolean mirror, int layers, boolean outlines, boolean frame) {
        if (lines != null) lines.close();
        lines = null;
        lineQuads = 0;
        List<float[]> quads = new ArrayList<>();
        List<Integer> colours = new ArrayList<>();
        if (outlines) {
            for (BaseMesh.Quad q : BaseMesh.build(layout, base.looks(), 0, mirror, layers, true).quads) {
                if (!q.edge()) continue;
                float[] p = new float[12];
                for (int i = 0; i < 12; i++) p[i] = (float) q.v()[i / 3][i % 3];
                quads.add(p);
                colours.add(0xA0D8D8E0);
            }
        }
        if (frame) {
            // short corner brackets around the whole build: it reads as a preview at a glance
            for (float[] p : PreviewMath.corners(layout.sizeX, layers, layout.sizeZ, 0.025f)) {
                quads.add(p);
                colours.add(0xF0E8E8EE);
            }
        }
        if (quads.isEmpty()) return;
        try (BufferAllocator memory = new BufferAllocator(quads.size() * 4 * 16 + 256)) {
            BufferBuilder buffer = new BufferBuilder(memory, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
            for (int n = 0; n < quads.size(); n++) {
                float[] p = quads.get(n);
                for (int i = 0; i < 12; i += 3) buffer.vertex(p[i], p[i + 1], p[i + 2]).color((int) colours.get(n));
            }
            try (BuiltBuffer built = buffer.end()) {
                lines = RenderSystem.getDevice().createBuffer(() -> "VEXX Fake Base lines", GpuBuffer.USAGE_VERTEX, built.getBuffer());
                lineQuads = quads.size();
            }
        }
    }
}

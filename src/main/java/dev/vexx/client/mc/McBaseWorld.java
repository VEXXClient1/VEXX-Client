package dev.vexx.client.mc;

import dev.vexx.client.fakebase.BlockLooks;
import dev.vexx.client.modules.visuals.FakeBase;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.registry.Registries;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.EmptyBlockView;

/** Fake Base's read-only view of the game, and the colours and shapes of real block states. */
final class McBaseWorld implements FakeBase.World, BlockLooks {
    private final Map<String, Look> looks = new HashMap<>();

    @Override public double[] player() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return null;
        return new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYaw()};
    }

    @Override public int[] lookedAt() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        BlockPos p = hit.getBlockPos();
        return new int[]{p.getX(), p.getY(), p.getZ()};
    }

    @Override public String stateAt(int x, int y, int z) {
        BlockState state = MinecraftClient.getInstance().world.getBlockState(new BlockPos(x, y, z));
        return state.isAir() ? null : BlockArgumentParser.stringifyBlockState(state);
    }

    @Override public boolean loaded(int x, int y, int z) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.world != null && mc.world.getChunkManager().isChunkLoaded(x >> 4, z >> 4);
    }

    @Override public String worldId() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return "";
        String where = mc.getCurrentServerEntry() != null ? mc.getCurrentServerEntry().address
                : mc.getServer() != null ? mc.getServer().getSaveProperties().getLevelName() : "world";
        return where + " " + mc.world.getRegistryKey().getValue();
    }

    @Override public Look look(String text) {
        return looks.computeIfAbsent(text, this::resolve);
    }

    private Look resolve(String text) {
        try {
            BlockState state = BlockArgumentParser.block(Registries.BLOCK, text, false).blockState();
            var block = state.getBlock();
            // invisible in the game, so invisible in the preview
            if (state.isAir() || block == net.minecraft.block.Blocks.BARRIER || block == net.minecraft.block.Blocks.LIGHT) return null;
            int rgb = state.getMapColor(EmptyBlockView.INSTANCE, BlockPos.ORIGIN).color;
            if (rgb == 0) { // no map colour: panes keep their dye, a few others get the obvious one
                String id = Registries.BLOCK.getId(block).getPath();
                if (block instanceof net.minecraft.block.Stainable stained) rgb = stained.getColor().getMapColor().color;
                else if (id.equals("redstone_wire")) rgb = 0xB01818;
                else if (id.startsWith("potted_")) rgb = 0x8A4A35;
                else rgb = 0xC8D4DE;
            }
            List<Box> shape = state.getOutlineShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN).getBoundingBoxes();
            double[][] boxes = shape.isEmpty() ? new double[][]{{0, 0, 0, 1, 0.875, 1}} : new double[shape.size()][];
            for (int i = 0; i < shape.size(); i++) {
                Box b = shape.get(i);
                boxes[i] = new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ};
            }
            // the outline of loose tripwire is half a block tall, far more than what is seen
            if (block == net.minecraft.block.Blocks.TRIPWIRE) boxes = new double[][]{{0, 0, 0, 1, 0.09, 1}};
            return new Look(rgb, boxes, state.isOpaqueFullCube());
        } catch (Exception ex) { // a block from another version: show it as a plain cube
            return PLAIN.look(text);
        }
    }
}

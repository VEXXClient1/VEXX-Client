package dev.vexx.client.mc;

import dev.vexx.client.fakebase.PreviewMath;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.EnderChestBlock;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.TrappedChestBlock;
import net.minecraft.block.enums.ChestType;
import net.minecraft.state.property.Properties;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;

/**
 * Chests and shulker boxes. The game draws them with special code, not block models, so their closed shape is
 * rebuilt here and textured with the game's own entity textures.
 */
final class EntityShapes {
    interface Sink {
        /** @param xyz corners within the block; @param face the direction the quad faces. */
        void quad(Identifier texture, float[] xyz, float[] uv, Direction face);

        /** As above, coloured by {@code rgb} (dyed banners). */
        default void tinted(Identifier texture, float[] xyz, float[] uv, Direction face, int rgb) { quad(texture, xyz, uv, face); }
    }

    private EntityShapes() {}

    static boolean emit(BlockState state, Sink out) {
        var block = state.getBlock();
        if (block instanceof EnderChestBlock) {
            chest(out, "ender", ChestType.SINGLE, state.get(Properties.HORIZONTAL_FACING));
            return true;
        }
        if (block instanceof ChestBlock) {
            String kind = block instanceof TrappedChestBlock ? "trapped" : "normal";
            if (net.minecraft.registry.Registries.BLOCK.getId(block).getPath().contains("copper")) return false;
            chest(out, kind, state.get(ChestBlock.CHEST_TYPE), state.get(Properties.HORIZONTAL_FACING));
            return true;
        }
        if (block instanceof ShulkerBoxBlock box) {
            DyeColor c = box.getColor();
            Identifier texture = Identifier.ofVanilla("textures/entity/shulker/shulker" + (c == null ? "" : "_" + c.getId()) + ".png");
            Direction facing = state.get(ShulkerBoxBlock.FACING);
            // the lid covers the upper twelve sixteenths, the base shows below it
            box(out, texture, facing, null, 0, 4, 0, 16, 16, 16, 0, 0, 16, 12, 16, false, 0, true);
            box(out, texture, facing, null, 0, 0, 0, 16, 4, 16, 0, 28, 16, 8, 16, false, 4, false);
            return true;
        }
        return SignShapes.emit(state, out);
    }

    private static void chest(Sink out, String kind, ChestType type, Direction facing) {
        String side = type == ChestType.SINGLE ? "" : type == ChestType.LEFT ? "_left" : "_right";
        Identifier texture = Identifier.ofVanilla("textures/entity/chest/" + kind + side + ".png");
        int x0 = type == ChestType.LEFT ? 0 : 1, x1 = type == ChestType.RIGHT ? 16 : 15, w = x1 - x0;
        box(out, texture, null, facing, x0, 0, 1, x1, 10, 15, 0, 19, w, 10, 14, true, 0, false);
        box(out, texture, null, facing, x0, 9, 1, x1, 14, 15, 0, 0, w, 5, 14, true, 0, true);
        int l0 = type == ChestType.SINGLE ? 7 : type == ChestType.LEFT ? 0 : 15, lw = type == ChestType.SINGLE ? 2 : 1;
        box(out, texture, null, facing, l0, 7, 15, l0 + lw, 11, 16, 0, 0, lw, 4, 1, true, 0, true);
    }

    /**
     * A textured box laid out the way the game unwraps entity boxes: texture offset (u, v) and size (dx, dy, dz).
     * Chest textures run bottom-up on the sides; shulker textures run top-down.
     */
    private static void box(Sink out, Identifier texture, Direction pointing, Direction facing, int x0, int y0, int z0, int x1, int y1, int z1,
                            int u, int v, int dx, int dy, int dz, boolean bottomUp, int skipRows, boolean caps) {
        for (Direction d : Direction.values()) {
            if (!caps && d.getAxis() == Direction.Axis.Y && !(d == Direction.DOWN)) continue;
            float[] xyz = PreviewMath.face(d.ordinal(), x0 / 16f, y0 / 16f, z0 / 16f, x1 / 16f, y1 / 16f, z1 / 16f);
            int left = switch (d) {
                case WEST -> u;
                case NORTH -> u + dz;
                case EAST -> u + dz + dx;
                case SOUTH -> u + dz + dx + dz;
                case DOWN -> bottomUp ? u + dz : u + dz + dx;
                case UP -> bottomUp ? u + dz + dx : u + dz;
            };
            int wide = d.getAxis() == Direction.Axis.X ? dz : dx;
            boolean cap = d.getAxis() == Direction.Axis.Y;
            float[] uv = new float[8];
            for (int i = 0; i < 4; i++) {
                float px = xyz[i * 3] * 16, py = xyz[i * 3 + 1] * 16, pz = xyz[i * 3 + 2] * 16;
                // across the face as seen from outside
                float across = switch (d) {
                    case NORTH -> (x1 - px) / (x1 - x0);
                    case SOUTH -> (px - x0) / (x1 - x0);
                    case WEST -> (pz - z0) / (z1 - z0);
                    case EAST -> (z1 - pz) / (z1 - z0);
                    default -> (px - x0) / (x1 - x0);
                };
                float tu, tv;
                if (cap) {
                    tu = left + across * wide;
                    tv = v + (pz - z0) / (z1 - z0) * dz;
                } else {
                    tu = left + across * wide;
                    tv = v + dz + (bottomUp ? (py - y0) : (y1 - py) + skipRows);
                }
                uv[i * 2] = tu / 64f;
                uv[i * 2 + 1] = tv / 64f;
            }
            Direction face = d;
            // turn to the way the block faces (chests), or tip over (shulker boxes not pointing up)
            for (int i = 0; i < 12; i += 3) {
                float[] p = {xyz[i], xyz[i + 1], xyz[i + 2]};
                if (facing != null) PreviewMath.turnAboutCentre(p, Math.floorMod(Math.round(facing.getPositiveHorizontalDegrees() / 90f), 4));
                else if (pointing != null && pointing != Direction.UP) PreviewMath.tipAboutCentre(p, pointing.ordinal());
                xyz[i] = p[0];
                xyz[i + 1] = p[1];
                xyz[i + 2] = p[2];
            }
            float ax = xyz[3] - xyz[0], ay = xyz[4] - xyz[1], az = xyz[5] - xyz[2];
            float bx = xyz[6] - xyz[0], by = xyz[7] - xyz[1], bz = xyz[8] - xyz[2];
            face = Direction.getFacing(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx);
            out.quad(texture, xyz, uv, face);
        }
    }
}

package dev.vexx.client.mc;

import net.minecraft.block.AbstractBannerBlock;
import net.minecraft.block.AbstractSignBlock;
import net.minecraft.block.AbstractSkullBlock;
import net.minecraft.block.BannerBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.DecoratedPotBlock;
import net.minecraft.block.HangingSignBlock;
import net.minecraft.block.SkullBlock;
import net.minecraft.block.WallHangingSignBlock;
import net.minecraft.block.WallSignBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;

/**
 * Signs, banners, beds, heads and decorated pots: the other blocks the game draws with special code. Shapes are
 * given in sixteenths of a block with the front towards +Z, then turned to the way the block faces.
 * Sign text and banner patterns are not part of a saved layout, so they are not shown.
 */
final class SignShapes {
    private SignShapes() {}

    static boolean emit(BlockState state, EntityShapes.Sink out) {
        var block = state.getBlock();
        String path = Registries.BLOCK.getId(block).getPath();
        if (block instanceof AbstractSignBlock) {
            sign(out, state, path);
            return true;
        }
        if (block instanceof AbstractBannerBlock banner) {
            banner(out, state, banner.getColor().getEntityColor() & 0xFFFFFF);
            return true;
        }
        if (block instanceof BedBlock bed) {
            bed(out, state, bed.getColor().getId());
            return true;
        }
        if (block instanceof AbstractSkullBlock) return head(out, state, path);
        if (block instanceof DecoratedPotBlock) {
            pot(out, state);
            return true;
        }
        return false;
    }

    private static float turn(BlockState state) {
        if (state.contains(Properties.ROTATION)) return state.get(Properties.ROTATION) * 22.5f;
        return state.get(Properties.HORIZONTAL_FACING).getPositiveHorizontalDegrees();
    }

    private static void sign(EntityShapes.Sink out, BlockState state, String path) {
        var block = state.getBlock();
        String wood = path.replace("_wall_hanging_sign", "").replace("_hanging_sign", "").replace("_wall_sign", "").replace("_sign", "");
        boolean hanging = block instanceof HangingSignBlock || block instanceof WallHangingSignBlock;
        Identifier texture = Identifier.ofVanilla("textures/entity/signs/" + (hanging ? "hanging/" : "") + wood + ".png");
        float yaw = turn(state);
        Box b = new Box(out, texture, 64, 32, yaw, 0xFFFFFF);
        if (hanging) {
            b.box(1, 0, 7, 15, 10, 9, 0, 12, 14, 10, 2);
            // chains, drawn as two thin posts, and the bar a wall sign hangs from
            b.box(3, 10, 7.5f, 4, 16, 8.5f, 0, 6, 3, 6, 0);
            b.box(12, 10, 7.5f, 13, 16, 8.5f, 0, 6, 3, 6, 0);
            if (block instanceof WallHangingSignBlock) b.box(0, 14, 6, 16, 16, 10, 0, 0, 16, 2, 4);
        } else if (block instanceof WallSignBlock) {
            b.box(0, 4.5f, 0.33f, 16, 12.5f, 1.67f, 0, 0, 24, 12, 2);
        } else {
            b.box(0, 9.33f, 7.33f, 16, 17.33f, 8.67f, 0, 0, 24, 12, 2);
            b.box(7.33f, 0, 7.33f, 8.67f, 9.33f, 8.67f, 0, 14, 2, 14, 2);
        }
    }

    private static void banner(EntityShapes.Sink out, BlockState state, int colour) {
        Identifier texture = Identifier.ofVanilla("textures/entity/banner_base.png");
        float yaw = turn(state);
        Box wood = new Box(out, texture, 64, 64, yaw, 0xFFFFFF), cloth = new Box(out, texture, 64, 64, yaw, colour);
        if (state.getBlock() instanceof BannerBlock) {
            wood.box(7.33f, 0, 7.33f, 8.67f, 28, 8.67f, 44, 0, 2, 42, 2);
            wood.box(1.33f, 28, 7.33f, 14.67f, 29.33f, 8.67f, 0, 42, 20, 2, 2);
            cloth.box(1.33f, 2.66f, 8.67f, 14.67f, 29.33f, 9.34f, 0, 0, 20, 40, 1);
        } else {
            wood.box(1.33f, 12.5f, 0.1f, 14.67f, 13.83f, 1.43f, 0, 42, 20, 2, 2);
            cloth.box(1.33f, -12.84f, 1.43f, 14.67f, 13.83f, 2.1f, 0, 0, 20, 40, 1);
        }
    }

    private static boolean head(EntityShapes.Sink out, BlockState state, String path) {
        String texture;
        int h = 32;
        if (path.startsWith("wither_skeleton")) texture = "skeleton/wither_skeleton";
        else if (path.startsWith("skeleton")) texture = "skeleton/skeleton";
        else if (path.startsWith("zombie")) { texture = "zombie/zombie"; h = 64; }
        else if (path.startsWith("creeper")) texture = "creeper/creeper";
        else if (path.startsWith("piglin")) { texture = "piglin/piglin"; h = 64; }
        else if (path.startsWith("player")) { texture = "player/wide/steve"; h = 64; }
        else return false; // the dragon head has its own shape
        boolean floor = state.getBlock() instanceof SkullBlock;
        // floor heads count their rotation from the other side than signs do
        float yaw = turn(state) + (floor ? 180 : 0);
        Box b = new Box(out, Identifier.ofVanilla("textures/entity/" + texture + ".png"), 64, h, yaw, 0xFFFFFF);
        int wide = path.startsWith("piglin") ? 10 : 8;
        float x0 = 8 - wide / 2f;
        if (floor) b.box(x0, 0, 4, x0 + wide, 8, 12, 0, 0, wide, 8, 8);
        else b.box(x0, 4, 0, x0 + wide, 12, 8, 0, 0, wide, 8, 8);
        if (wide == 10) {
            // the piglin's ears, hanging just outside each side
            float y0 = floor ? 1 : 5, z0 = floor ? 6 : 2;
            b.box(x0 - 1, y0, z0, x0, y0 + 5, z0 + 4, 39, 6, 1, 5, 4);
            b.box(x0 + wide, y0, z0, x0 + wide + 1, y0 + 5, z0 + 4, 51, 6, 1, 5, 4);
        }
        return true;
    }

    private static void bed(EntityShapes.Sink out, BlockState state, String colour) {
        Identifier texture = Identifier.ofVanilla("textures/entity/bed/" + colour + ".png");
        boolean head = state.get(BedBlock.PART) == BedPart.HEAD;
        // +Z is the way the sleeper's head points
        Box b = new Box(out, texture, 64, 64, state.get(Properties.HORIZONTAL_FACING).getPositiveHorizontalDegrees(), 0xFFFFFF);
        int v = head ? 0 : 22;
        float y0 = 3, y1 = 9;
        b.face(16, y1, 16, 16, y1, 0, 0, y1, 0, 0, y1, 16, 6, v + 6, 6, v + 22, 22, v + 22, 22, v + 6);
        b.face(0, y0, 16, 0, y0, 0, 16, y0, 0, 16, y0, 16, 28, v + 6, 28, v + 22, 44, v + 22, 44, v + 6);
        b.face(0, y1, 0, 0, y0, 0, 0, y0, 16, 0, y1, 16, 6, v + 22, 0, v + 22, 0, v + 6, 6, v + 6);
        b.face(16, y1, 16, 16, y0, 16, 16, y0, 0, 16, y1, 0, 22, v + 6, 28, v + 6, 28, v + 22, 22, v + 22);
        if (head) b.face(16, y1, 16, 0, y1, 16, 0, y0, 16, 16, y0, 16, 6, 6, 22, 6, 22, 0, 6, 0);
        else b.face(0, y1, 0, 16, y1, 0, 16, y0, 0, 0, y0, 0, 22, 22, 38, 22, 38, 28, 22, 28);
        // the face towards the other half, seen when only one half is shown
        if (head) b.face(0, y1, 0, 16, y1, 0, 16, y0, 0, 0, y0, 0, 22, 0, 38, 0, 38, 6, 22, 6);
        else b.face(16, y1, 16, 0, y1, 16, 0, y0, 16, 16, y0, 16, 6, 22, 22, 22, 22, 28, 6, 28);
        // the two legs at this end
        float z = head ? 13 : 0;
        b.box(0, 0, z, 3, 3, z + 3, 50, 0, 3, 3, 3);
        b.box(13, 0, z, 16, 3, z + 3, 50, 0, 3, 3, 3);
    }

    private static void pot(EntityShapes.Sink out, BlockState state) {
        float yaw = state.get(Properties.HORIZONTAL_FACING).getPositiveHorizontalDegrees();
        Box sides = new Box(out, Identifier.ofVanilla("textures/entity/decorated_pot/decorated_pot_side.png"), 16, 16, yaw, 0xFFFFFF);
        sides.face(1, 16, 15, 1, 0, 15, 15, 0, 15, 15, 16, 15, 1, 0, 1, 16, 15, 16, 15, 0);
        sides.face(15, 16, 1, 15, 0, 1, 1, 0, 1, 1, 16, 1, 1, 0, 1, 16, 15, 16, 15, 0);
        sides.face(1, 16, 1, 1, 0, 1, 1, 0, 15, 1, 16, 15, 1, 0, 1, 16, 15, 16, 15, 0);
        sides.face(15, 16, 15, 15, 0, 15, 15, 0, 1, 15, 16, 1, 1, 0, 1, 16, 15, 16, 15, 0);
        Box base = new Box(out, Identifier.ofVanilla("textures/entity/decorated_pot/decorated_pot_base.png"), 32, 32, yaw, 0xFFFFFF);
        base.face(1, 16, 1, 1, 16, 15, 15, 16, 15, 15, 16, 1, 0, 13, 0, 27, 14, 27, 14, 13);
        base.face(1, 0, 15, 1, 0, 1, 15, 0, 1, 15, 0, 15, 14, 13, 14, 27, 28, 27, 28, 13);
        base.box(5, 16, 5, 11, 17, 11, 0, 5, 6, 1, 6);
        base.box(4, 17, 4, 12, 20, 12, 0, 0, 8, 3, 8);
    }

    /** Draws boxes and single faces of one texture, turned about the middle of the block. */
    private record Box(EntityShapes.Sink out, Identifier texture, int width, int height, float yaw, int colour) {
        /**
         * A box unwrapped the way the game unwraps entity boxes: texture place (u, v), texture size (dx, dy, dz).
         * The drawn size may differ from the texture size (signs and banners are drawn at two thirds).
         */
        void box(float x0, float y0, float z0, float x1, float y1, float z1, int u, int v, int dx, int dy, int dz) {
            int a = u + dz, b = a + dx, c = b + dz, d = c + dx, top = v + dz, bottom = top + dy;
            face(x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, a, top, a, bottom, b, bottom, b, top);       // front
            face(x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, c, top, c, bottom, d, bottom, d, top);       // back
            face(x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, u, top, u, bottom, a, bottom, a, top);       // left
            face(x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, b, top, b, bottom, c, bottom, c, top);       // right
            face(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, a, v, a, top, b, top, b, v);                 // top
            face(x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, b, v, b, top, b + dx, top, b + dx, v);       // bottom
        }

        /** Four corners anticlockwise as seen from outside, then the texture place of each, in pixels. */
        void face(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float ex, float ey, float ez,
                  float au, float av, float bu, float bv, float cu, float cv, float eu, float ev) {
            float[] xyz = {ax, ay, az, bx, by, bz, cx, cy, cz, ex, ey, ez};
            float[] uv = {au / width, av / height, bu / width, bv / height, cu / width, cv / height, eu / width, ev / height};
            double r = Math.toRadians(yaw), cos = Math.cos(r), sin = Math.sin(r);
            for (int i = 0; i < 12; i += 3) {
                double x = xyz[i] - 8, z = xyz[i + 2] - 8;
                xyz[i] = (float) ((8 + x * cos - z * sin) / 16);
                xyz[i + 1] /= 16;
                xyz[i + 2] = (float) ((8 + x * sin + z * cos) / 16);
            }
            float px = xyz[3] - xyz[0], py = xyz[4] - xyz[1], pz = xyz[5] - xyz[2];
            float qx = xyz[6] - xyz[0], qy = xyz[7] - xyz[1], qz = xyz[8] - xyz[2];
            Direction towards = Direction.getFacing(py * qz - pz * qy, pz * qx - px * qz, px * qy - py * qx);
            out.tinted(texture, xyz, uv, towards, colour);
        }
    }
}

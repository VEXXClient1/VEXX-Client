package dev.vexx.client.mc;

// NOT COMPILED here. Names and descriptors were checked against the Yarn 1.21.11 mappings (tools/yarn_check.py, tools/mixin_check.py).

import dev.vexx.client.game.Target;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;

/** Finds one-block holes near the player. Rescans twice a second, not every frame. */
final class HoleScanner {
    private static final int RADIUS = 12, DOWN = 4, UP = 3;
    private static List<Target> cache = List.of();
    private static long lastScan;

    private HoleScanner() {}

    static List<Target> holes(MinecraftClient mc, ClientPlayerEntity p) {
        long now = System.currentTimeMillis();
        if (now - lastScan < 500) return cache;
        lastScan = now;
        List<Target> out = new ArrayList<>();
        BlockPos c = p.getBlockPos();
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int x = -RADIUS; x <= RADIUS; x++)
            for (int y = -DOWN; y <= UP; y++)
                for (int z = -RADIUS; z <= RADIUS; z++) {
                    int bx = c.getX() + x, by = c.getY() + y, bz = c.getZ() + z;
                    if (!air(mc, m, bx, by, bz) || !air(mc, m, bx, by + 1, bz)) continue;
                    if (air(mc, m, bx, by - 1, bz)) continue;
                    if (air(mc, m, bx + 1, by, bz) || air(mc, m, bx - 1, by, bz) || air(mc, m, bx, by, bz + 1) || air(mc, m, bx, by, bz - 1)) continue;
                    out.add(new Target(-1, Target.Kind.HOLE, bx + 0.5, by, bz + 0.5, 1f, 0.1f, "Hole", -1f, -1f));
                    if (out.size() > 200) { cache = out; return cache; }
                }
        cache = out;
        return cache;
    }

    private static boolean air(MinecraftClient mc, BlockPos.Mutable m, int x, int y, int z) {
        return mc.world.getBlockState(m.set(x, y, z)).isAir();
    }
}

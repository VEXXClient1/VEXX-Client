package dev.vexx.client.fakebase;

/** How a block state looks in the preview: a colour and the boxes it fills inside its cell. */
public interface BlockLooks {
    /** @param boxes each {x0, y0, z0, x1, y1, z1} in cell units; {@code full} hides the faces of neighbours. */
    record Look(int rgb, double[][] boxes, boolean full) {}

    Look look(String state);

    double[][] CUBE = {{0, 0, 0, 1, 1, 1}};

    /** Used when there is no game to ask (tests): a steady grey per block name, every block a cube. */
    BlockLooks PLAIN = state -> {
        int v = 90 + Math.floorMod(state.hashCode(), 110);
        boolean full = !state.contains("glass") && !state.contains("stairs") && !state.contains("wall") && !state.contains("door");
        return new Look(v << 16 | v << 8 | (v + 6), CUBE, full);
    };
}

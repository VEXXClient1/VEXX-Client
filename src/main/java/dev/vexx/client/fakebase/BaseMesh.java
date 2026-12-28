package dev.vexx.client.fakebase;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The faces of a layout once it has been mirrored and turned, around an origin at the minimum corner of its
 * footprint. Faces hidden between two solid blocks are left out.
 */
public final class BaseMesh {
    /** One face: corners, the outward normal, the block colour, how lit it is, and whether it is an edge line. */
    public record Quad(double[][] v, double nx, double ny, double nz, int rgb, double shade, boolean edge) {}

    public final List<Quad> quads;
    public final int width, height, depth, faces;

    private static final int[][] NORMALS = {{0, 1, 0}, {0, -1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    private static final double[] SHADES = {1.0, 0.5, 0.82, 0.82, 0.65, 0.65};
    private static final double INSET = 0.004, LINE = 0.035;

    private BaseMesh(List<Quad> quads, int faces, int width, int height, int depth) {
        this.quads = quads;
        this.faces = faces;
        this.width = width;
        this.height = height;
        this.depth = depth;
    }

    private static long key(int x, int y, int z) { return ((x + 512L) << 40) | ((y + 512L) << 20) | (z + 512L); }

    /** A cell position after mirroring (in x) and then {@code turns} quarter turns clockwise seen from above. */
    public static int[] turn(int x, int z, int sizeX, int sizeZ, int turns, boolean mirror) {
        if (mirror) x = sizeX - 1 - x;
        return switch (turns & 3) {
            case 1 -> new int[]{sizeZ - 1 - z, x};
            case 2 -> new int[]{sizeX - 1 - x, sizeZ - 1 - z};
            case 3 -> new int[]{z, sizeX - 1 - x};
            default -> new int[]{x, z};
        };
    }

    private static double[] turnBox(double[] b, int turns, boolean mirror) {
        double x0 = b[0], z0 = b[2], x1 = b[3], z1 = b[5];
        if (mirror) { double t = x0; x0 = 1 - x1; x1 = 1 - t; }
        for (int i = 0; i < (turns & 3); i++) { // (x, z) -> (1 - z, x)
            double nx0 = 1 - z1, nx1 = 1 - z0;
            z0 = x0; z1 = x1; x0 = nx0; x1 = nx1;
        }
        return new double[]{x0, b[1], z0, x1, b[4], z1};
    }

    /** @param layers only the lowest this many layers are shown. */
    public static BaseMesh build(BaseLayout layout, BlockLooks looks, int turns, boolean mirror, int layers, boolean edges) {
        record Cell(int x, int y, int z, BlockLooks.Look look) {}
        List<Cell> cells = new ArrayList<>();
        Set<Long> solid = new HashSet<>(), filled = new HashSet<>();
        for (BaseLayout.Block b : layout.blocks) {
            if (b.y() >= layers) continue;
            BlockLooks.Look look = looks.look(b.state());
            if (look == null) continue;
            int[] p = turn(b.x(), b.z(), layout.sizeX, layout.sizeZ, turns, mirror);
            cells.add(new Cell(p[0], b.y(), p[1], look));
            filled.add(key(p[0], b.y(), p[1]));
            if (look.full()) solid.add(key(p[0], b.y(), p[1]));
        }
        List<Quad> quads = new ArrayList<>();
        int faces = 0;
        for (Cell c : cells) {
            for (double[] raw : c.look.boxes()) {
                double[] b = turnBox(raw, turns, mirror);
                for (int f = 0; f < 6; f++) {
                    int[] n = NORMALS[f];
                    int axis = n[0] != 0 ? 0 : n[1] != 0 ? 1 : 2;
                    boolean positive = n[axis] > 0;
                    double plane = b[positive ? axis + 3 : axis];
                    boolean flush = positive ? plane > 0.999 : plane < 0.001;
                    if (flush && solid.contains(key(c.x + n[0], c.y + n[1], c.z + n[2]))) continue;
                    double[] lo = {c.x + b[0], c.y + b[1], c.z + b[2]}, hi = {c.x + b[3], c.y + b[4], c.z + b[5]};
                    double at = positive ? hi[axis] - INSET : lo[axis] + INSET;
                    int u = (axis + 1) % 3, v = (axis + 2) % 3;
                    quads.add(new Quad(rect(axis, at, u, v, lo[u], lo[v], hi[u], hi[v]), n[0], n[1], n[2], c.look.rgb(), SHADES[f], false));
                    faces++;
                    if (!edges) continue;
                    // a line only where the surface ends, so a flat wall reads as one wall and not as a grid
                    double line = at + (positive ? 0.002 : -0.002);
                    for (int side = 0; side < 4; side++) {
                        int along = side < 2 ? u : v;
                        int step = side % 2 == 0 ? -1 : 1;
                        int[] next = {c.x, c.y, c.z};
                        next[along] += step;
                        boolean reaches = step < 0 ? b[along] < 0.001 : b[along + 3] > 0.999;
                        if (reaches && filled.contains(key(next[0], next[1], next[2]))) continue;
                        double u0 = lo[u], v0 = lo[v], u1 = hi[u], v1 = hi[v];
                        if (side == 0) u1 = u0 + LINE;
                        else if (side == 1) u0 = u1 - LINE;
                        else if (side == 2) v1 = v0 + LINE;
                        else v0 = v1 - LINE;
                        quads.add(new Quad(rect(axis, line, u, v, u0, v0, u1, v1), n[0], n[1], n[2], 0xD8D8E0, 1.0, true));
                    }
                }
            }
        }
        boolean sideways = (turns & 1) == 1;
        return new BaseMesh(quads, faces, sideways ? layout.sizeZ : layout.sizeX, layout.sizeY, sideways ? layout.sizeX : layout.sizeZ);
    }

    private static double[][] rect(int axis, double at, int u, int v, double u0, double v0, double u1, double v1) {
        double[][] out = new double[4][3];
        double[][] uv = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        for (int i = 0; i < 4; i++) {
            out[i][axis] = at;
            out[i][u] = uv[i][0];
            out[i][v] = uv[i][1];
        }
        return out;
    }
}

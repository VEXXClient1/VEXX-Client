package dev.vexx.client.fakebase;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    private static final int LINE_RGB = 0xD8D8E0;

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
        Set<Long> solid = new HashSet<>();
        Map<Long, BlockLooks.Look> filled = new HashMap<>();
        Map<String, BlockLooks.Look> byState = new HashMap<>(); // one object per state, so equal neighbours compare equal
        for (BaseLayout.Block b : layout.blocks) {
            if (b.y() >= layers) continue;
            BlockLooks.Look look = byState.computeIfAbsent(b.state(), looks::look);
            if (look == null) continue;
            int[] p = turn(b.x(), b.z(), layout.sizeX, layout.sizeZ, turns, mirror);
            cells.add(new Cell(p[0], b.y(), p[1], look));
            filled.put(key(p[0], b.y(), p[1]), look);
            if (look.full()) solid.add(key(p[0], b.y(), p[1]));
        }
        List<Quad> quads = new ArrayList<>();
        // whole block faces are gathered by plane and colour, and joined into big rectangles afterwards
        Map<Plane, BitSet[]> flats = new LinkedHashMap<>();
        Map<Line, BitSet> lines = new LinkedHashMap<>();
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
                    if (flush) {
                        long beside = key(c.x + n[0], c.y + n[1], c.z + n[2]);
                        // hidden by a solid neighbour, or inside a body of the same thing (glass, water)
                        if (solid.contains(beside) || (c.look.boxes().length == 1 && filled.get(beside) == c.look)) continue;
                    }
                    double[] lo = {c.x + b[0], c.y + b[1], c.z + b[2]}, hi = {c.x + b[3], c.y + b[4], c.z + b[5]};
                    double at = positive ? hi[axis] - INSET : lo[axis] + INSET;
                    int u = (axis + 1) % 3, v = (axis + 2) % 3;
                    int[] cell = {c.x, c.y, c.z};
                    faces++;
                    if (flush && b[u] < 0.001 && b[u + 3] > 0.999 && b[v] < 0.001 && b[v + 3] > 0.999) {
                        BitSet[] rows = flats.computeIfAbsent(new Plane(f, cell[axis], c.look.rgb()), k -> new BitSet[BaseLayout.MAX_SIDE]);
                        if (rows[cell[v]] == null) rows[cell[v]] = new BitSet();
                        rows[cell[v]].set(cell[u]);
                    } else {
                        quads.add(new Quad(rect(axis, at, u, v, lo[u], lo[v], hi[u], hi[v]), n[0], n[1], n[2], c.look.rgb(), SHADES[f], false));
                    }
                    if (!edges) continue;
                    // a line only where the surface ends, so a flat wall reads as one wall and not as a grid
                    double line = at + (positive ? 0.002 : -0.002);
                    for (int side = 0; side < 4; side++) {
                        int along = side < 2 ? u : v;
                        int step = side % 2 == 0 ? -1 : 1;
                        int[] next = cell.clone();
                        next[along] += step;
                        boolean reaches = step < 0 ? b[along] < 0.001 : b[along + 3] > 0.999;
                        if (reaches && filled.containsKey(key(next[0], next[1], next[2]))) continue;
                        double u0 = lo[u], v0 = lo[v], u1 = hi[u], v1 = hi[v];
                        if (side == 0) u1 = u0 + LINE;
                        else if (side == 1) u0 = u1 - LINE;
                        else if (side == 2) v1 = v0 + LINE;
                        else v0 = v1 - LINE;
                        // lines run across the side they close: along v for the u sides, along u for the v sides
                        int run = side < 2 ? v : u;
                        double across = side < 2 ? u0 : v0;
                        if (b[run] < 0.001 && b[run + 3] > 0.999) {
                            lines.computeIfAbsent(new Line(f, run, line, across), k -> new BitSet()).set(cell[run]);
                        } else {
                            quads.add(new Quad(rect(axis, line, u, v, u0, v0, u1, v1), n[0], n[1], n[2], LINE_RGB, 1.0, true));
                        }
                    }
                }
            }
        }
        flats.forEach((p, rows) -> join(quads, p, rows));
        lines.forEach((l, runs) -> {
            int[] n = NORMALS[l.face];
            int axis = n[0] != 0 ? 0 : n[1] != 0 ? 1 : 2, u = (axis + 1) % 3, v = (axis + 2) % 3;
            for (int from = runs.nextSetBit(0); from >= 0; from = runs.nextSetBit(runs.nextClearBit(from))) {
                int to = runs.nextClearBit(from);
                double[][] r = l.run == v ? rect(axis, l.at, u, v, l.across, from, l.across + LINE, to)
                        : rect(axis, l.at, u, v, from, l.across, to, l.across + LINE);
                quads.add(new Quad(r, n[0], n[1], n[2], LINE_RGB, 1.0, true));
            }
        });
        boolean sideways = (turns & 1) == 1;
        return new BaseMesh(quads, faces, sideways ? layout.sizeZ : layout.sizeX, layout.sizeY, sideways ? layout.sizeX : layout.sizeZ);
    }

    private record Plane(int face, int layer, int rgb) {}

    private record Line(int face, int run, double at, double across) {}

    /** Greedy joining: widen each run of cells along u, then stretch it along v while the next row has all of it. */
    private static void join(List<Quad> quads, Plane p, BitSet[] rows) {
        int[] n = NORMALS[p.face];
        int axis = n[0] != 0 ? 0 : n[1] != 0 ? 1 : 2, u = (axis + 1) % 3, v = (axis + 2) % 3;
        double at = n[axis] > 0 ? p.layer + 1 - INSET : p.layer + INSET;
        for (int y = 0; y < rows.length; y++) {
            if (rows[y] == null) continue;
            for (int from = rows[y].nextSetBit(0); from >= 0; from = rows[y].nextSetBit(from)) {
                int to = rows[y].nextClearBit(from), end = y + 1;
                while (end < rows.length && rows[end] != null && rows[end].nextClearBit(from) >= to) {
                    rows[end].clear(from, to);
                    end++;
                }
                rows[y].clear(from, to);
                quads.add(new Quad(rect(axis, at, u, v, from, y, to, end), n[0], n[1], n[2], p.rgb, SHADES[p.face], false));
            }
        }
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

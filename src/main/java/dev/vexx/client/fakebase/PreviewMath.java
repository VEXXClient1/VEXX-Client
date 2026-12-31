package dev.vexx.client.fakebase;

import java.util.ArrayList;
import java.util.List;

/** The geometry of the textured preview that needs no game: turning, faces, corner shadows and the frame. */
public final class PreviewMath {
    private PreviewMath() {}

    /** How far to shift after turning so the turned build still starts at its minimum corner. */
    public static double[] turnOffset(int sizeX, int sizeZ, int turns) {
        return switch (turns & 3) {
            case 1 -> new double[]{sizeZ, 0};
            case 2 -> new double[]{sizeX, sizeZ};
            case 3 -> new double[]{0, sizeX};
            default -> new double[]{0, 0};
        };
    }

    /** The rotation about the vertical axis, in radians, for quarter turns clockwise seen from above. */
    public static double turnAngle(int turns) { return -(turns & 3) * Math.PI / 2; }

    /** Turns a point in a block by quarter turns clockwise seen from above, about the block's middle. */
    public static void turnAboutCentre(float[] p, int turns) {
        for (int i = 0; i < (turns & 3); i++) {
            float x = p[0];
            p[0] = 1 - p[2];
            p[2] = x;
        }
    }

    /** Points the top of a block in another direction (0 down, 1 up, 2 north, 3 south, 4 west, 5 east). */
    public static void tipAboutCentre(float[] p, int direction) {
        float x = p[0], y = p[1], z = p[2];
        switch (direction) {
            case 0 -> { p[1] = 1 - y; p[2] = 1 - z; }
            case 2 -> { p[1] = z; p[2] = 1 - y; }
            case 3 -> { p[1] = 1 - z; p[2] = y; }
            case 4 -> { p[0] = 1 - y; p[1] = x; }
            case 5 -> { p[0] = y; p[1] = 1 - x; }
            default -> { }
        }
    }

    /** One face of a box, anticlockwise seen from outside. Direction order: down, up, north, south, west, east. */
    public static float[] face(int direction, float x0, float y0, float z0, float x1, float y1, float z1) {
        return switch (direction) {
            case 0 -> new float[]{x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1};
            case 1 -> new float[]{x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0};
            case 2 -> new float[]{x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0};
            case 3 -> new float[]{x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1};
            case 4 -> new float[]{x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1};
            default -> new float[]{x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0};
        };
    }

    public interface Solid {
        boolean at(int dx, int dy, int dz);
    }

    /**
     * How lit one corner of a full block face is, from the three blocks that touch that corner in front of the
     * face: the soft shadow the game shows where walls meet floors.
     *
     * @param axis 0, 1 or 2 for x, y or z: the axis the face points along.
     */
    public static float cornerLight(int axis, int nx, int ny, int nz, float px, float py, float pz, Solid solid) {
        int[] one = new int[3], two = new int[3], n = {nx, ny, nz};
        float[] p = {px, py, pz};
        int u = (axis + 1) % 3, v = (axis + 2) % 3;
        one[u] = p[u] > 0.5f ? 1 : -1;
        two[v] = p[v] > 0.5f ? 1 : -1;
        boolean a = solid.at(n[0] + one[0], n[1] + one[1], n[2] + one[2]);
        boolean b = solid.at(n[0] + two[0], n[1] + two[1], n[2] + two[2]);
        int shade = a && b ? 3 : (a ? 1 : 0) + (b ? 1 : 0)
                + (solid.at(n[0] + one[0] + two[0], n[1] + one[1] + two[1], n[2] + one[2] + two[2]) ? 1 : 0);
        return new float[]{1f, 0.82f, 0.68f, 0.56f}[shade];
    }

    /** Thin brackets at the eight corners of a box from the origin, as quads. */
    public static List<float[]> corners(int w, int h, int d, float thick) {
        List<float[]> quads = new ArrayList<>();
        float len = Math.max(0.5f, Math.min(4, Math.min(w, Math.min(h, d)) / 4f));
        for (int cx = 0; cx < 2; cx++)
            for (int cy = 0; cy < 2; cy++)
                for (int cz = 0; cz < 2; cz++) {
                    float x = cx * w, y = cy * h, z = cz * d;
                    float dx = cx == 0 ? len : -len, dy = cy == 0 ? len : -len, dz = cz == 0 ? len : -len;
                    bar(quads, x, y, z, x + dx, y, z, thick);
                    bar(quads, x, y, z, x, y + dy, z, thick);
                    bar(quads, x, y, z, x, y, z + dz, thick);
                }
        return quads;
    }

    private static void bar(List<float[]> quads, float ax, float ay, float az, float bx, float by, float bz, float t) {
        float x0 = Math.min(ax, bx) - t / 2, y0 = Math.min(ay, by) - t / 2, z0 = Math.min(az, bz) - t / 2;
        float x1 = Math.max(ax, bx) + t / 2, y1 = Math.max(ay, by) + t / 2, z1 = Math.max(az, bz) + t / 2;
        for (int d = 0; d < 6; d++) quads.add(face(d, x0, y0, z0, x1, y1, z1));
    }
}

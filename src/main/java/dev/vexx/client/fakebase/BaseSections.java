package dev.vexx.client.fakebase;

import dev.vexx.client.visual.BulkCosmetic;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A mesh cut into cubes of 16 blocks and packed into plain arrays. Each frame skips the cubes that are off screen,
 * draws the rest from far to near so that see-through faces mix correctly, and leaves out faces turned away.
 */
public final class BaseSections {
    private static final int SIZE = 16;
    /** Meshes with more quads than this stop drawing edge lines in cubes further away than {@link #LINE_REACH}. */
    public static final int LARGE = 8000;
    public static final double LINE_REACH = 48;

    private static final class Section {
        final float[] xyz;
        final int[] argb;
        /** Which way each quad faces (0..5 = +x -x +y -y +z -z) and where its plane is on that axis. */
        final byte[] facing;
        final float[] plane;
        /** Faces come first, edge lines after them. */
        final int faces;
        final double cx, cy, cz, radius;
        double distance;

        Section(List<BaseMesh.Quad> quads, int faces, int[] colours) {
            int n = quads.size();
            xyz = new float[n * 12];
            argb = colours;
            facing = new byte[n];
            plane = new float[n];
            this.faces = faces;
            double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
            for (int i = 0; i < n; i++) {
                BaseMesh.Quad q = quads.get(i);
                int axis = q.nx() != 0 ? 0 : q.ny() != 0 ? 1 : 2;
                boolean positive = q.nx() + q.ny() + q.nz() > 0;
                facing[i] = (byte) (axis * 2 + (positive ? 0 : 1));
                plane[i] = (float) q.v()[0][axis];
                for (int c = 0; c < 4; c++) {
                    // the game only shows a face wound anticlockwise as seen; corners run that way for + directions
                    double[] v = q.v()[positive ? c : 3 - c];
                    for (int a = 0; a < 3; a++) {
                        xyz[i * 12 + c * 3 + a] = (float) v[a];
                        lo[a] = Math.min(lo[a], v[a]);
                        hi[a] = Math.max(hi[a], v[a]);
                    }
                }
            }
            cx = (lo[0] + hi[0]) / 2;
            cy = (lo[1] + hi[1]) / 2;
            cz = (lo[2] + hi[2]) / 2;
            radius = Math.sqrt((hi[0] - lo[0]) * (hi[0] - lo[0]) + (hi[1] - lo[1]) * (hi[1] - lo[1]) + (hi[2] - lo[2]) * (hi[2] - lo[2])) / 2;
        }
    }

    private final Section[] sections;
    private final boolean large;

    /** @param colour the ARGB colour a quad is drawn in. */
    public BaseSections(BaseMesh mesh, java.util.function.ToIntFunction<BaseMesh.Quad> colour) {
        Map<Long, List<BaseMesh.Quad>> groups = new LinkedHashMap<>();
        for (BaseMesh.Quad q : mesh.quads) {
            double x = (q.v()[0][0] + q.v()[2][0]) / 2, y = (q.v()[0][1] + q.v()[2][1]) / 2, z = (q.v()[0][2] + q.v()[2][2]) / 2;
            long key = ((long) Math.floor(x / SIZE) << 40) | ((long) Math.floor(y / SIZE) << 20) | (long) Math.floor(z / SIZE);
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(q);
        }
        sections = new Section[groups.size()];
        int s = 0;
        for (List<BaseMesh.Quad> group : groups.values()) {
            group.sort(java.util.Comparator.comparing(BaseMesh.Quad::edge));
            int faces = 0;
            int[] colours = new int[group.size()];
            for (int i = 0; i < colours.length; i++) {
                colours[i] = colour.applyAsInt(group.get(i));
                if (!group.get(i).edge()) faces++;
            }
            sections[s++] = new Section(group, faces, colours);
        }
        large = mesh.quads.size() > LARGE;
    }

    public int count() { return sections.length; }

    /**
     * Sends what can be seen. The camera is given relative to the mesh's own origin.
     * @return how many quads were sent.
     */
    public int draw(double camX, double camY, double camZ, BulkCosmetic.View view, BulkCosmetic.QuadSink out) {
        for (Section s : sections) {
            double dx = s.cx - camX, dy = s.cy - camY, dz = s.cz - camZ;
            s.distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        java.util.Arrays.sort(sections, (a, b) -> Double.compare(b.distance, a.distance));
        float ox = (float) -camX, oy = (float) -camY, oz = (float) -camZ;
        float fx = (float) camX, fy = (float) camY, fz = (float) camZ;
        int sent = 0;
        for (Section s : sections) {
            if (view != null && s.distance > s.radius) {
                double along = ((s.cx - camX) * view.fx() + (s.cy - camY) * view.fy() + (s.cz - camZ) * view.fz()) / s.distance;
                double angle = Math.acos(Math.max(-1, Math.min(1, along)));
                if (angle > view.halfAngle() + Math.asin(s.radius / s.distance)) continue;
            }
            int n = large && s.distance - s.radius > LINE_REACH ? s.faces : s.argb.length;
            for (int i = 0; i < n; i++) {
                float p = s.plane[i];
                boolean seen = switch (s.facing[i]) {
                    case 0 -> fx > p;
                    case 1 -> fx < p;
                    case 2 -> fy > p;
                    case 3 -> fy < p;
                    case 4 -> fz > p;
                    default -> fz < p;
                };
                if (!seen) continue;
                out.quad(s.xyz, i * 12, ox, oy, oz, s.argb[i]);
                sent++;
            }
        }
        return sent;
    }
}

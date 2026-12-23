package dev.vexx.client.models;

import java.util.ArrayList;
import java.util.List;

/**
 * A character model made of boxes, in pixels (16 pixels = 1 block), feet at y = 0, front facing +Z,
 * the model's right arm at -X. Parts marked as limbs swing when the character walks.
 */
public final class ModelDef {
    public enum Limb { NONE, ARM_R, ARM_L, LEG_R, LEG_L }

    public enum Face {
        FRONT(0, 0, 1, new int[][]{{-1, 1, 1}, {1, 1, 1}, {1, -1, 1}, {-1, -1, 1}}),
        BACK(0, 0, -1, new int[][]{{1, 1, -1}, {-1, 1, -1}, {-1, -1, -1}, {1, -1, -1}}),
        RIGHT(1, 0, 0, new int[][]{{1, 1, 1}, {1, 1, -1}, {1, -1, -1}, {1, -1, 1}}),
        LEFT(-1, 0, 0, new int[][]{{-1, 1, -1}, {-1, 1, 1}, {-1, -1, 1}, {-1, -1, -1}}),
        TOP(0, 1, 0, new int[][]{{1, 1, 1}, {-1, 1, 1}, {-1, 1, -1}, {1, 1, -1}}),
        BOTTOM(0, -1, 0, new int[][]{{1, -1, -1}, {-1, -1, -1}, {-1, -1, 1}, {1, -1, 1}});

        public final int nx, ny, nz;
        /** Corners as seen from outside the face: top-left, top-right, bottom-right, bottom-left, as signs of the half sizes. */
        public final int[][] corners;

        Face(int nx, int ny, int nz, int[][] corners) {
            this.nx = nx;
            this.ny = ny;
            this.nz = nz;
            this.corners = corners;
        }
    }

    /** A coloured rectangle painted on a face (eyes, visors, belly...). u and v run 0..1 from the top-left as seen from outside. */
    public record Decal(Face face, double u0, double v0, double u1, double v1, int color) {}

    public static final class Part {
        public final String name;
        public final double cx, cy, cz, w, h, d;
        public final int color;
        public final Limb limb;
        public final List<Decal> decals = new ArrayList<>();
        /** Wing parts: side -1 or +1 (0 = not a wing), fan angle in degrees, and the root the part rotates about (model pixels). */
        public int wing;
        public double roll, px, py;

        Part(String name, double cx, double cy, double cz, double w, double h, double d, int color, Limb limb) {
            this.name = name;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.w = w;
            this.h = h;
            this.d = d;
            this.color = color;
            this.limb = limb;
        }

        public Part decal(Face f, double u0, double v0, double u1, double v1, int color) {
            decals.add(new Decal(f, u0, v0, u1, v1, color));
            return this;
        }

        /** Height of the swing pivot: the shoulder or hip. */
        public double pivotY() { return cy + h / 2; }
    }

    public final String id, name, description;
    public final List<Part> parts;

    ModelDef(String id, String name, String description, List<Part> parts) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.parts = List.copyOf(parts);
    }

    /** Height of the tallest point, in blocks. */
    public double heightBlocks() {
        double top = 0;
        for (Part p : parts) top = Math.max(top, p.cy + p.h / 2);
        return top / 16.0;
    }

    /** Builds models part by part. */
    public static final class Builder {
        private final String id, name, description;
        private final List<Part> parts = new ArrayList<>();

        Builder(String id, String name, String description) {
            this.id = id;
            this.name = name;
            this.description = description;
        }

        public Part box(String n, double cx, double cy, double cz, double w, double h, double d, int color) {
            Part p = new Part(n, cx, cy, cz, w, h, d, color, Limb.NONE);
            parts.add(p);
            return p;
        }

        public Part limb(String n, Limb l, double cx, double cy, double cz, double w, double h, double d, int color) {
            Part p = new Part(n, cx, cy, cz, w, h, d, color, l);
            parts.add(p);
            return p;
        }

        /** A wing feather: a box whose inner end sits at the root and which fans out at rollDeg; the wing flaps about the root. side is +1 (model left, +X) or -1. */
        public Part feather(String n, int side, double rootX, double rootY, double rootZ, double length, double thick, double depth, double rollDeg, int color) {
            Part p = new Part(n, rootX + side * length / 2, rootY, rootZ, length, thick, depth, color, Limb.NONE);
            p.wing = side;
            p.roll = rollDeg;
            p.px = rootX;
            p.py = rootY;
            parts.add(p);
            return p;
        }

        /** The standard two-armed, two-legged body, 32 pixels tall. */
        public Builder humanoid(int head, int body, int arms, int legs) {
            box("head", 0, 28, 0, 8, 8, 8, head);
            box("body", 0, 18, 0, 8, 12, 4, body);
            limb("right arm", Limb.ARM_R, -6, 18, 0, 4, 12, 4, arms);
            limb("left arm", Limb.ARM_L, 6, 18, 0, 4, 12, 4, arms);
            limb("right leg", Limb.LEG_R, -2, 6, 0, 4, 12, 4, legs);
            limb("left leg", Limb.LEG_L, 2, 6, 0, 4, 12, 4, legs);
            return this;
        }

        public Builder drop(String n) {
            parts.removeIf(p -> p.name.equals(n));
            return this;
        }

        public Part part(String n) {
            for (Part p : parts) if (p.name.equals(n)) return p;
            throw new IllegalArgumentException(n);
        }

        public ModelDef build() { return new ModelDef(id, name, description, parts); }
    }

    public static Builder builder(String id, String name, String description) { return new Builder(id, name, description); }
}

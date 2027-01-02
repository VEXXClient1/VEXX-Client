package dev.vexx.client.modules.visuals;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.fakebase.BaseLayout;
import dev.vexx.client.fakebase.BaseMesh;
import dev.vexx.client.fakebase.BaseStore;
import dev.vexx.client.fakebase.BlockLooks;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.Projector;
import dev.vexx.client.fakebase.BaseSections;
import dev.vexx.client.visual.BulkCosmetic;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Shows a saved structure in the world as a see-through picture. It only ever reads the world (to save a layout);
 * nothing is placed, broken or sent to the server, so nobody else can see it.
 */
public final class FakeBase extends Module implements BulkCosmetic, Overlay, Previewable {
    /** What the module needs to know from the game. Every method only reads. */
    public interface World {
        /** {x, y, z, yaw} of your player, or null outside a world. */
        double[] player();
        /** The block you are looking at within reach, or null. */
        int[] lookedAt();
        /** The block state as text, or null for air. */
        String stateAt(int x, int y, int z);
        boolean loaded(int x, int y, int z);
        /** Tells worlds and dimensions apart. */
        String worldId();
    }

    // buttons first, so that they are in view when the settings open
    private final Setting.Action placement = add(new Setting.Action("Placement", "Put the base in front of you, facing you.", i -> placeHere(), "Place here"));
    private final Setting.Action moving = add(new Setting.Action("Move", "One block at a time, relative to the way you face.", i -> {
            switch (i) {
                case 0 -> move(1, 0);
                case 1 -> move(-1, 0);
                case 2 -> move(0, -1);
                default -> move(0, 1);
            }
        }, "Away", "Closer", "Left", "Right"));
    private final Setting.Action height = add(new Setting.Action("Height", "Raise or lower by one block.", i -> raise(i == 0 ? 1 : -1), "Up", "Down"));
    private final Setting.Action turning = add(new Setting.Action("Turn", "Quarter turns.", i -> turn(i == 0 ? -1 : 1), "Turn left", "Turn right"));
    private final Setting.Action saving = add(new Setting.Action("Save from world", "Look at one corner and press Corner 1, then the opposite corner and Corner 2, then Save.", i -> {
            if (i < 2) markCorner(i); else saveSelection();
        }, "Corner 1", "Corner 2", "Save"));
    private final Setting.Action stepping = add(new Setting.Action("Layout", "Step through your layouts, or right-click the module to see them all.", i -> step(i == 0 ? -1 : 1), "Previous", "Next"));

    public final Setting.Num opacity = add(new Setting.Num("Opacity", "How solid the preview looks. 100 is as solid as real blocks.", 100, 15, 100, 5));
    public final Setting.Mode style = add(new Setting.Mode("Style", "Real block textures, textures you can see into, or plain flat colours.",
            "Textured", "Textured", "Textured see-through", "Flat colours"));
    public final Setting.Bool outlines = add(new Setting.Bool("Block outlines", "Silver lines along block edges in the textured styles.", false));
    public final Setting.Bool frame = add(new Setting.Bool("Corner frame", "Silver brackets at the corners of the whole build, so it is clearly a preview.", true));
    public final Setting.Mode tint = add(new Setting.Mode("Tint", "Block colours, or a plain silver hologram.", "Block colours", "Block colours", "Silver hologram"));
    public final Setting.Bool edges = add(new Setting.Bool("Edge lines", "Light lines along the edges in the flat colour style.", true));
    public final Setting.Num layers = add(new Setting.Num("Layers shown", "Show only the lowest layers, to see inside.", BaseLayout.MAX_SIDE, 1, BaseLayout.MAX_SIDE, 1));
    public final Setting.Mode rotation = add(new Setting.Mode("Rotation", "Which way the base faces.", "0", "0", "90", "180", "270"));
    public final Setting.Bool mirror = add(new Setting.Bool("Mirror", "Flip the layout left to right.", false));
    public final Setting.Num heightOffset = add(new Setting.Num("Height offset", "Raise or lower the preview.", 0, -128, 128, 1));
    public final Setting.Bool keys = add(new Setting.Bool("Adjust with keys", "With no menu open: arrows move it, Page Up and Page Down change its height, Home turns it.", false));
    public final Setting.Bool label = add(new Setting.Bool("Show label", "A small reminder on screen that the base is only a preview.", true));

    /** Screen areas the HUD took last frame, as {x, y, w, h}; the preview reminder moves below them. */
    public java.util.function.Supplier<List<float[]>> occupied = List::of;
    public final BaseStore store = new BaseStore();
    private World world;
    private BlockLooks looks = BlockLooks.PLAIN;

    private String layoutName = "Starter house";
    private boolean placed;
    private int anchorX, anchorY, anchorZ;
    private String anchorWorld = "";
    private final int[][] corners = new int[2][];
    private String status = "";
    private long statusUntil;

    private BaseMesh mesh;
    private String meshKey = "";
    private BaseSections sections;
    /** Faces of the preview drawn in the last frame, for the tests. */
    public volatile int lastFaces;

    public FakeBase() {
        super("fake_base", "Fake Base", "Shows a saved base as a see-through picture only you can see. No blocks are placed. Right-click for layouts.",
                Restriction.NONE, Category.VISUALS);
        outlines.showWhen(this::textured);
        edges.showWhen(() -> !textured());
    }

    /** What the game needs to draw the textured preview: where its minimum corner is and how to show it. */
    public record TexturedView(BaseLayout layout, int x, int y, int z, int turns, boolean mirror, int layers,
                               float alpha, boolean seeThrough, boolean outlines, boolean frame) {}

    /** Whether textures are used: the silver hologram and the flat style are drawn the old way. */
    public boolean textured() { return !style.get().equals("Flat colours") && !tint.get().equals("Silver hologram"); }

    /** Null while there is nothing textured to draw. */
    public TexturedView texturedView() {
        if (!isEnabled() || !textured() || !placed || world == null || !anchorWorld.equals(world.worldId())) return null;
        int[] o = origin();
        return new TexturedView(current(), o[0], o[1], o[2], turns(), mirror.get(), (int) Math.round(layers.get()),
                (float) (opacity.get() / 100.0), style.get().equals("Textured see-through"), outlines.get(), frame.get());
    }

    // ---- wiring ----

    public void connect(World w, BlockLooks blockLooks, Path folder) {
        world = w;
        looks = blockLooks;
        mesh = null;
        if (folder != null) {
            store.open(folder);
            loadPlacement();
        }
    }

    // ---- placement ----

    /** How block states are being drawn: the game's own shapes and colours once connected. */
    public BlockLooks looks() { return looks; }

    public String layout() { return layoutName; }
    public boolean placed() { return placed; }
    public int[] anchor() { return new int[]{anchorX, anchorY, anchorZ}; }
    public String status() { return status; }
    public int turns() { return Integer.parseInt(rotation.get()) / 90; }

    private BaseLayout current() {
        BaseLayout b = store.get(layoutName);
        return b != null ? b : store.get(store.names().get(0));
    }

    public void choose(String name) {
        if (store.get(name) == null) return;
        layoutName = name;
        savePlacement();
        say("Layout: " + name);
    }

    private void step(int by) {
        List<String> n = store.names();
        choose(n.get(Math.floorMod(n.indexOf(current().name) + by, n.size())));
    }

    /** Quarter turns clockwise (seen from above) from facing +Z. */
    private static int facing(double yaw) { return Math.floorMod((int) Math.round(yaw / 90.0), 4); }

    private static final int[][] AHEAD = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};

    public void placeHere() {
        double[] p = world == null ? null : world.player();
        if (p == null) { say("Join a world first"); return; }
        int q = facing(p[3]);
        BaseLayout b = current();
        int reach = b.sizeZ / 2 + 3; // turned to face you, its depth always runs away from you
        anchorX = (int) Math.floor(p[0]) + AHEAD[q][0] * reach;
        anchorY = (int) Math.floor(p[1] + 0.01);
        anchorZ = (int) Math.floor(p[2]) + AHEAD[q][1] * reach;
        anchorWorld = world.worldId();
        rotation.set(Integer.toString(q * 90));
        heightOffset.set(0.0);
        placed = true;
        savePlacement();
        say("Placed in front of you");
    }

    /** @param ahead blocks away from you; @param right blocks to your right. */
    public void move(int ahead, int right) {
        double[] p = world == null ? null : world.player();
        if (p == null || !placed) return;
        int[] f = AHEAD[facing(p[3])];
        anchorX += f[0] * ahead - f[1] * right;
        anchorZ += f[1] * ahead + f[0] * right;
        savePlacement();
    }

    public void raise(int by) { heightOffset.set(heightOffset.get() + by); }

    public void turn(int quarters) { rotation.set(Integer.toString(Math.floorMod(turns() + quarters, 4) * 90)); }

    // ---- saving from the world (reads only) ----

    public void markCorner(int which) {
        double[] p = world == null ? null : world.player();
        if (p == null) { say("Join a world first"); return; }
        int[] at = world.lookedAt();
        if (at == null) at = new int[]{(int) Math.floor(p[0]), (int) Math.floor(p[1] + 0.01), (int) Math.floor(p[2])};
        corners[which] = at;
        say("Corner " + (which + 1) + " at " + at[0] + ", " + at[1] + ", " + at[2]);
    }

    public void saveSelection() {
        if (world == null || corners[0] == null || corners[1] == null) { say("Set both corners first"); return; }
        int[] a = corners[0], b = corners[1];
        int[] lo = new int[3], hi = new int[3];
        for (int i = 0; i < 3; i++) {
            lo[i] = Math.min(a[i], b[i]);
            hi[i] = Math.max(a[i], b[i]);
            if ((long) hi[i] - lo[i] >= BaseLayout.MAX_SIDE) { say("Too big: at most " + BaseLayout.MAX_SIDE + " blocks a side"); return; }
        }
        List<BaseLayout.Block> blocks = new ArrayList<>();
        for (int x = lo[0]; x <= hi[0]; x++) {
            for (int y = lo[1]; y <= hi[1]; y++) {
                for (int z = lo[2]; z <= hi[2]; z++) {
                    if (!world.loaded(x, y, z)) { say("Part of that area is not loaded"); return; }
                    String s = world.stateAt(x, y, z);
                    if (s == null) continue;
                    if (blocks.size() == BaseLayout.MAX_BLOCKS) { say("Too many blocks: at most " + BaseLayout.MAX_BLOCKS); return; }
                    blocks.add(new BaseLayout.Block(x, y, z, s));
                }
            }
        }
        if (blocks.isEmpty()) { say("Nothing but air in there"); return; }
        BaseLayout made = new BaseLayout(store.freeName(), blocks);
        try {
            store.save(made);
        } catch (IOException ex) {
            say("Could not save: " + ex.getMessage());
            return;
        }
        layoutName = made.name;
        savePlacement();
        say("Saved " + made.name + " (" + blocks.size() + " blocks)");
    }

    private void say(String text) {
        status = text;
        statusUntil = System.currentTimeMillis() + 4000;
    }

    private void savePlacement() {
        if (store.folder() == null) return;
        JsonObject o = new JsonObject();
        o.addProperty("layout", layoutName);
        o.addProperty("placed", placed);
        o.addProperty("x", anchorX);
        o.addProperty("y", anchorY);
        o.addProperty("z", anchorZ);
        o.addProperty("world", anchorWorld);
        try {
            Files.createDirectories(store.folder());
            Files.writeString(store.folder().resolve("placement.json"), new Gson().toJson(o), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            say("Could not remember the position");
        }
    }

    private void loadPlacement() {
        Path f = store.folder().resolve("placement.json");
        if (!Files.isRegularFile(f)) return;
        try {
            JsonObject o = new Gson().fromJson(Files.readString(f, StandardCharsets.UTF_8), JsonObject.class);
            layoutName = o.get("layout").getAsString();
            placed = o.get("placed").getAsBoolean();
            anchorX = o.get("x").getAsInt();
            anchorY = o.get("y").getAsInt();
            anchorZ = o.get("z").getAsInt();
            anchorWorld = o.get("world").getAsString();
        } catch (IOException | RuntimeException ex) {
            placed = false;
        }
    }

    // ---- drawing ----

    /** The world position of the preview's lowest north-west cell. */
    public int[] origin() {
        BaseLayout b = current();
        boolean sideways = (turns() & 1) == 1;
        int w = sideways ? b.sizeZ : b.sizeX, d = sideways ? b.sizeX : b.sizeZ;
        return new int[]{anchorX - w / 2, anchorY + heightOffset.getInt(), anchorZ - d / 2};
    }

    private BaseMesh mesh() {
        BaseLayout b = current();
        String key = System.identityHashCode(b) + " " + turns() + " " + mirror.get() + " " + layers.getInt() + " " + edges.get();
        if (mesh == null || !key.equals(meshKey)) {
            mesh = BaseMesh.build(b, looks, turns(), mirror.get(), layers.getInt(), edges.get());
            meshKey = key;
            sections = null;
        }
        return mesh;
    }

    private String faceKey = "";

    private void buildSections(BaseMesh m) {
        String key = meshKey + " " + opacity.get() + " " + tint.get();
        if (sections != null && key.equals(faceKey)) return;
        faceKey = key;
        double alpha = opacity.get() / 100.0;
        boolean silver = tint.get().equals("Silver hologram");
        sections = new BaseSections(m, q -> {
            int rgb = silver && !q.edge() ? 0xAEB4C2 : q.rgb();
            int r = (int) (((rgb >> 16) & 255) * q.shade()), g = (int) (((rgb >> 8) & 255) * q.shade()), bl = (int) ((rgb & 255) * q.shade());
            int a = (int) Math.round(255 * (q.edge() ? Math.min(0.9, alpha + 0.35) : alpha));
            return a << 24 | r << 16 | g << 8 | bl;
        });
    }

    @Override
    public void emitBulk(GameSnapshot g, BulkCosmetic.View view, BulkCosmetic.QuadSink out) {
        lastFaces = 0;
        if (!g.inWorld() || !isEnabled()) return;
        if (!placed) placeHere();
        if (!placed || world == null || !anchorWorld.equals(world.worldId())) return;
        if (textured()) return; // the game side draws it from texturedView()
        int[] o = origin();
        BaseMesh m = mesh();
        double dx = g.camX() - (o[0] + m.width / 2.0), dz = g.camZ() - (o[2] + m.depth / 2.0);
        if (dx * dx + dz * dz > 256 * 256) return;
        buildSections(m);
        lastFaces = sections.draw(g.camX() - o[0], g.camY() - o[1], g.camZ() - o[2], view, out);
    }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector projector, int sw, int sh) {
        if (!g.inWorld()) return;
        String text = null;
        if (label.get()) {
            boolean elsewhere = world != null && placed && !anchorWorld.equals(world.worldId());
            text = elsewhere ? "Fake Base: placed in another world. Press Place here." : "PREVIEW ONLY: " + current().name + " is not real blocks";
        }
        if (System.currentTimeMillis() < statusUntil) text = status;
        if (text == null) return;
        float w = r.textWidth(text, 0.8f) + 16, x = (sw - w) / 2f;
        float y = clearOf(occupied.get(), x, w, 15);
        r.fillRoundRect(x, y, w, 15, 5, 0xB00D0D0E);
        r.strokeRoundRect(x, y, w, 15, 5, 1, 0x80B8B8C0);
        r.drawText(text, x + 8, y + (15 - r.lineHeight(0.8f)) / 2f, 0xFFEDEDEF, 0.8f);
    }

    /** The highest place from the top of the screen where a bar of this size touches none of the areas. */
    public static float clearOf(List<float[]> areas, float x, float w, float h) {
        float y = 4;
        for (boolean moved = true; moved; ) {
            moved = false;
            for (float[] a : areas) {
                if (a[2] > 0 && x < a[0] + a[2] && x + w > a[0] && y < a[1] + a[3] && y + h > a[1]) {
                    y = a[1] + a[3] + 3;
                    moved = true;
                }
            }
        }
        return y;
    }

    @Override protected void onDisable() {
        lastFaces = 0;
        sections = null;
        mesh = null;
    }

    // ---- the layout gallery ----

    private record Card(BaseLayout layout, int turn, float w, float h, float[] xy, int[] argb) {}

    private static final int STEPS = 120, KEPT_QUADS = 200_000, THUMBNAIL_BLOCKS = 1500;
    private float lastPrepared = -1;
    private final java.util.HashMap<String, Card[]> cards = new java.util.HashMap<>();
    private final java.util.HashMap<String, BaseMesh> cardMeshes = new java.util.HashMap<>();

    @Override public String previewTitle() { return "Fake Base layouts"; }

    @Override public List<Previewable.Item> previewItems() {
        List<Previewable.Item> items = new ArrayList<>();
        for (String n : store.names()) {
            BaseLayout b = store.get(n);
            items.add(new Previewable.Item(n, n, b.blocks.size() + " blocks, " + b.sizeX + " x " + b.sizeY + " x " + b.sizeZ));
        }
        return items;
    }

    @Override public String previewSelected() { return current().name; }
    @Override public void previewChoose(String id) { choose(id); }
    @Override public boolean enableOnChoose() { return true; }

    @Override public void releasePreviews() {
        cards.clear();
        cardMeshes.clear();
        lastPrepared = -1;
    }

    /** A slowly turning model, seen from above at an angle. */
    @Override public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        r.fillGradientV(x, y, w, h, 0xFF1C1D22, 0xFF08080A);
        BaseLayout b = store.get(item.id());
        if (b == null) return;
        int turn = Math.floorMod((int) (seconds * 20), STEPS); // 3 degree steps
        BaseMesh mesh = cardMeshes.get(item.id());
        if (mesh == null) {
            // big schematics take a moment each, so only one is prepared per frame, from a coarser copy
            if (seconds == lastPrepared) return;
            lastPrepared = seconds;
            cardMeshes.put(item.id(), mesh = BaseMesh.build(b.thumbnail(THUMBNAIL_BLOCKS), looks, 0, false, BaseLayout.MAX_SIDE, false));
        }
        // one whole turn is 120 pictures; small models keep them all, so after the first turn nothing is rebuilt
        int keep = mesh.quads.size() * STEPS <= KEPT_QUADS ? STEPS : 1;
        Card[] steps = cards.get(item.id());
        if (steps == null || steps.length != keep) cards.put(item.id(), steps = new Card[keep]);
        Card c = steps[turn % keep];
        if (c == null || c.layout() != b || c.turn() != turn || c.w() != w || c.h() != h) steps[turn % keep] = c = picture(b, mesh, turn, w, h);
        float[] xy = c.xy().clone();
        for (int i = 0; i < xy.length; i += 2) {
            xy[i] += x;
            xy[i + 1] += y;
        }
        r.pushClip(x, y, w, h);
        r.fillQuads(xy, c.argb(), c.argb().length);
        r.popClip();
    }

    private static Card picture(BaseLayout b, BaseMesh m, int turn, float w, float h) {
        double yaw = turn * 2 * Math.PI / STEPS, cos = Math.cos(yaw), sin = Math.sin(yaw), pc = Math.cos(0.6), ps = Math.sin(0.6);
        double radius = Math.hypot(m.width, m.depth) / 2.0;
        double scale = Math.min(w / (radius * 2.1), h / (radius * 2 * ps + m.height * pc + 1));
        int total = m.quads.size(), seen = 0;
        float[] pts = new float[total * 8];
        int[] colours = new int[total];
        long[] order = new long[total]; // depth in the high half, quad number in the low half: sorts without objects
        for (BaseMesh.Quad q : m.quads) {
            double nz = q.nx() * sin + q.nz() * cos;
            if (-nz * pc + q.ny() * ps <= 0) continue; // turned away
            double depth = 0;
            for (int i = 0; i < 4; i++) {
                double px = q.v()[i][0] - m.width / 2.0, py = q.v()[i][1] - m.height / 2.0, pz = q.v()[i][2] - m.depth / 2.0;
                double rx = px * cos - pz * sin, rz = px * sin + pz * cos;
                pts[seen * 8 + i * 2] = (float) (w / 2 + rx * scale);
                pts[seen * 8 + i * 2 + 1] = (float) (h / 2 - (py * pc + rz * ps) * scale);
                depth += rz * pc - py * ps;
            }
            int rgb = q.rgb();
            colours[seen] = 0xFF000000 | (int) (((rgb >> 16) & 255) * q.shade()) << 16 | (int) (((rgb >> 8) & 255) * q.shade()) << 8 | (int) ((rgb & 255) * q.shade());
            order[seen] = ((long) (int) Math.round(-depth * 4096) << 32) | seen;
            seen++;
        }
        java.util.Arrays.sort(order, 0, seen);
        float[] xy = new float[seen * 8];
        int[] argb = new int[seen];
        for (int i = 0; i < seen; i++) {
            int from = (int) order[i];
            System.arraycopy(pts, from * 8, xy, i * 8, 8);
            argb[i] = colours[from];
        }
        return new Card(b, turn, w, h, xy, argb);
    }
}

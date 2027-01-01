import dev.vexx.client.core.ConfigManager;
import dev.vexx.client.core.Setting;
import dev.vexx.client.fakebase.*;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.modules.ModuleRegistry;
import dev.vexx.client.modules.visuals.FakeBase;
import dev.vexx.client.visual.WorldCosmetic;
import java.nio.file.*;
import java.util.*;

public class FakeBaseTest {
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }

    static final class Fake implements FakeBase.World {
        double[] me = {100.5, 64, 200.5, 0};
        final Map<String, String> blocks = new HashMap<>();
        int[] looked;
        String id = "one";
        boolean loaded = true;
        public double[] player() { return me; }
        public int[] lookedAt() { return looked; }
        public String stateAt(int x, int y, int z) { return blocks.get(x + "," + y + "," + z); }
        public boolean loaded(int x, int y, int z) { return loaded; }
        public String worldId() { return id; }
    }

    static GameSnapshot at(double x, double y, double z) {
        return new GameSnapshot(true, true, x, y, z, 0f, 0f, 70f, x, y, z, 60, 0, 6000, false, false, 1000, List.of());
    }

    static void press(FakeBase m, String row, int button) {
        for (Setting<?> s : m.settings()) if (s.name.equals(row)) ((Setting.Action) s).press(button);
    }

    public static void main(String[] args) throws Exception {
        for (BaseLayout b : BuiltInBases.all()) {
            BaseLayout again = BaseLayout.fromJson(b.toJson());
            check("Base: " + b.name + " survives saving (" + b.blocks.size() + " blocks)", again.blocks.equals(b.blocks) && again.name.equals(b.name));
        }
        check("Base: the old name of the chain block is translated",
                Litematic.read("old", schematic(new int[]{1, 1, 1}, new int[]{0, 0, 0}, new int[]{1, 1, 1}, new int[]{2, 0, 0}, "minecraft:chain")).blocks.stream()
                        .anyMatch(b -> b.state().startsWith("minecraft:iron_chain")));
        boolean refused = false;
        try { new BaseLayout("big", List.of(new BaseLayout.Block(0, 0, 0, "a"), new BaseLayout.Block(200, 0, 0, "a"))); }
        catch (IllegalArgumentException e) { refused = true; }
        check("Base: an oversized layout is refused", refused);

        int[] p = {0, 0};
        for (int i = 0; i < 4; i++) p = BaseMesh.turn(p[0], p[1], i % 2 == 0 ? 5 : 3, i % 2 == 0 ? 3 : 5, 1, false);
        check("Base: four quarter turns come back to the start", p[0] == 0 && p[1] == 0);
        check("Base: mirroring swaps left and right", BaseMesh.turn(0, 1, 5, 3, 0, true)[0] == 4);
        BaseLayout two = new BaseLayout("two", List.of(new BaseLayout.Block(0, 0, 0, "minecraft:stone"), new BaseLayout.Block(1, 0, 0, "minecraft:stone")));
        check("Base: faces between two solid blocks are left out", BaseMesh.build(two, BlockLooks.PLAIN, 0, false, 48, false).faces == 10);
        BaseMesh side = BaseMesh.build(two, BlockLooks.PLAIN, 1, false, 48, false);
        check("Base: a turned layout swaps width and depth", side.width == 1 && side.depth == 2);
        BaseLayout house = BuiltInBases.all().get(0);
        check("Base: showing fewer layers shows fewer faces", BaseMesh.build(house, BlockLooks.PLAIN, 0, false, 2, false).faces
                < BaseMesh.build(house, BlockLooks.PLAIN, 0, false, 48, false).faces);

        // the geometry behind the textured preview
        boolean agree = true;
        for (int t = 0; t < 4; t++) {
            double[] o = PreviewMath.turnOffset(5, 3, t);
            double a = PreviewMath.turnAngle(t);
            for (int x = 0; x < 5; x++)
                for (int z = 0; z < 3; z++) {
                    double cx = x + 0.5, cz = z + 0.5;
                    double px = o[0] + cx * Math.cos(a) + cz * Math.sin(a), pz = o[1] - cx * Math.sin(a) + cz * Math.cos(a);
                    int[] c = BaseMesh.turn(x, z, 5, 3, t, false);
                    agree &= (int) Math.floor(px) == c[0] && (int) Math.floor(pz) == c[1];
                }
        }
        check("Base: turning the textured preview puts every block where the flat one does", agree);
        int[][] normals = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        boolean outward = true;
        for (int d = 0; d < 6; d++) {
            float[] f = PreviewMath.face(d, 0, 0, 0, 1, 1, 1);
            float ux = f[3] - f[0], uy = f[4] - f[1], uz = f[5] - f[2], vx = f[6] - f[0], vy = f[7] - f[1], vz = f[8] - f[2];
            outward &= (uy * vz - uz * vy) * normals[d][0] + (uz * vx - ux * vz) * normals[d][1] + (ux * vy - uy * vx) * normals[d][2] > 0;
        }
        check("Base: all six faces of a box face outwards", outward);
        float open = PreviewMath.cornerLight(1, 0, 1, 0, 0, 1, 0, (dx, dy, dz) -> false);
        float walled = PreviewMath.cornerLight(1, 0, 1, 0, 0, 1, 0, (dx, dy, dz) -> dx == -1 || dz == -1);
        check("Base: inside corners are darker than open ones (" + open + ", " + walled + ")", open == 1f && walled < 0.6f);
        check("Base: the corner frame has three bars at each corner", PreviewMath.corners(8, 8, 8, 0.06f).size() == 8 * 3 * 6);

        Path dir = Files.createTempDirectory("bases");
        Fake w = new Fake();
        ModuleRegistry reg = new ModuleRegistry();
        FakeBase base = reg.fakeBase;
        check("Base: textures are used unless the flat style or the silver hologram is chosen", base.textured() && base.texturedView() == null);
        base.style.set("Flat colours"); // what follows counts the faces the engine itself emits
        base.connect(w, BlockLooks.PLAIN, dir);
        check("Base: registered once, off by default", reg.manager.all().stream().filter(m -> m.id.equals("fake_base")).count() == 1 && !base.isEnabled());

        List<WorldCosmetic.Face> out = new ArrayList<>();
        check("Base: the preview is fully solid by default", base.opacity.get() == 100.0);
        base.opacity.set(45.0);
        base.setEnabled(true);
        emit(base, at(w.me[0], 66, w.me[2]), out);
        int[] a0 = base.anchor();
        check("Base: switching on places it ahead of you (" + Arrays.toString(a0) + ")", base.placed() && a0[0] == 100 && a0[1] == 64 && a0[2] > 200);
        check("Base: draws faces (" + base.lastFaces + ")", base.lastFaces > 50 && out.size() == base.lastFaces);
        check("Base: every face is see-through", out.stream().allMatch(f -> (f.argb() >>> 24) < 255 && (f.argb() >>> 24) > 0));
        press(base, "Move", 0);
        check("Base: Away moves it forward", base.anchor()[2] == a0[2] + 1 && base.anchor()[0] == a0[0]);
        press(base, "Move", 3);
        check("Base: Right moves it to your right (west when you face south)", base.anchor()[0] == a0[0] - 1);
        int y0 = base.origin()[1];
        press(base, "Height", 0);
        check("Base: Up raises it one block", base.origin()[1] == y0 + 1);
        press(base, "Turn", 1);
        check("Base: Turn right rotates a quarter", base.turns() == 1);
        press(base, "Turn", 0); press(base, "Turn", 0);
        check("Base: Turn left wraps to 270", base.rotation.get().equals("270"));
        base.setEnabled(false);
        out.clear();
        emit(base, at(w.me[0], 66, w.me[2]), out);
        check("Base: nothing is drawn while off", out.isEmpty());
        base.setEnabled(true);
        w.id = "two";
        emit(base, at(w.me[0], 66, w.me[2]), out);
        check("Base: a preview placed in another world is not drawn here", out.isEmpty());
        w.id = "one";

        press(base, "Save from world", 2);
        check("Base: saving without corners says so", base.status().contains("corners"));
        for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) w.blocks.put((10 + x) + ",70," + (20 + z), "minecraft:stone");
        Map<String, String> before = new HashMap<>(w.blocks);
        w.looked = new int[]{10, 70, 20};
        press(base, "Save from world", 0);
        w.looked = new int[]{12, 70, 21};
        press(base, "Save from world", 1);
        press(base, "Save from world", 2);
        check("Base: saves what is between the corners (" + base.status() + ")", base.layout().equals("My base 1") && base.store.get("My base 1").blocks.size() == 6);
        check("Base: saving leaves the world as it was", before.equals(w.blocks));
        w.loaded = false;
        press(base, "Save from world", 2);
        check("Base: refuses to save unloaded ground", base.store.get("My base 2") == null);

        ModuleRegistry later = new ModuleRegistry();
        later.fakeBase.connect(w, BlockLooks.PLAIN, dir);
        check("Base: the saved layout and position are back after a restart", later.fakeBase.layout().equals("My base 1")
                && later.fakeBase.store.get("My base 1") != null && Arrays.equals(later.fakeBase.anchor(), base.anchor()));
        Files.writeString(dir.resolve("broken.base.json"), "{not");
        new BaseStore().open(dir);
        check("Base: a broken file is skipped and kept", Files.exists(dir.resolve("broken.base.json")));

        ConfigManager cfg = new ConfigManager(Files.createTempDirectory("cfg"), reg.manager);
        for (double[] c : new double[][]{{1, 45, 100}, {1, 75, 100}, {1, 60, 60}, {2, 45, 45}}) {
            var old = com.google.gson.JsonParser.parseString("{\"version\":" + (int) c[0] + ",\"modules\":{\"fake_base\":{\"settings\":{\"Opacity\":" + c[1] + "}}}}").getAsJsonObject();
            new dev.vexx.client.core.ConfigManager(java.nio.file.Path.of("unused"), reg.manager).apply(old);
            check("Base: a version " + (int) c[0] + " config with opacity " + c[1] + " loads as " + c[2], base.opacity.get() == c[2]);
        }
        java.util.List<float[]> hud = java.util.List.of(new float[]{100, 2, 80, 22}, new float[]{100, 27, 80, 10});
        check("Base: the reminder sits below HUD elements in its way", dev.vexx.client.modules.visuals.FakeBase.clearOf(hud, 90, 100, 15) == 40f
                && dev.vexx.client.modules.visuals.FakeBase.clearOf(hud, 300, 100, 15) == 4f);
        base.opacity.set(60.0);
        cfg.save();
        base.opacity.set(20.0);
        cfg.load();
        check("Base: settings are saved, buttons hold nothing", base.opacity.get() == 60.0);
        litematics();
        sections();
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails > 0) System.exit(1);

    }

    private static void litematics() throws Exception {
        java.util.List<BaseLayout.Block> wall = new java.util.ArrayList<>();
        for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) wall.add(new BaseLayout.Block(x, y, 0, "minecraft:stone"));
        BaseMesh joined = BaseMesh.build(new BaseLayout("wall", wall), BlockLooks.PLAIN, 0, false, 128, false);
        check("Base: a flat wall is joined into six rectangles", joined.quads.size() == 6 && joined.faces == 48);
        check("Base: its edge lines are joined too", BaseMesh.build(new BaseLayout("wall", wall), BlockLooks.PLAIN, 0, false, 128, true).quads.size() < 40);

        // two regions, one with a negative size; air is left out; properties are kept
        byte[] file = schematic(new int[]{2, 1, 1}, new int[]{0, 0, 0}, new int[]{-1, -2, -1}, new int[]{3, 1, 0});
        BaseLayout read = Litematic.read("made", file);
        check("Base: a .litematic file is read, regions and negative sizes included (" + read.blocks.size() + " blocks)",
                read.blocks.size() == 3 && read.sizeX == 4 && read.sizeY == 2
                        && read.blocks.stream().anyMatch(b -> b.state().equals("minecraft:oak_stairs[facing=east,half=top]") && b.x() == 0 && b.y() == 0)
                        && read.blocks.stream().filter(b -> b.x() == 3).count() == 2);
        check("Base: the old name of the chain block is translated",
                Litematic.read("old", schematic(new int[]{1, 1, 1}, new int[]{0, 0, 0}, new int[]{1, 1, 1}, new int[]{2, 0, 0}, "minecraft:chain")).blocks.stream()
                        .anyMatch(b -> b.state().startsWith("minecraft:iron_chain")));
        boolean refused = false;
        try { Litematic.read("junk", new byte[]{1, 2, 3}); } catch (java.io.IOException e) { refused = true; }
        check("Base: a file that is not a schematic is refused", refused);

        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("lit");
        java.nio.file.Files.write(dir.resolve("My_Stash.litematic"), file);
        java.nio.file.Files.write(dir.resolve("bad.litematic"), new byte[]{9});
        BaseStore store = new BaseStore();
        store.open(dir);
        check("Base: schematics dropped into the folder become layouts", store.get("My Stash") != null && store.get("bad") == null);

        java.util.List<BaseLayout.Block> big = new java.util.ArrayList<>();
        for (int x = 0; x < 30; x++) for (int y = 0; y < 30; y++) for (int z = 0; z < 30; z++) big.add(new BaseLayout.Block(x, y, z, "minecraft:stone"));
        BaseLayout small = new BaseLayout("big", big).thumbnail(1500);
        check("Base: gallery pictures of big builds use a coarser copy (" + small.blocks.size() + ")", small.blocks.size() <= 1500 && small.blocks.size() > 100);
    }

    /** A two-region schematic: a 2x1x1 row of a stair and air, and a one-wide, two-tall pillar of stone. */
    private static byte[] schematic(int[] sizeA, int[] posA, int[] sizeB, int[] posB, String... pillar) throws Exception {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.io.DataOutputStream o = new java.io.DataOutputStream(new java.util.zip.GZIPOutputStream(bytes))) {
            tag(o, 10, "");
            tag(o, 10, "Regions");
            region(o, "a", sizeA, posA, new String[]{"minecraft:air", "minecraft:oak_stairs"}, 0b0001L);
            region(o, "b", sizeB, posB, new String[]{"minecraft:air", pillar.length == 0 ? "minecraft:stone" : pillar[0]}, 0b0101L);
            o.writeByte(0);
            o.writeByte(0);
        }
        return bytes.toByteArray();
    }

    private static void tag(java.io.DataOutputStream o, int type, String name) throws java.io.IOException {
        o.writeByte(type);
        o.writeUTF(name);
    }

    private static void region(java.io.DataOutputStream o, String name, int[] size, int[] pos, String[] palette, long data) throws java.io.IOException {
        tag(o, 10, name);
        String[] axes = {"x", "y", "z"};
        for (Object[] v : new Object[][]{{"Size", size}, {"Position", pos}}) {
            tag(o, 10, (String) v[0]);
            for (int i = 0; i < 3; i++) { tag(o, 3, axes[i]); o.writeInt(((int[]) v[1])[i]); }
            o.writeByte(0);
        }
        tag(o, 9, "BlockStatePalette");
        o.writeByte(10);
        o.writeInt(palette.length);
        for (String p : palette) {
            tag(o, 8, "Name");
            o.writeUTF(p);
            if (p.endsWith("stairs")) {
                tag(o, 10, "Properties");
                tag(o, 8, "half"); o.writeUTF("top");
                tag(o, 8, "facing"); o.writeUTF("east");
                o.writeByte(0);
            }
            o.writeByte(0);
        }
        tag(o, 12, "BlockStates");
        o.writeInt(1);
        o.writeLong(data);
        o.writeByte(0);
    }


    /** Collects what the preview sends to the game, as faces in world space. */
    private static void emit(FakeBase base, GameSnapshot g, List<WorldCosmetic.Face> out) {
        base.emitBulk(g, null, (xyz, at, dx, dy, dz, argb) -> {
            double[][] v = new double[4][];
            for (int c = 0; c < 4; c++)
                v[c] = new double[]{xyz[at + c * 3] + dx + g.camX(), xyz[at + c * 3 + 1] + dy + g.camY(), xyz[at + c * 3 + 2] + dz + g.camZ()};
            out.add(new WorldCosmetic.Face(v, argb));
        });
    }

    private static void sections() {
        java.util.List<BaseLayout.Block> row = new java.util.ArrayList<>();
        for (int x = 0; x < 100; x += 2) row.add(new BaseLayout.Block(x, 0, 0, "minecraft:stone"));
        BaseMesh mesh = BaseMesh.build(new BaseLayout("row", row), BlockLooks.PLAIN, 0, false, 128, false);
        dev.vexx.client.fakebase.BaseSections cut = new dev.vexx.client.fakebase.BaseSections(mesh, q -> 0x80FFFFFF);
        java.util.List<Double> xs = new java.util.ArrayList<>();
        dev.vexx.client.visual.BulkCosmetic.QuadSink sink = (xyz, at, dx, dy, dz, c) -> xs.add((double) (xyz[at] + dx));
        int all = cut.draw(50, 5, 20, null, sink);
        xs.clear();
        // from the middle of the row, looking along +x: what is behind is skipped
        int ahead = cut.draw(50, 2, 0.5, new dev.vexx.client.visual.BulkCosmetic.View(1, 0, 0, Math.toRadians(50)), sink);
        check("Base: a long build is cut into pieces (" + cut.count() + ")", cut.count() == 7);
        check("Base: pieces behind the camera are not drawn (" + ahead + " of " + all + ")", ahead > 0 && ahead < all * 0.7
                && xs.stream().allMatch(x -> x > -20));
        check("Base: the far pieces are drawn before the near ones", xs.get(0) > xs.get(xs.size() - 1));
    }

}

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

        Path dir = Files.createTempDirectory("bases");
        Fake w = new Fake();
        ModuleRegistry reg = new ModuleRegistry();
        FakeBase base = reg.fakeBase;
        base.connect(w, BlockLooks.PLAIN, dir);
        check("Base: registered once, off by default", reg.manager.all().stream().filter(m -> m.id.equals("fake_base")).count() == 1 && !base.isEnabled());

        List<WorldCosmetic.Face> out = new ArrayList<>();
        base.setEnabled(true);
        base.emitWorld(at(w.me[0], 66, w.me[2]), out);
        int[] a0 = base.anchor();
        check("Base: switching on places it ahead of you (" + Arrays.toString(a0) + ")", base.placed() && a0[0] == 100 && a0[1] == 64 && a0[2] > 200);
        check("Base: draws faces (" + base.lastFaces + ")", base.lastFaces > 100 && out.size() == base.lastFaces * 2);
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
        base.emitWorld(at(w.me[0], 66, w.me[2]), out);
        check("Base: nothing is drawn while off", out.isEmpty());
        base.setEnabled(true);
        w.id = "two";
        base.emitWorld(at(w.me[0], 66, w.me[2]), out);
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
        base.opacity.set(60.0);
        cfg.save();
        base.opacity.set(20.0);
        cfg.load();
        check("Base: settings are saved, buttons hold nothing", base.opacity.get() == 60.0);
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}

import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.*;
import dev.vexx.client.gui.*;
import dev.vexx.client.models.*;
import dev.vexx.client.modules.ModuleRegistry;
import dev.vexx.client.modules.visuals.CustomModels;
import java.awt.image.BufferedImage;
import java.util.*;

/** Tests for the 3D character models, the Custom Models module and the right-click gallery. */
public class ModelTest {
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }
    static String logo;

    static int count(BufferedImage im, java.util.function.IntPredicate p) {
        int n = 0; for (int y = 0; y < im.getHeight(); y++) for (int x = 0; x < im.getWidth(); x++) if (p.test(im.getRGB(x, y))) n++; return n;
    }
    static boolean cyan(int c) { int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255; return b > 180 && g > 150 && r < 110; }
    static int diff(BufferedImage a, BufferedImage b) { int n = 0; for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) if (a.getRGB(x, y) != b.getRGB(x, y)) n++; return n; }
    static BufferedImage pic(ModelDef m, double yaw, double swing) throws Exception {
        Preview2D p = new Preview2D(200, 260, logo);
        p.fillRoundRect(0, 0, 200, 260, 0, 0xFF202024);
        ModelDraw.render(p, m, 0, 0, 0, yaw, 1 / 16.0, swing, ModelDraw.pictureView(100, 240, 200f, 0.25));
        return p.img;
    }

    public static void main(String[] args) throws Exception {
        logo = args[0];
        List<ModelDef> all = ModelLibrary.all();
        Set<String> ids = new HashSet<>(), names = new HashSet<>();
        boolean sane = true;
        for (ModelDef m : all) {
            ids.add(m.id); names.add(m.name);
            sane &= !m.description.isBlank() && m.heightBlocks() > 1.0 && m.heightBlocks() < 2.8 && !m.parts.isEmpty();
            for (ModelDef.Part p : m.parts) sane &= p.w > 0 && p.h > 0 && p.d > 0;
        }
        check("models: there are 12 characters with unique ids and names", all.size() == 12 && ids.size() == 12 && names.size() == 12);
        check("models: every model has a description, sensible height and solid parts", sane);
        check("models: lookup by id and name, unknown falls back to the first", ModelLibrary.byId("penguin").name.equals("Penguin") && ModelLibrary.byName("Dino").id.equals("dino") && ModelLibrary.byId("nope") == all.get(0));

        // culling and facing
        ModelDef robot = ModelLibrary.byId("robot");
        ModelDraw.View front = ModelDraw.pictureView(100, 240, 200f, 0.0);
        List<ModelDraw.Quad> flat = ModelDraw.quads(robot, 0, 0, 0, 0, 1 / 16.0, 0, front);
        ModelDef cube = ModelDef.builder("c", "C", "d").build();
        ModelDef.Builder cb = ModelDef.builder("cube", "Cube", "one box"); cb.box("b", 0, 16, 0, 8, 8, 8, 0xFFFFFFFF);
        ModelDef one = cb.build();
        check("3D: a box seen straight on shows one face (side faces are edge-on)", ModelDraw.quads(one, 0, 0, 0, 0, 1 / 16.0, 0, front).size() == 1);
        check("3D: tilted down it shows front and top", ModelDraw.quads(one, 0, 0, 0, 0, 1 / 16.0, 0, ModelDraw.pictureView(0, 0, 100f, 0.3)).size() == 2);
        check("3D: turned to a corner it shows three faces", ModelDraw.quads(one, 0, 0, 0, 45, 1 / 16.0, 0, ModelDraw.pictureView(0, 0, 100f, 0.3)).size() == 3);
        BufferedImage facing = pic(robot, 0, 0), away = pic(robot, 180, 0), side = pic(robot, 90, 0);
        check("3D: the robot's cyan visor shows from the front", count(facing, ModelTest::cyan) > 30);
        check("3D: ...and is hidden when it faces away", count(away, ModelTest::cyan) == 0);
        check("3D: ...and from the side only its edge-on (nearly nothing) shows", count(side, ModelTest::cyan) < count(facing, ModelTest::cyan) / 3);
        check("3D: faces are shaded (top lighter than front)", ModelDraw.quads(one, 0, 0, 0, 0, 1 / 16.0, 0, ModelDraw.pictureView(0, 0, 100f, 0.3)).stream().map(ModelDraw.Quad::shade).distinct().count() == 2);

        // walking
        check("walking: swinging limbs changes the picture", diff(pic(robot, 30, 0), pic(robot, 30, 0.6)) > 100);
        check("walking: opposite swing is the mirror (arms and legs swap)", diff(pic(robot, 0, 0.6), pic(robot, 0, -0.6)) > 100);

        // every model draws something and draws different things
        boolean allDraw = true; Set<Integer> hashes = new HashSet<>();
        for (ModelDef m : all) { BufferedImage im = pic(m, 20, 0.2); allDraw &= count(im, c -> (c & 0xFFFFFF) != 0x202024) > 800; hashes.add(Arrays.hashCode(im.getRGB(0, 0, 200, 260, null, 0, 200))); }
        check("models: each one draws a substantial picture, and they all look different", allDraw && hashes.size() == 12);

        // module in the world
        ModuleRegistry reg = new ModuleRegistry();
        Module mod = reg.manager.get("custom_models").get();
        check("module: Custom Models is registered under Visuals", mod.categories().contains(dev.vexx.client.core.Category.VISUALS) && mod instanceof Previewable);
        Target steve = new Target(1, Target.Kind.PLAYER, 0, 64, 5, 0.6f, 1.8f, "Steve", 20, 20, 180f); // faces the camera
        Target zombie = new Target(2, Target.Kind.HOSTILE, 0, 64, 5, 0.6f, 1.8f, "Zombie", 20, 20, 180f);
        GameSnapshot g = new GameSnapshot(true, true, 0, 65.62, 0, 0f, 0f, 70f, 0, 64, 0, 144, 23, 6000, false, false, 1000, List.of(steve));
        Preview2D base = new Preview2D(1000, 640, logo); base.backdrop();
        BufferedImage none = base.img;
        Preview2D p0 = new Preview2D(1000, 640, logo); p0.backdrop(); reg.frame.render(p0, g, 1000, 640);
        check("module: off, nothing is drawn", diff(none, p0.img) == 0);
        mod.setEnabled(true);
        Preview2D p1 = new Preview2D(1000, 640, logo); p1.backdrop(); reg.frame.render(p1, g, 1000, 640);
        check("module: on, a player is drawn as a model in front of the camera", diff(none, p1.img) > 1500);
        GameSnapshot gz = new GameSnapshot(true, true, 0, 65.62, 0, 0f, 0f, 70f, 0, 64, 0, 144, 23, 6000, false, false, 1000, List.of(zombie));
        Preview2D p2 = new Preview2D(1000, 640, logo); p2.backdrop(); reg.frame.render(p2, gz, 1000, 640);
        check("module: mobs are left alone", diff(none, p2.img) == 0);
        GameSnapshot behind = new GameSnapshot(true, true, 0, 65.62, 0, 180f, 0f, 70f, 0, 64, 0, 144, 23, 6000, false, false, 1000, List.of(steve));
        Preview2D p3 = new Preview2D(1000, 640, logo); p3.backdrop(); reg.frame.render(p3, behind, 1000, 640);
        check("module: a player behind the camera is not drawn", diff(none, p3.img) == 0);
        ((Previewable) mod).previewChoose("penguin");
        Preview2D p4 = new Preview2D(1000, 640, logo); p4.backdrop(); reg.frame.render(p4, g, 1000, 640);
        check("module: choosing another model changes what is drawn", diff(p1.img, p4.img) > 800);
        Setting<?> sc = mod.settings().stream().filter(s -> s.name.equals("Scale")).findFirst().get();
        @SuppressWarnings("unchecked") Setting<Double> scd = (Setting<Double>) sc; scd.set(2.0);
        Preview2D p5 = new Preview2D(1000, 640, logo); p5.backdrop(); reg.frame.render(p5, g, 1000, 640);
        check("module: the scale setting makes the character bigger", count(p5.img, c -> (c & 0xFFFFFF) != 0) > 0 && diff(p4.img, p5.img) > 800);

        // walking speed tracking
        CustomModels cm = (CustomModels) mod;
        Target a0 = new Target(9, Target.Kind.PLAYER, 0, 64, 0, 0.6f, 1.8f, "W", 20, 20, 0f);
        cm.swingFor(a0, 1000);
        double still = 0; for (int i = 1; i <= 20; i++) still = Math.max(still, Math.abs(cm.swingFor(a0, 1000 + i * 50)));
        double moving = 0;
        for (int i = 1; i <= 40; i++) moving = Math.max(moving, Math.abs(cm.swingFor(new Target(9, Target.Kind.PLAYER, 0, 64, i * 0.2, 0.6f, 1.8f, "W", 20, 20, 0f), 3000 + i * 50)));
        check("walking: a standing player does not swing, a moving one does", still < 0.01 && moving > 0.3);

        // gallery
        ModuleRegistry r2 = new ModuleRegistry();
        ClickGui gui = new ClickGui(r2.manager);
        gui.setOpen(true);
        Preview2D pv = null;
        for (int i = 0; i < 40; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
        var row = pv.find("Custom Models");
        gui.mouseClicked(row.x() + 5, row.y() + 5, 0); gui.mouseReleased();
        check("gallery: left-clicking the name opens its settings, not the gallery", !gui.galleryOpen());
        gui.mouseClicked(row.x() + 5, row.y() + 5, 1); gui.mouseReleased();
        for (int i = 0; i < 10; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
        boolean allNames = true;
        for (ModelDef m : all) { final String n = m.name; allNames &= pv.texts.stream().anyMatch(t -> t.s().equals(n)); }
        check("gallery: right-clicking Custom Models opens a gallery listing every model by name", gui.galleryOpen() && allNames);
        var pen = pv.find("Penguin");
        gui.mouseClicked(pen.x() + 5, pen.y() - 40, 0); gui.mouseReleased(); // the picture above the name
        check("gallery: clicking a picture selects that model", ((Previewable) r2.manager.get("custom_models").get()).previewSelected().equals("penguin"));
        gui.keyPressed(256);
        check("gallery: Escape closes the gallery and not the whole menu", !gui.galleryOpen() && gui.isOpen());
        gui.mouseClicked(row.x() + 5, row.y() + 5, 1); gui.mouseReleased();
        for (int i = 0; i < 5; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
        gui.mouseClicked(5, 700, 0); gui.mouseReleased();
        check("gallery: clicking outside the card closes it", !gui.galleryOpen());
        // panel layout (small window: needs scrolling)
        gui.layout.set(ClickGui.PANELS);
        for (int i = 0; i < 40; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
        gui.setOpen(false); gui.setOpen(true);
        for (int i = 0; i < 40; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
        gui.mouseClicked(pv.find("Visuals").x() + 5, pv.find("Visuals").y() + 5, 0); gui.mouseReleased();
        for (int i = 0; i < 10; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
        var row2 = pv.find("Custom Models");
        gui.mouseClicked(row2.x() + 5, row2.y() + 5, 1); gui.mouseReleased();
        for (int i = 0; i < 10; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
        check("gallery: also opens from the panel menu", gui.galleryOpen() && pv.texts.stream().anyMatch(t -> t.s().equals("Robot")));
        gui.mouseScrolled(640, 360, -5);
        for (int i = 0; i < 3; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
        check("gallery: scrolls so the last models can be reached in the small window", pv.texts.stream().anyMatch(t -> t.s().equals("Pumpkin Scarecrow") || t.s().equals("Cyber Samurai")));

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails != 0) System.exit(1);
    }
}

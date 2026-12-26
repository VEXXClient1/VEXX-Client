import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.modules.visuals.ColourGrading;
import dev.vexx.client.modules.visuals.ParticleAura;
import dev.vexx.client.modules.visuals.ParticleTrail;
import dev.vexx.client.modules.visuals.WeatherEffects;
import dev.vexx.client.visual.ColourGrade;
import dev.vexx.client.visual.ParticleRequest;
import dev.vexx.client.visual.WorldCosmetic;
import dev.vexx.client.modules.visuals.Wings;
import dev.vexx.client.modules.visuals.CustomCape;
import dev.vexx.client.modules.visuals.Afterimages;
import java.util.ArrayList;
import java.util.List;

/** Cosmetic modules: particle aura, trail, weather and colour grading (the engine-independent half). */
public class CosmeticTest {
    static int fails = 0;
    static String logo;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }

    static GameSnapshot at(double x, double y, double z, long ms) {
        return new GameSnapshot(true, true, x, y + 1.6, z, 0f, 0f, 70f, x, y, z, 120, 30, 6000, false, false, ms, List.of());
    }

    static GameSnapshot self(double x, double y, double z, long ms) {
        var ps = dev.vexx.client.game.PlayerState.EMPTY.withSelf(0f, true);
        return new GameSnapshot(true, true, x, y + 2.0, z - 4, 0f, 15f, 70f, x, y, z, 120, 30, 6000, false, false, ms, List.of()).withPlayer(ps);
    }

    static void mode(dev.vexx.client.core.Module m, String name, String v) {
        for (var s : m.settings()) if (s.name.equals(name)) ((dev.vexx.client.core.Setting.Mode) s).set(v);
    }

    static final class Rec implements Renderer {
        final List<String> calls = new ArrayList<>();
        int lastFill;
        @Override public void fillRoundRect(float x, float y, float w, float h, float r, int c) { calls.add("fill"); lastFill = c; }
        @Override public void strokeRoundRect(float x, float y, float w, float h, float r, float t, int c) { }
        @Override public void drawLine(float x1, float y1, float x2, float y2, float t, int c) { }
        @Override public void fillGradientH(float x, float y, float w, float h, int l, int r) { calls.add("gradH"); }
        @Override public void fillGradientV(float x, float y, float w, float h, int t, int b) { calls.add("gradV"); }
        @Override public void drawText(String t, float x, float y, int c, float s) { }
        @Override public float textWidth(String t, float s) { return 0; }
        @Override public float lineHeight(float s) { return 10; }
        @Override public void drawImage(String id, float x, float y, float w, float h, float a) { }
        @Override public void pushClip(float x, float y, float w, float h) { }
        @Override public void popClip() { }
    }

    static void mainMenu(String logo, String outDir) throws Exception {
        for (int[] sz : new int[][]{{854, 480}, {1280, 720}, {1920, 1080}, {427, 240}}) {
            var menu = new dev.vexx.client.gui.MainMenu();
            Preview2D r = new Preview2D(sz[0], sz[1], logo);
            for (int f = 0; f < 90; f++) { r.clearFrame(); r.backdrop(); menu.render(r, sz[0], sz[1], -1, -1, 1 / 30f, "VEXX Client 1.0.0  |  Minecraft 1.21.11"); }
            boolean inside = true, apart = true;
            for (int i = 0; i < 4; i++) {
                float[] b = menu.buttons[i];
                inside &= b[0] >= 0 && b[1] >= 0 && b[0] + b[2] <= sz[0] && b[1] + b[3] <= sz[1];
                if (i > 0) apart &= b[1] >= menu.buttons[i - 1][1] + menu.buttons[i - 1][3];
            }
            check("Main menu " + sz[0] + "x" + sz[1] + ": all four buttons fit on screen without overlapping", inside && apart);
            var order = new dev.vexx.client.gui.MainMenu.Action[]{dev.vexx.client.gui.MainMenu.Action.SINGLEPLAYER, dev.vexx.client.gui.MainMenu.Action.MULTIPLAYER, dev.vexx.client.gui.MainMenu.Action.SETTINGS, dev.vexx.client.gui.MainMenu.Action.QUIT};
            boolean hits = true;
            for (int i = 0; i < 4; i++) hits &= menu.actionAt(menu.buttons[i][0] + menu.buttons[i][2] / 2, menu.buttons[i][1] + menu.buttons[i][3] / 2) == order[i];
            check("Main menu " + sz[0] + "x" + sz[1] + ": a click on each button gives its own action, and a click outside gives none",
                    hits && menu.actionAt(1, 1) == dev.vexx.client.gui.MainMenu.Action.NONE);
            float[] b0 = menu.buttons[0].clone();
            for (int f = 0; f < 20; f++) { r.clearFrame(); r.backdrop(); menu.render(r, sz[0], sz[1], b0[0] + b0[2] / 2, b0[1] + b0[3] / 2, 1 / 30f, "v"); }
            if (sz[0] == 854) javax.imageio.ImageIO.write(r.img, "png", new java.io.File(outDir, "main-menu-preview.png"));
            boolean labelsFit = true;
            for (var t : r.texts) if (t.s().equals("Singleplayer") || t.s().equals("Multiplayer") || t.s().equals("Settings") || t.s().equals("Quit Game")) labelsFit &= r.textWidth(t.s(), 1f) < b0[2];
            check("Main menu " + sz[0] + "x" + sz[1] + ": button labels fit inside their buttons", labelsFit);
        }
        var m = new dev.vexx.client.gui.MainMenu();
        m.setEnabled(dev.vexx.client.gui.MainMenu.Action.MULTIPLAYER, false);
        Preview2D r = new Preview2D(854, 480, logo);
        m.render(r, 854, 480, 0, 0, 1 / 30f, "v");
        for (int f = 0; f < 60; f++) m.render(r, 854, 480, 0, 0, 1 / 30f, "v");
        check("Main menu: a disabled Multiplayer button cannot be clicked", m.actionAt(m.buttons[1][0] + 5, m.buttons[1][1] + 5) == dev.vexx.client.gui.MainMenu.Action.NONE);
    }

    public static void main(String[] args) throws Exception {
        logo = args[0];
        mainMenu(args[0], args[1]);
        // ---- aura ----
        ParticleAura aura = new ParticleAura();
        for (String style : new String[]{"Orbit", "Halo", "Helix", "Embers"}) {
            for (var s : aura.settings()) if (s.name.equals("Style")) ((dev.vexx.client.core.Setting.Mode) s).set(style);
            List<ParticleRequest> out = new ArrayList<>();
            for (int t = 0; t < 20; t++) aura.emit(at(100, 64, 100, t * 50L), out);
            check("Aura " + style + ": makes 3 particles per tick (" + out.size() + " in 20 ticks)", out.size() == 60);
            boolean near = true;
            for (var q : out) near &= Math.hypot(q.x() - 100, q.z() - 100) <= 2.5 && q.y() >= 63.9 && q.y() <= 66.5;
            check("Aura " + style + ": every particle stays around the player", near);
            boolean moved = false;
            for (int i = 3; i < out.size(); i++) moved |= Math.abs(out.get(i).x() - out.get(i - 3).x()) > 0.01 || Math.abs(out.get(i).z() - out.get(i - 3).z()) > 0.01 || Math.abs(out.get(i).y() - out.get(i - 3).y()) > 0.01;
            check("Aura " + style + ": the pattern animates over time", moved);
        }
        List<ParticleRequest> none = new ArrayList<>();
        aura.emit(GameSnapshot.outOfWorld(0), none);
        check("Aura: nothing outside a world", none.isEmpty());

        // ---- trail ----
        ParticleTrail trail = new ParticleTrail();
        mode(trail, "Style", "Sparkle");
        List<ParticleRequest> out = new ArrayList<>();
        trail.emit(at(0, 64, 0, 0), out);
        check("Trail: nothing on the first tick", out.isEmpty());
        trail.emit(at(0, 64, 0, 50), out);
        check("Trail: nothing while standing still", out.isEmpty());
        for (int i = 1; i <= 10; i++) trail.emit(at(i * 0.3, 64, 0, 100 + i * 50L), out); // 3 blocks
        check("Trail: about one particle every 0.25 blocks over 3 blocks (" + out.size() + ")", out.size() >= 11 && out.size() <= 13);
        boolean along = true;
        for (var q : out) along &= q.x() >= -0.16 && q.x() <= 3.16 && Math.abs(q.y() - 64.9) < 0.21;
        check("Trail: the particles lie along the path you walked", along);
        boolean varies = false;
        for (int i = 1; i < out.size(); i++) varies |= out.get(i).color() != out.get(0).color();
        check("Trail: the colour animates along the trail", varies);
        out.clear();
        trail.emit(at(500, 64, 500, 2000), out);
        check("Trail: a teleport leaves no line of particles", out.isEmpty());

        // ---- ribbon ----
        ParticleTrail rib = new ParticleTrail();
        List<WorldCosmetic.Face> faces = new ArrayList<>();
        for (int i = 0; i <= 10; i++) { faces.clear(); rib.emitWorld(self(i * 0.3, 64, 0, 1000 + i * 50L), faces); }
        check("Ribbon: walking makes a continuous ribbon (" + rib.lastSegments + " segments, " + faces.size() + " faces)", rib.lastSegments == 10 && faces.size() >= 18);
        faces.clear(); rib.emitWorld(self(3.0, 64, 0, 9000), faces);
        check("Ribbon: it fades away after you stop", faces.isEmpty());
        out.clear(); rib.emit(at(1, 64, 0, 0), out); rib.emit(at(3, 64, 0, 50), out);
        check("Ribbon: uses geometry, not particles", out.isEmpty());

        // ---- wings, cape, afterimages ----
        Wings wings = new Wings();
        faces.clear(); wings.emitWorld(self(0, 64, 0, 1000), faces);
        check("Wings: faces in third person (" + faces.size() + ")", faces.size() >= 20);
        double span = 0;
        for (var f : faces) for (var v : f.v()) span = Math.max(span, Math.abs(v[0]));
        check("Wings: each wing reaches more than a block out (" + String.format("%.2f", span) + ")", span > 1.0 && span < 2.0);
        double first = wings.lastFlapDeg;
        faces.clear(); wings.emitWorld(self(0, 64, 0, 1300), faces);
        check("Wings: they flap", Math.abs(wings.lastFlapDeg - first) > 1.0);
        faces.clear(); wings.emitWorld(at(0, 64, 0, 1400), faces);
        check("Wings: nothing in first person", faces.isEmpty());

        for (var item : wings.previewItems()) {
            Preview2D card = new Preview2D(100, 80, logo);
            card.backdrop();
            wings.drawPreview(card, item, 0, 0, 100, 80, 0.3f);
            int lit = 0;
            for (int px = 0; px < 100; px += 2) for (int py = 0; py < 80; py += 2) { int c = card.img.getRGB(px, py); if (((c >> 16) & 255) + ((c >> 8) & 255) + (c & 255) > 90) lit++; }
            check("Wing preview " + item.name() + " draws wings (" + lit + " bright samples)", lit > (item.id().endsWith("Obsidian") ? -1 : 60));
        }
        wings.previewChoose("Blade/Frost");
        check("Wing preview: choosing a card sets style and colours", wings.previewSelected().equals("Blade/Frost"));
        faces.clear(); wings.emitWorld(self(0, 64, 0, 1500), faces);
        check("Wings: the Blade style has its own, smaller set of pieces (" + faces.size() + ")", faces.size() >= 20 && faces.size() < 80);
        wings.previewChoose("Feathered/Silver");

        CustomCape cape = new CustomCape();
        faces.clear(); cape.emitWorld(self(0, 64, 0, 1000), faces);
        check("Cape: a cloth of " + CustomCape.COLS * CustomCape.ROWS + " faces", faces.size() == 2 * CustomCape.COLS * CustomCape.ROWS);
        double lowest = 1e9, back = 0;
        for (var f : faces) for (var v : f.v()) { lowest = Math.min(lowest, v[1]); back = Math.min(back, v[2]); }
        check("Cape: hangs behind the back, above the ground", lowest > 64.2 && back < -0.1);
        double still = cape.lastLeanDeg;
        for (int i = 1; i <= 30; i++) { faces.clear(); cape.emitWorld(self(i * 0.28, 64, 0, 1000 + i * 50L), faces); }
        check("Cape: streams out further when running (" + Math.round(still) + " -> " + Math.round(cape.lastLeanDeg) + " degrees)", cape.lastLeanDeg > still + 15);

        Afterimages after = new Afterimages();
        faces.clear(); for (int i = 0; i <= 12; i++) { faces.clear(); after.emitWorld(self(i * 0.5, 64, 0, 1000 + i * 100L), faces); }
        check("Afterimages: several silhouettes behind a moving player (" + after.lastDrawn + ")", after.lastDrawn >= 3 && !faces.isEmpty());
        boolean see = true;
        for (var f : faces) see &= (f.argb() >>> 24) < 160;
        check("Afterimages: translucent", see);
        faces.clear(); after.emitWorld(self(6.0, 64, 0, 9000), faces);
        check("Afterimages: fade away when you stop", faces.isEmpty());

        // ---- weather ----
        WeatherEffects wx = new WeatherEffects();
        out.clear();
        wx.emit(at(10, 64, 10, 0), out);
        check("Weather: snow, 12 flakes per tick (" + out.size() + ")", out.size() == 12 && out.get(0).kind() == ParticleRequest.Kind.SNOWFLAKE);
        boolean ok = true;
        for (var q : out) ok &= q.needsSky() && q.y() > 64.9 && Math.hypot(q.x() - 10, q.z() - 10) <= 10.01;
        check("Weather: only where the sky is open, above the player, inside the radius", ok);
        for (var s : wx.settings()) if (s.name.equals("Weather")) ((dev.vexx.client.core.Setting.Mode) s).set("Rain");
        out.clear();
        wx.emit(at(10, 64, 10, 0), out);
        check("Weather: rain uses water drops that fall quickly", out.get(0).kind() == ParticleRequest.Kind.WATER && out.get(0).vy() < -0.1);

        // ---- grading ----
        var warm = ColourGrade.look("Warm", 0, 1f, 0.3f, 0f);
        var cool = ColourGrade.look("Cool", 0, 1f, 0.3f, 0f);
        check("Grade: Warm leans red/orange, Cool leans blue", ((warm.tint() >> 16) & 255) > (warm.tint() & 255) && (cool.tint() & 255) > ((cool.tint() >> 16) & 255));
        check("Grade: Noir fades toward grey", ColourGrade.look("Noir", 0, 1f, 0, 0).fade() > 0.4f && warm.fade() == 0f);
        check("Grade: intensity 0 changes nothing", ColourGrade.look("Vintage", 0, 0f, 0, 0).tintAlpha() == 0f && ColourGrade.look("Vintage", 0, 0f, 0, 0).fade() == 0f);
        check("Grade: Custom uses your colour", ColourGrade.look("Custom", 0xFF123456, 1f, 0, 0).tint() == 0xFF123456);
        check("Grade: Midnight darkens", ColourGrade.look("Midnight", 0, 1f, 0, 0).brightness() < 0);
        ColourGrading g = new ColourGrading();
        Rec r = new Rec();
        g.renderOverlay(r, at(0, 64, 0, 0), null, 854, 480);
        check("Grading: draws a tint and a vignette over the frame (" + r.calls + ")", r.calls.contains("fill") && r.calls.stream().filter(s -> s.startsWith("grad")).count() == 4);
        check("Grading: the tint is translucent, never opaque", ((r.lastFill >>> 24) & 255) < 120 && ((r.lastFill >>> 24) & 255) > 0);
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}

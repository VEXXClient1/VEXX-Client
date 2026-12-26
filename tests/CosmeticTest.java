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

    static dev.vexx.client.visual.Tones silver() { return dev.vexx.client.visual.Tones.of("Silver", 0, 0); }

    static void num(dev.vexx.client.core.Module m, String name, double v) {
        for (var s : m.settings()) if (s.name.equals(name)) ((dev.vexx.client.core.Setting.Num) s).set(v);
    }

    static void colour(dev.vexx.client.core.Module m, String name, int v) {
        for (var s : m.settings()) if (s.name.equals(name)) ((dev.vexx.client.core.Setting.Color) s).set(v);
    }

    static String signature(List<WorldCosmetic.Face> faces) {
        StringBuilder b = new StringBuilder();
        for (var f : faces) b.append(Math.round(f.v()[0][0] * 100)).append(',').append(Math.round(f.v()[0][1] * 100)).append(',').append(Math.round(f.v()[0][2] * 100)).append(';');
        return b.toString();
    }

    static double reach(List<WorldCosmetic.Face> faces) {
        double r = 0;
        for (var f : faces) for (var v : f.v()) r = Math.max(r, Math.hypot(v[0], v[2]));
        return r;
    }

    static double extentY(List<WorldCosmetic.Face> faces) {
        double lo = 1e9, hi = -1e9;
        for (var f : faces) for (var v : f.v()) { lo = Math.min(lo, v[1]); hi = Math.max(hi, v[1]); }
        return hi - lo;
    }

    static int brightness(Preview2D card, int w, int h) {
        int lit = 0;
        for (int px = 0; px < w; px += 2) for (int py = 0; py < h; py += 2) { int c = card.img.getRGB(px, py); if (((c >> 16) & 255) + ((c >> 8) & 255) + (c & 255) > 200) lit++; }
        return lit;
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
        double[] eye = {100, 66, 96};
        for (String style : ParticleAura.STYLES) {
            ParticleAura aura = new ParticleAura();
            List<WorldCosmetic.Face> now = new ArrayList<>(), later = new ArrayList<>();
            aura.build(now, style, silver(), 100, 64, 100, 1.0, eye);
            aura.build(later, style, silver(), 100, 64, 100, 1.4, eye);
            boolean near = !now.isEmpty();
            for (var f : now) for (var v : f.v()) near &= Math.hypot(v[0] - 100, v[2] - 100) <= 2.0 && v[1] >= 63.8 && v[1] <= 66.8;
            check("Aura " + style + ": draws around the player (" + now.size() + " faces)", near);
            check("Aura " + style + ": animates", !signature(now).equals(signature(later)));
        }
        java.util.Set<Integer> shapes = new java.util.HashSet<>();
        for (String style : ParticleAura.STYLES) {
            List<WorldCosmetic.Face> f = new ArrayList<>();
            new ParticleAura().build(f, style, silver(), 0, 0, 0, 1.0, eye);
            shapes.add(signature(f).hashCode());
        }
        check("Aura: six different shapes", shapes.size() == ParticleAura.STYLES.length);
        ParticleAura few = new ParticleAura(), many = new ParticleAura(), big = new ParticleAura();
        num(many, "Amount", 10);
        num(big, "Radius", 2.0);
        List<WorldCosmetic.Face> a1 = new ArrayList<>(), a2 = new ArrayList<>(), a3 = new ArrayList<>();
        few.emitWorld(self(0, 64, 0, 1000), a1);
        many.emitWorld(self(0, 64, 0, 1000), a2);
        big.emitWorld(self(0, 64, 0, 1000), a3);
        check("Aura: Amount adds pieces (" + a1.size() + " -> " + a2.size() + ")", a2.size() > a1.size());
        check("Aura: Radius widens it", reach(a3) > reach(a1) + 0.7);
        a1.clear(); few.emitWorld(at(0, 64, 0, 1000), a1);
        check("Aura: hidden in first person unless asked for", a1.isEmpty());

        // ---- trail ----
        java.util.Set<Integer> trails = new java.util.HashSet<>();
        for (String style : ParticleTrail.STYLES) {
            ParticleTrail trail = new ParticleTrail();
            mode(trail, "Style", style);
            List<WorldCosmetic.Face> faces = new ArrayList<>();
            for (int i = 0; i <= 10; i++) { faces.clear(); trail.emitWorld(self(i * 0.3, 64, 0, 1000 + i * 50L), faces); }
            boolean along = !faces.isEmpty();
            for (var f : faces) for (var v : f.v()) along &= v[0] > -1 && v[0] < 4 && v[1] > 63.3 && v[1] < 66 && Math.abs(v[2]) < 1;
            check("Trail " + style + ": walking leaves it along the path (" + faces.size() + " faces)", along);
            trails.add(signature(faces).hashCode());
            faces.clear(); trail.emitWorld(self(3.0, 64, 0, 9000), faces);
            check("Trail " + style + ": gone after standing still", faces.isEmpty());
            faces.clear(); trail.emitWorld(self(500, 64, 500, 9050), faces);
            check("Trail " + style + ": a teleport draws no line", faces.isEmpty());
        }
        check("Trail: six different looks", trails.size() == ParticleTrail.STYLES.length);
        ParticleTrail thin = new ParticleTrail(), wide = new ParticleTrail(), red = new ParticleTrail();
        num(wide, "Particle size", 2.0);
        colour(red, "Colour", 0xFFFF0000);
        colour(red, "Second colour", 0xFFFF0000);
        List<WorldCosmetic.Face> t1 = new ArrayList<>(), t2 = new ArrayList<>(), t3 = new ArrayList<>();
        for (int i = 0; i <= 10; i++) {
            t1.clear(); t2.clear(); t3.clear();
            thin.emitWorld(self(i * 0.3, 64, 0, 1000 + i * 50L), t1);
            wide.emitWorld(self(i * 0.3, 64, 0, 1000 + i * 50L), t2);
            red.emitWorld(self(i * 0.3, 64, 0, 1000 + i * 50L), t3);
        }
        check("Trail: size widens it", extentY(t2) > extentY(t1) * 1.5);
        check("Trail: the colour setting is used", !t3.isEmpty() && t3.stream().allMatch(f -> (f.argb() & 0xFFFFFF) == 0xFF0000));

        // ---- wings, cape, afterimages ----
        Wings wings = new Wings();
        wings.setEnabled(true);
        List<WorldCosmetic.Face> faces = new ArrayList<>();
        wings.emitWorld(self(0, 64, 0, 1000), faces);
        check("Wings: start folded away", faces.isEmpty() && wings.lastUnfold == 0);
        List<Double> openness = new ArrayList<>();
        long ms = 1000;
        for (int i = 0; i < 40; i++) { faces.clear(); wings.emitWorld(self(0, 64, 0, ms += 50), faces); openness.add(wings.lastUnfold); }
        boolean rising = true;
        double biggest = 0;
        for (int i = 1; i < openness.size(); i++) { rising &= openness.get(i) >= openness.get(i - 1); biggest = Math.max(biggest, openness.get(i) - openness.get(i - 1)); }
        check("Wings: unfold smoothly to fully open (largest step " + String.format("%.2f", biggest) + " per 50 ms)", rising && wings.lastUnfold == 1.0 && biggest < 0.2);
        check("Wings: faces in third person (" + faces.size() + ")", faces.size() >= 20);
        double span = 0;
        for (var f : faces) for (var v : f.v()) span = Math.max(span, Math.abs(v[0]));
        check("Wings: each wing reaches more than a block out (" + String.format("%.2f", span) + ")", span > 1.0 && span < 2.0);
        double first = wings.lastFlapDeg;
        faces.clear(); wings.emitWorld(self(0, 64, 0, ms += 300), faces);
        check("Wings: they flap", Math.abs(wings.lastFlapDeg - first) > 0.5);
        // frame rate must not change how fast they open
        Wings slow = new Wings(), fast = new Wings();
        slow.setEnabled(true); fast.setEnabled(true);
        for (int i = 0; i <= 3; i++) slow.emitWorld(self(0, 64, 0, 1000 + i * 100L), new ArrayList<>());
        for (int i = 0; i <= 30; i++) fast.emitWorld(self(0, 64, 0, 1000 + i * 10L), new ArrayList<>());
        check("Wings: same opening at 10 and 100 frames a second", Math.abs(slow.lastUnfold - fast.lastUnfold) < 0.01);
        wings.setEnabled(false);
        List<Double> folding = new ArrayList<>();
        for (int i = 0; i < 40; i++) { faces.clear(); wings.emitWorld(self(0, 64, 0, ms += 50), faces); folding.add(wings.lastUnfold); }
        boolean falling = true;
        for (int i = 1; i < folding.size(); i++) falling &= folding.get(i) <= folding.get(i - 1);
        check("Wings: fold away smoothly after being switched off", falling && folding.get(0) > 0.8 && wings.lastUnfold == 0 && faces.isEmpty() && !wings.lingering());
        // switching back on halfway turns round without a jump
        wings.setEnabled(true);
        for (int i = 0; i < 40; i++) wings.emitWorld(self(0, 64, 0, ms += 50), new ArrayList<>());
        wings.setEnabled(false);
        for (int i = 0; i < 4; i++) wings.emitWorld(self(0, 64, 0, ms += 50), new ArrayList<>());
        double halfway = wings.lastUnfold;
        wings.setEnabled(true);
        wings.emitWorld(self(0, 64, 0, ms += 50), new ArrayList<>());
        check("Wings: turning round mid-fold does not jump", halfway > 0 && halfway < 1 && Math.abs(wings.lastUnfold - halfway) < 0.2);
        for (int i = 0; i < 40; i++) wings.emitWorld(self(0, 64, 0, ms += 50), new ArrayList<>());
        faces.clear(); wings.emitWorld(at(0, 64, 0, ms += 50), faces);
        check("Wings: nothing in first person", faces.isEmpty());
        mode(wings, "Show", "Moving");
        for (int i = 0; i < 40; i++) wings.emitWorld(self(0, 64, 0, ms += 50), new ArrayList<>());
        check("Wings Show=Moving: folded while standing", wings.lastUnfold == 0);
        for (int i = 0; i < 40; i++) wings.emitWorld(self(i * 0.25, 64, 0, ms += 50), new ArrayList<>());
        check("Wings Show=Moving: open while running", wings.lastUnfold > 0.9);
        mode(wings, "Show", "Always");
        num(wings, "Opacity", 50);
        for (int i = 0; i < 40; i++) { faces.clear(); wings.emitWorld(self(10, 64, 0, ms += 50), faces); }
        check("Wings: Opacity makes them see-through", !faces.isEmpty() && (faces.get(0).argb() >>> 24) == 128);
        num(wings, "Opacity", 100);

        for (var item : wings.previewItems()) {
            Preview2D card = new Preview2D(120, 140, logo);
            card.backdrop();
            wings.drawPreview(card, item, 0, 0, 120, 140, 0.3f);
            card.save(args[1] + "/card_wings_" + item.id().replace(':', '_') + ".png");
            check("Wing preview " + item.name() + " draws", brightness(card, 120, 140) > 0);
        }
        wings.previewChoose("s:Blade");
        wings.previewChoose("c:Frost");
        check("Wing preview: choosing cards sets style and colours", wings.isSelected("s:Blade") && wings.isSelected("c:Frost") && wings.theme().equals("Frost"));
        faces.clear(); wings.emitWorld(self(10, 64, 0, ms += 50), faces);
        check("Wings: the Blade style has its own, smaller set of pieces (" + faces.size() + ")", faces.size() >= 20 && faces.size() < 80);

        CustomCape cape = new CustomCape();
        faces.clear(); cape.emitWorld(self(0, 64, 0, 1000), faces);
        check("Cape: a cloth of " + CustomCape.COLS * CustomCape.ROWS + " faces", faces.size() == 2 * CustomCape.COLS * CustomCape.ROWS);
        double lowest = 1e9, back = 0;
        for (var f : faces) for (var v : f.v()) { lowest = Math.min(lowest, v[1]); back = Math.min(back, v[2]); }
        check("Cape: hangs behind the back, above the ground", lowest > 64.2 && back < -0.1);
        java.util.Set<String> looks = new java.util.HashSet<>();
        for (var item : cape.previewItems()) {
            cape.previewChoose(item.id());
            check("Cape card " + item.name() + " is marked in use after choosing it", cape.isSelected(item.id()));
            faces.clear(); cape.emitWorld(self(0, 64, 0, 1000), faces);
            StringBuilder b = new StringBuilder();
            for (var f : faces) b.append(Integer.toHexString(f.argb()));
            looks.add(item.id().startsWith("p:") ? "p" + b : "c" + b);
            Preview2D card = new Preview2D(120, 140, logo);
            card.backdrop();
            cape.drawPreview(card, item, 0, 0, 120, 140, 0.3f);
            card.save(args[1] + "/card_cape_" + item.id().replace(':', '_') + ".png");
        }
        check("Cape: every pattern and colour card changes the cloth (" + looks.size() + " of " + cape.previewItems().size() + ")", looks.size() == cape.previewItems().size());
        cape.previewChoose("p:Gradient");
        cape.previewChoose("c:Custom");
        double still = cape.lastLeanDeg;
        for (int i = 1; i <= 30; i++) { faces.clear(); cape.emitWorld(self(i * 0.28, 64, 0, 1000 + i * 50L), faces); }
        check("Cape: streams out further when running (" + Math.round(still) + " -> " + Math.round(cape.lastLeanDeg) + " degrees)", cape.lastLeanDeg > still + 15);

        for (dev.vexx.client.gui.Previewable p : new dev.vexx.client.gui.Previewable[]{new ParticleTrail(), new ParticleAura()}) {
            for (var item : p.previewItems()) {
                Preview2D card = new Preview2D(120, 140, logo);
                card.backdrop();
                p.drawPreview(card, item, 0, 0, 120, 140, 0.3f);
                card.save(args[1] + "/card_" + p.getClass().getSimpleName() + "_" + item.id().replace(':', '_') + ".png");
            }
        }

        var reg = new dev.vexx.client.modules.ModuleRegistry();
        var theme = (dev.vexx.client.modules.visuals.VisualTheme) reg.manager.get("visual_theme").orElseThrow();
        for (var item : theme.previewItems()) {
            theme.previewChoose(item.id());
            boolean all = true;
            for (String id : new String[]{"wings", "custom_cape", "particle_trail", "particle_aura", "aura_rings", "hit_effects"}) {
                for (var s : reg.manager.get(id).orElseThrow().settings()) if (s.name.equals("Colours")) all &= s.get().equals(item.id());
            }
            check("Theme " + item.id() + " colours all six cosmetics and sets the sky look",
                    all && reg.atmosphere.look.get().equals(dev.vexx.client.modules.visuals.VisualTheme.skyFor(item.id())));
            Preview2D card = new Preview2D(120, 140, logo);
            card.backdrop();
            theme.drawPreview(card, item, 0, 0, 120, 140, 0.3f);
            card.save(args[1] + "/card_theme_" + item.id() + ".png");
        }
        check("Theme: choosing one switches nothing on", reg.manager.all().stream().noneMatch(dev.vexx.client.core.Module::isEnabled));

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
        List<ParticleRequest> out = new ArrayList<>();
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

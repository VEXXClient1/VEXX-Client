import dev.vexx.client.gui.ClickGui;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.modules.ModuleRegistry;
import dev.vexx.client.modules.visuals.Emotes;
import dev.vexx.client.modules.visuals.HitEffects;
import dev.vexx.client.modules.visuals.SkyAtmosphere;
import dev.vexx.client.visual.SkyScape;
import java.lang.reflect.Proxy;

/** Menu animation timing, tooltip placement, preview smoothness, Sparks and emote lowering. */
public class PolishTest {
    static int fails;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }

    static final int SW = 1000, SH = 1000;
    static ClickGui gui;
    static Renderer pv;
    static float mx = 2, my = 2, settingsX = -1, settingsY;

    static void frame() { gui.render(pv, SW, SH, mx, my, 1f / 60f); }
    static void frames(int n) { for (int i = 0; i < n; i++) frame(); }
    static void click(float x, float y) { mx = x; my = y; gui.mouseClicked(x, y, 0); gui.mouseReleased(); }

    public static void main(String[] a) throws Exception {
        var reg = new ModuleRegistry();
        gui = new ClickGui(reg.manager);
        gui.layout.set(ClickGui.COLUMNS);
        Preview2D img = new Preview2D(SW, SH, a[0]);
        pv = (Renderer) Proxy.newProxyInstance(Renderer.class.getClassLoader(), new Class<?>[]{Renderer.class}, (proxy, m, args) -> {
            if (m.getName().equals("drawText") && "Settings".equals(args[0])) { settingsX = (float) args[1] + 4; settingsY = (float) args[2] + 3; }
            return m.invoke(img, args);
        });
        gui.setOpen(true);
        frames(90);

        var hit = reg.hitEffects;
        float[] row = gui.switchPos.get(hit);
        click(row[0] - 40, row[1]);
        frames(60);
        tooltipsStayClear("an unfolded module");

        float[] mode = gui.widgetPos.get(hit.style);
        opening("dropdown", () -> click(mode[0], mode[1] + 4));
        float[] col = gui.widgetPos.get(hit.colour);
        check("the colour row is on screen", col != null);
        click(gui.widgetPos.get(hit.style)[0], gui.widgetPos.get(hit.style)[1] + 4);
        frames(30);
        col = gui.widgetPos.get(hit.colour);
        float before = gui.widgetPos.get(hit.colour)[1];
        float[] size = gui.switchPos.get(hit);
        click(col[0], col[1] + 4);
        frame();
        frame();
        check("the colour picker is not clickable the instant it starts to open", gui.widgetPos.get(hit.colour)[1] == before);
        frames(30);
        check("the colour picker opens", gui.widgetPos.containsKey(hit.colour.name + "#sv") && size != null);
        tooltipsStayClear("an open colour picker");

        check("the Settings button was found", settingsX > 0);
        click(settingsX, settingsY);
        float last = 0, biggest = 0;
        boolean forward = true;
        for (int i = 0; i < 20; i++) {
            frame();
            float v = gui.cardOpenAmount();
            forward &= v >= last;
            biggest = Math.max(biggest, v - last);
            last = v;
        }
        check("the settings card eases open (biggest step " + biggest + ")", forward && last == 1f && biggest < 0.16f);
        tooltipsStayClear("the settings card");
        click(settingsX, settingsY);
        frame();
        frame();
        check("the settings card fades out instead of vanishing", gui.cardOpenAmount() > 0.3f && gui.cardOpenAmount() < 1f);
        frames(20);
        check("...and is gone afterwards", gui.cardOpenAmount() == 0f);

        gui.openGallery(reg.manager.get("sky_atmosphere").orElseThrow());
        last = 0; biggest = 0; forward = true;
        for (int i = 0; i < 20; i++) {
            frame();
            float v = gui.galleryOpenAmount();
            forward &= v >= last;
            biggest = Math.max(biggest, v - last);
            last = v;
        }
        check("the preview gallery eases open (biggest step " + biggest + ")", forward && last == 1f && biggest < 0.16f);

        frames(5);
        javax.imageio.ImageIO.write(img.img, "png", new java.io.File(a[1], "polish_sky_gallery.png"));
        gui.openGallery(reg.hitEffects);
        frames(30);
        javax.imageio.ImageIO.write(img.img, "png", new java.io.File(a[1], "polish_hit_gallery.png"));

        // sky previews: neighbouring samples must blend, not jump from facet to facet
        for (String look : SkyScape.LOOKS) {
            var p = new SkyScape.Params(look, 18000, 3.0, true, 0.45f, 0.85f, 1f, true, 0.7f, false, false, 0.7f, 0.8f);
            int cols = 40, rows = 90;
            int[] px = SkyAtmosphere.picture(SkyScape.build(p, 96, 28), -Math.PI / 2, 110, 90, cols, rows, 0xFF060A14, 0xFF17202E);
            double sum = 0;
            for (int j = 1; j < rows; j++) for (int i = 0; i < cols; i++)
                sum += Math.abs(((px[j * cols + i] >> 8) & 255) - ((px[(j - 1) * cols + i] >> 8) & 255));
            double avg = sum / ((rows - 1) * cols);
            check(look + " preview is smooth (average step between rows " + String.format("%.2f", avg) + ")", avg < 5);
        }

        int embers = HitEffects.shape("Sparks", 0.1f, 5).size();
        double reach = 0;
        for (double[][] f : HitEffects.shape("Sparks", 0.1f, 5)) for (double[] v : f) reach = Math.max(reach, Math.hypot(v[0], v[1]));
        check("Sparks has many embers already spread on its first frames (" + embers + ", reach " + String.format("%.2f", reach) + ")", embers >= 30 && reach > 0.45);

        Emotes e = reg.emotes;
        e.setEnabled(true);
        for (int i = 0; i < 90; i++) e.weight(1000 + i * 16L, false);
        check("emote fully raised while standing", e.currentWeight() == 1f);
        for (int i = 1; i <= 19; i++) e.weight(2440 + i * 16L, true);
        check("emote is down within a third of a second of moving (" + e.currentWeight() + ")", e.currentWeight() < 0.02f);

        if (fails > 0) throw new AssertionError(fails + " polish check(s) failed");
    }

    static void opening(String what, Runnable open) {
        open.run();
        frames(2);
        tooltipsStayClear("an opening " + what);
        frames(30);
        tooltipsStayClear("an open " + what);
    }

    /** Sweeps the pointer over the whole menu; wherever a tooltip appears it must not cover any settings. */
    static void tooltipsStayClear(String what) {
        float keepX = mx, keepY = my;
        int shown = 0, covering = 0, onList = 0;
        for (float y = 60; y < 760; y += 13) {
            for (float x = 20; x < SW - 20; x += 23) {
                mx = x; my = y;
                frame();
                float[] t = gui.tooltipRect();
                if (t == null) continue;
                shown++;
                if (gui.moduleTooltip())
                    for (float[] k : gui.moduleListAreas())
                        if (t[0] < k[0] + k[2] - 1 && t[0] + t[2] > k[0] + 1 && t[1] < k[1] + k[3] - 1 && t[1] + t[3] > k[1] + 1) onList++;
                for (float[] k : gui.keepClearAreas())
                    if (t[0] < k[0] + k[2] && t[0] + t[2] > k[0] && t[1] < k[1] + k[3] && t[1] + t[3] > k[1]) covering++;
            }
        }
        mx = keepX; my = keepY;
        frame();
        check("tooltips never cover settings with " + what + " (" + shown + " tooltips tried)", shown > 0 && covering == 0);
        check("module descriptions never cover a module list with " + what + " (" + onList + " overlaps)", onList == 0);
    }
}

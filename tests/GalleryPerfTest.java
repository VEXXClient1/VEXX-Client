import dev.vexx.client.core.Module;
import dev.vexx.client.gui.ClickGui;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.modules.ModuleRegistry;
import dev.vexx.client.visual.Scene3D;

/** The menu's preview galleries must reach the game as a few batches and let go of their data on close. */
public class GalleryPerfTest {
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }

    static final class Count implements Renderer {
        int single, batches, quads;
        public void fillRoundRect(float x, float y, float w, float h, float r, int c) { }
        public void strokeRoundRect(float x, float y, float w, float h, float r, float t, int c) { }
        public void drawLine(float x1, float y1, float x2, float y2, float t, int c) { }
        public void fillGradientH(float x, float y, float w, float h, int l, int r) { }
        public void fillGradientV(float x, float y, float w, float h, int t, int b) { }
        public void drawText(String t, float x, float y, int c, float s) { }
        public float textWidth(String t, float s) { return t.length() * 6 * s; }
        public float lineHeight(float s) { return 10 * s; }
        public void drawImage(String id, float x, float y, float w, float h, float a) { }
        public void pushClip(float x, float y, float w, float h) { }
        public void popClip() { }
        @Override public void fillQuad(float a, float b, float c, float d, float e, float f, float g, float h, int col) { single++; }
        @Override public void fillQuads(float[] xy, int[] colors, int count) { batches++; quads += count; }
    }

    public static void main(String[] args) {
        ModuleRegistry reg = new ModuleRegistry();
        ClickGui gui = new ClickGui(reg.manager);
        gui.setOpen(true);
        for (String id : new String[]{"wings", "particle_trail", "particle_aura", "custom_cape", "visual_theme"}) {
            Module m = reg.manager.get(id).orElseThrow();
            gui.openGallery(m);
            Count c = null;
            for (int i = 0; i < 40; i++) { c = new Count(); gui.render(c, 960, 540, 5, 5, 0.05f); }
            check(id + " gallery sends batches, not single quads (" + c.batches + " batches, " + c.quads + " quads, " + c.single + " single)",
                    c.single == 0 && c.batches > 0 && c.batches <= 48 && c.quads > 500);
            check(id + " gallery keeps preview data while open", Scene3D.holdsData());
            gui.keyPressed(256);
            for (int i = 0; i < 40; i++) gui.render(new Count(), 960, 540, 5, 5, 0.05f);
            check(id + " gallery releases it once closed", !gui.galleryOpen() && !Scene3D.holdsData());
        }
        gui.openGallery(reg.manager.get("wings").orElseThrow());
        for (int i = 0; i < 10; i++) gui.render(new Count(), 960, 540, 5, 5, 0.05f);
        gui.setOpen(false);
        check("closing the whole menu releases preview data too", !Scene3D.holdsData());
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}

import dev.vexx.client.gui.Previewable;
import dev.vexx.client.modules.visuals.CustomSkies;
import dev.vexx.client.visual.SkyPreset;
import java.util.List;

/** Draws a contact sheet of every sky (one row per preset, columns are moments in time) with the real gallery code. */
public class SkySheet {
    public static void main(String[] a) throws Exception {
        String out = a[0], logo = a.length > 1 ? a[1] : null;
        CustomSkies sky = new CustomSkies();
        List<Previewable.Item> items = sky.previewItems();
        float[] moments = {0f, 5f, 10f, 15f, 20f, 25f};
        int cw = 150, ch = 120, gap = 8, label = 110;
        int W = label + moments.length * (cw + gap) + gap, H = items.size() * (ch + gap) + gap;
        Preview2D pv = new Preview2D(W, H, logo);
        pv.backdrop();
        for (int i = 0; i < items.size(); i++) {
            float y = gap + i * (ch + gap);
            pv.drawText(items.get(i).name(), 8, y + ch / 2f - 6, 0xFFEDEDEF, 1.0f);
            for (int j = 0; j < moments.length; j++) {
                float t = moments[j];
                // lightning: nudge each column to a moment when the storm is actually flashing, so the sheet shows one
                if (items.get(i).id().equals("Lightning") && j == moments.length - 1) {
                    for (float s = 0; s < 120; s += 0.01f) if (SkyPreset.flash(s) > 0.9f) { t = s + 0.02f; break; }
                }
                sky.drawPreview(pv, items.get(i), label + gap + j * (cw + gap), y, cw, ch, t);
            }
        }
        pv.save(out);
        System.out.println("saved " + out);
    }
}

import dev.vexx.client.gui.*;
import dev.vexx.client.models.*;
import dev.vexx.client.modules.ModuleRegistry;
import java.util.List;

/** Pictures of every model, and the right-click gallery. Usage: ModelPreview outDir logo */
public class ModelPreview {
    public static void main(String[] a) throws Exception {
        String logo = a[1];
        // one picture per model: front, three-quarter and back
        for (ModelDef m : ModelLibrary.all()) {
            Preview2D p = new Preview2D(660, 330, logo);
            p.fillGradientV(0, 0, 660, 330, 0xFF1B1B20, 0xFF0B0B0D);
            double[] yaws = {0, 40, 180};
            for (int i = 0; i < 3; i++) {
                float cx = 110 + i * 220;
                p.fillRoundRect(cx - 55, 292, 110, 14, 7, 0x44000000);
                ModelDraw.render(p, m, 0, 0, 0, yaws[i], 1 / 16.0, i == 1 ? 0.45 : 0, ModelDraw.pictureView(cx, 300, 230f, 0.22));
            }
            p.drawText(m.name, 16, 12, 0xFFEDEDEF, 1.2f);
            p.save(a[0] + "/models/" + m.id + ".png");
        }
        // contact sheet
        List<ModelDef> all = ModelLibrary.all();
        Preview2D s = new Preview2D(1200, 1020, logo);
        s.fillGradientV(0, 0, 1200, 1020, 0xFF1B1B20, 0xFF0B0B0D);
        for (int i = 0; i < all.size(); i++) {
            float cx = 150 + (i % 4) * 300, feet = 290 + (i / 4) * 330;
            s.fillRoundRect(cx - 60, feet - 6, 120, 14, 7, 0x44000000);
            ModelDraw.render(s, all.get(i), 0, 0, 0, 35, 1 / 16.0, 0.3, ModelDraw.pictureView(cx, feet, 125f, 0.22));
            String n = all.get(i).name;
            s.drawText(n, cx - s.textWidth(n, 1.0f) / 2f, feet + 14, 0xFFEDEDEF, 1.0f);
        }
        s.save(a[0] + "/models_sheet.png");
        // the real gallery, in both layouts
        for (String layout : new String[]{ClickGui.COLUMNS, ClickGui.PANELS}) {
            ModuleRegistry reg = new ModuleRegistry();
            reg.manager.get("custom_models").get().setEnabled(true);
            ClickGui gui = new ClickGui(reg.manager);
            gui.layout.set(layout);
            gui.setOpen(true);
            Preview2D pv = null;
            for (int i = 0; i < 40; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
            if (layout.equals(ClickGui.PANELS)) {
                gui.mouseClicked(pv.find("Visuals").x() + 5, pv.find("Visuals").y() + 5, 0); gui.mouseReleased();
                for (int i = 0; i < 10; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
            }
            var row = pv.find("Custom Models");
            gui.mouseClicked(row.x() + 5, row.y() + 5, 1); gui.mouseReleased();
            for (int i = 0; i < 25; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
            pv.save(a[0] + "/gallery_" + layout.toLowerCase() + ".png");
        }
        System.out.println("saved");
    }
}

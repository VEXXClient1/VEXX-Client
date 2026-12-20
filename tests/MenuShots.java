import dev.vexx.client.core.Category;
import dev.vexx.client.gui.ClickGui;
import dev.vexx.client.modules.ModuleRegistry;

/** Renders the real menu with the real module list, in both layouts, for a visual check. */
public class MenuShots {
    public static void main(String[] a) throws Exception {
        String dir = a[0], logo = a[1];
        for (String layout : new String[]{ClickGui.COLUMNS, ClickGui.PANELS}) {
            ModuleRegistry reg = new ModuleRegistry();
            for (String id : new String[]{"fullbright", "sprint", "player_esp", "fps_counter", "custom_skies", "keystrokes", "tracers"}) reg.manager.get(id).ifPresent(m -> m.setEnabled(true));
            ClickGui gui = new ClickGui(reg.manager);
            gui.layout.set(layout);
            gui.setOpen(true);
            Preview2D pv = new Preview2D(1280, 720, logo);
            for (int i = 0; i < 60; i++) { pv.clearFrame(); pv.backdrop(); gui.render(pv, 1280, 720, 640, 400, 0.03f); }
            pv.save(dir + "/menu_" + layout.toLowerCase() + "_final.png");
            if (layout.equals(ClickGui.PANELS)) {
                gui.mouseClicked(0, 0, 0); // no-op click outside to prove clicks outside are harmless
            }
        }
        System.out.println("saved");
    }
}

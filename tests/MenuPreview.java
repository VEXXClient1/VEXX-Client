import dev.vexx.client.core.*;
import dev.vexx.client.gui.*;
import dev.vexx.client.modules.ModuleRegistry;

/** Renders the real menu in both layouts. Usage: MenuPreview outDir logo */
public class MenuPreview {
    static ClickGui gui; static Preview2D pv; static String logo;
    static final int W = 1280, H = 720;
    static void frame(float dt) throws Exception { pv = new Preview2D(W, H, logo); pv.backdrop(); gui.render(pv, W, H, 5, 5, dt); }
    static void settle() throws Exception { for (int i = 0; i < 40; i++) frame(0.05f); }
    static void click(float x, float y) throws Exception { gui.mouseClicked(x, y, 0); gui.mouseReleased(); settle(); }
    public static void main(String[] a) throws Exception {
        logo = a[1];
        ModuleRegistry reg = new ModuleRegistry();
        gui = new ClickGui(reg.manager);
        for (String id : new String[]{"fullbright", "custom_crosshair", "zoom", "sprint", "totem_counter", "keystrokes", "radar", "armour_hud", "potion_hud"})
            reg.manager.get(id).get().setEnabled(true);
        gui.permitLabel = () -> "Permit server";
        gui.setOpen(true); settle();
        pv.save(a[0] + "/menu_columns.png");
        var m = pv.find("Player ESP");
        click(m.x() + 5, m.y() + 5);
        pv.save(a[0] + "/menu_columns_expanded.png");
        var st = pv.find("Style");
        click(st.x() + 40, st.y() + 5);
        pv.save(a[0] + "/menu_columns_dropdown.png");
        click(pv.find("Layout: Columns").x() + 5, pv.find("Layout: Columns").y() + 5);
        pv.save(a[0] + "/menu_panels.png");
        System.out.println("layout now " + gui.layout.get());
    }
}

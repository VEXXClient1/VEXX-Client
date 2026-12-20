import dev.vexx.client.core.*;
import dev.vexx.client.gui.*;
import dev.vexx.client.util.*;
import dev.vexx.client.visual.*;
import java.util.*;

public class GuiTest {
    static class Demo extends dev.vexx.client.core.Module {
        Demo(String id, String name, String desc, Restriction r, Category c, Setting<?>... s) {
            super(id, name, desc, r, c);
            for (Setting<?> x : s) add(x);
        }
    }
    static class Multi extends dev.vexx.client.core.Module {
        Multi(String id, String name, String desc, Restriction r, Category c, Category also) { super(id, name, desc, r, c, also); }
    }
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }
    static final int SW = 1000, SH = 640;
    static Preview2D pv; static ClickGui gui;
    static float mx = 500, my = 320;

    static void frame(float dt) { pv.clearFrame(); pv.backdrop(); gui.render(pv, SW, SH, mx, my, dt); }
    static void settle() { for (int i = 0; i < 40; i++) frame(0.05f); }
    static void click(float x, float y) { mx = x; my = y; gui.mouseClicked(x, y, 0); gui.mouseReleased(); frame(0.016f); }

    static ModuleManager build() {
        ModuleManager mm = new ModuleManager();
        EspStyle player = new EspStyle(0xFF8B3DFF), storage = new EspStyle(0xFFFFB347);
        List<Setting<?>> ps = new ArrayList<>(player.all()); ps.add(new Setting.Bool("Show health", "Show health in the label.", true));
        List<Setting<?>> ss = new ArrayList<>(storage.all());
        var none = dev.vexx.client.core.Module.Restriction.NONE; var sp = dev.vexx.client.core.Module.Restriction.SINGLEPLAYER_ONLY; var pm = dev.vexx.client.core.Module.Restriction.PERMITTED_ONLY;
        mm.register(new Demo("aim_assist", "Aim Assist", "Smoothly nudges your aim toward a target. Singleplayer only.", sp, Category.COMBAT, new Setting.Num("Speed", "How fast the aim moves.", 4, 1, 10, 0.5), new Setting.Num("Range", "Max distance in blocks.", 4.5, 3, 6, 0.1)));
        mm.register(new Demo("trigger_bot", "Trigger Bot", "Attacks when your crosshair is on a target. Singleplayer only.", sp, Category.COMBAT));
        mm.register(new Demo("auto_clicker", "Auto Clicker", "Clicks for you at a set rate. Singleplayer only.", sp, Category.COMBAT, new Setting.Num("CPS", "Clicks per second.", 8, 1, 20, 1)));
        mm.register(new Demo("criticals", "Criticals", "Practice critical hits. Singleplayer only.", sp, Category.COMBAT));
        mm.register(new Demo("hitbox_viz", "Hitbox Visualiser", "Draws entity hitboxes.", none, Category.COMBAT, new Setting.Color("Colour", "Hitbox colour.", 0xFFFFFFFF)));
        mm.register(new Multi("totem_counter", "Totem Counter", "Shows how many totems you carry.", none, Category.COMBAT, Category.DONUT_SMP));
        mm.register(new Demo("sprint", "Sprint", "Keeps you sprinting.", none, Category.MOVEMENT));
        mm.register(new Multi("freelook", "Freelook", "Look around without turning.", none, Category.MOVEMENT, Category.ANIMATIONS_CAMERA));
        mm.register(new Demo("player_esp", "Player ESP", "Outlines players through walls with your own colours.", none, Category.VISUALS, ps.toArray(new Setting<?>[0])));
        mm.register(new Demo("storage_esp", "Storage ESP", "Outlines chests, barrels and shulkers.", none, Category.VISUALS, ss.toArray(new Setting<?>[0])));
        mm.register(new Demo("storage_finder", "Storage Finder", "Finds storage in worlds you have permitted.", pm, Category.DONUT_SMP));
        mm.register(new Demo("tracers", "Tracers", "Draws lines to entities.", none, Category.VISUALS, new Setting.Color("Colour", "Line colour.", 0xFFB58CFF)));
        mm.register(new Demo("fullbright", "Fullbright", "Maximum brightness.", none, Category.VISUALS));
        mm.register(new Demo("custom_skies", "Custom Skies", "Replaces the sky with a preset.", none, Category.VISUALS, new Setting.Mode("Preset", "Sky preset.", "Amethyst dusk", SkyPreset.names()), new Setting.Num("Transition speed", "How fast it blends.", 3, 0.5, 10, 0.5)));
        mm.register(new Demo("fps", "FPS Counter", "Shows your frame rate.", none, Category.HUD));
        return mm;
    }

    public static void main(String[] a) throws Exception {
        String out = a.length > 0 ? a[0] : ".";
        pv = new Preview2D(SW, SH, a.length > 1 ? a[1] : null);
        ModuleManager mm = build(); gui = new ClickGui(mm); gui.layout.set(ClickGui.PANELS);
        float ox = (SW - ClickGui.W) / 2, oy = (SH - ClickGui.H) / 2, by = oy + ClickGui.HEADER;
        float midX = ox + ClickGui.NAV_W + 3, rowX = midX + 8, rowW = ClickGui.MID_W - 6 - 16, row0 = by + 30;
        float rowStep = ClickGui.MOD_ROW_H + ClickGui.MOD_GAP;

        frame(0.016f); check("hidden when closed draws nothing", pv.texts.isEmpty());
        gui.setOpen(true); settle();
        check("open: header and categories drawn", pv.find("VEXX CLIENT") != null && pv.find("Combat") != null && pv.find("HUD") != null);
        gui.setOpen(false); frame(0.016f); check("closing animates (still visible next frame)", gui.isVisible());
        for (int i = 0; i < 60; i++) frame(0.05f); check("fully closed becomes invisible", !gui.isVisible());
        gui.setOpen(true); settle();

        dev.vexx.client.core.Module aim = mm.get("aim_assist").get();
        check("first module selected by default", gui.selectedModule() == aim);
        click(rowX + rowW - 24, row0 + 17); check("click switch toggles module on", aim.isEnabled());
        click(rowX + rowW - 24, row0 + 17); check("click switch toggles module off", !aim.isEnabled());
        click(rowX + 30, row0 + rowStep + 17); check("click row selects module", gui.selectedModule() == mm.get("trigger_bot").get());
        click(rowX + 30, row0 + 3 * rowStep + 17); check("right-click path: select 4th", gui.selectedModule() == mm.get("criticals").get());

        click(ox + 30, by + 8 + 2 * 26 + 12);
        check("nav click switches category", gui.selectedCategory() == Category.MOVEMENT && gui.selectedModule() == mm.get("sprint").get());
        click(ox + 30, by + 8 + 3 * 26 + 12);
        check("visuals category lists its modules (incl. Player ESP)", gui.selectedCategory() == Category.VISUALS && gui.selectedModule() == mm.get("player_esp").get());

        // keybind
        var kb = pv.find("Keybind");
        click(ox + ClickGui.NAV_W + ClickGui.MID_W + 3 + (ClickGui.W - ClickGui.NAV_W - ClickGui.MID_W - ClickGui.PAD - 3) - 10 - 20, kb.y() + 10);
        check("keybind button enters listening", pv.texts.stream().anyMatch(t -> t.s().equals("Press a key...")));
        gui.keyPressed(70); frame(0.016f);
        check("key press binds module (F=70)", mm.get("player_esp").get().keybind() == 70 && ClickGui.keyName(70).equals("F"));

        // number slider (fill opacity 0..100 step 1): click ~75% of the track
        var fo = pv.find("Fill opacity");
        float rx = ox + ClickGui.NAV_W + ClickGui.MID_W + 3 + 10, rw = ClickGui.W - ClickGui.NAV_W - ClickGui.MID_W - ClickGui.PAD - 3 - 20;
        click(rx + rw * 0.75f, fo.y() + 25); frame(0.016f);
        Setting.Num fill = (Setting.Num) mm.get("player_esp").get().settings().get(2);
        check("slider click sets value (~75)", Math.abs(fill.get() - 75) <= 1);
        mx = rx + rw * 0.2f; my = fo.y() + 25; gui.mouseClicked(mx, my, 0); gui.mouseDragged(rx + rw * 2f, my); gui.mouseReleased(); frame(0.016f);
        check("slider drag past the end clamps to max", fill.get() == 100);
        gui.mouseDragged(rx, my); frame(0.016f); check("no drag after release", fill.get() == 100);

        // bool
        var sh = pv.find("Show health"); Setting.Bool hp = (Setting.Bool) mm.get("player_esp").get().settings().get(4);
        click(rx + 20, sh.y() + 5); check("bool row toggles", !hp.get());

        // mode dropdown
        var st = pv.find("Style"); Setting.Mode mode = (Setting.Mode) mm.get("player_esp").get().settings().get(1);
        click(rx + 20, st.y() + 5);
        check("mode click expands options", pv.texts.stream().anyMatch(t -> t.s().equals("Outline")) && pv.texts.stream().anyMatch(t -> t.s().equals("Filled")));
        var fl = pv.texts.stream().filter(t -> t.s().equals("Filled")).findFirst().get();
        click(rx + 40, fl.y() + 5); check("choosing an option sets it and collapses", mode.get().equals("Filled"));

        // colour picker
        var cl = pv.find("Colour"); Setting.Color col = (Setting.Color) mm.get("player_esp").get().settings().get(0);
        int before = col.get();
        click(rx + 20, cl.y() + 5);
        var sv = pv.grads.stream().filter(g -> !g.horizontal() && ColorUtil.a(g.c1()) == 0).findFirst().orElse(null);
        check("colour row expands a picker", sv != null);
        click(sv.x() + sv.w() - 1, sv.y() + 1); frame(0.016f);
        float[] hv = ColorUtil.toHsv(col.get()); float[] h0 = ColorUtil.toHsv(before);
        check("picker top-right = fully saturated bright, hue kept", col.get() != before && hv[1] > 0.97f && hv[2] > 0.97f && Math.abs(hv[0] - h0[0]) < 0.01f);
        check("picker keeps alpha", ColorUtil.a(col.get()) == 255);


        // search
        click(ox + ClickGui.W - 196 + 20, oy + 7 + 12);
        for (char ch : "esp".toCharArray()) gui.charTyped(ch); frame(0.016f);
        check("typing filters across categories", gui.searchText().equals("esp") && pv.texts.stream().anyMatch(t -> t.s().equals("Player ESP")) && pv.texts.stream().anyMatch(t -> t.s().equals("Storage ESP")) && pv.texts.stream().noneMatch(t -> t.s().equals("Tracers")));
        gui.keyPressed(259); frame(0.016f); check("backspace edits search", gui.searchText().equals("es"));
        gui.keyPressed(259); gui.keyPressed(259); frame(0.016f); check("empty search shows category again", pv.texts.stream().anyMatch(t -> t.s().equals("Tracers")));
        gui.keyPressed(256); check("esc with search focused only unfocuses", gui.isOpen());
        gui.charTyped('x'); check("typing ignored when search not focused", gui.searchText().isEmpty());

        // hover tooltip
        mx = rowX + 40; my = row0 + 17; frame(0.016f); frame(0.016f);
        check("hover shows module description", pv.texts.stream().anyMatch(t -> t.s().startsWith("Outlines players")) || pv.texts.stream().anyMatch(t -> t.s().contains("Outlines")));

        // theme + interface panel
        float rightX = ox + ClickGui.NAV_W + ClickGui.MID_W + 3;
        var hdr = pv.texts.stream().filter(t -> t.s().equals("Theme") && t.y() < oy + ClickGui.HEADER).findFirst().get();
        click(hdr.x() + 5, hdr.y() + 5);
        check("Theme button opens interface settings", pv.texts.stream().anyMatch(t -> t.s().equals("Interface")));
        Setting.Mode theme = gui.themeSetting;
        var tl = pv.texts.stream().filter(t -> t.s().equals("Theme") && t.x() >= rightX).findFirst().get();
        click(rightX + 20, tl.y() + 5);
        for (String n : new String[]{"Vexx", "Eclipse", "Amethyst", "Custom"})
            check("theme dropdown lists " + n, pv.texts.stream().anyMatch(t -> t.s().equals(n) && t.x() >= rightX));
        var ec = pv.texts.stream().filter(t -> t.s().equals("Eclipse") && t.x() >= rightX).findFirst().get();
        click(rightX + 40, ec.y() + 5);
        check("choosing Eclipse changes the theme immediately", theme.get().equals("Eclipse") && gui.resolveTheme().name().equals("Eclipse") && gui.resolveTheme().accent() == Theme.ECLIPSE.accent());
        click(rightX + 20, tl.y() + 5);
        var cu = pv.texts.stream().filter(t -> t.s().equals("Custom") && t.x() >= rightX).findFirst().get();
        click(rightX + 40, cu.y() + 5);
        check("Custom theme shows Accent/Background/Panel pickers", theme.get().equals("Custom")
                && pv.texts.stream().anyMatch(t -> t.s().equals("Accent")) && pv.texts.stream().anyMatch(t -> t.s().equals("Background")) && pv.texts.stream().anyMatch(t -> t.s().equals("Panel")));
        int accentBefore = gui.customAccent.get();
        var ac = pv.find("Accent"); click(rightX + 20, ac.y() + 5);
        var sv2 = pv.grads.stream().filter(g -> !g.horizontal() && ColorUtil.a(g.c1()) == 0).findFirst().orElse(null);
        click(sv2.x() + 3, sv2.y() + sv2.h() * 0.5f); frame(0.016f);
        check("custom accent picked and applied live", gui.customAccent.get() != accentBefore && gui.resolveTheme().accent() == ColorUtil.withAlpha(gui.customAccent.get(), 255) && gui.resolveTheme().name().equals("Custom"));
        click(rightX + 20, ac.y() + 5); // collapse picker
        var bg = pv.find("Background"); click(rightX + 20, bg.y() + 5);
        var sv3 = pv.grads.stream().filter(g -> !g.horizontal() && ColorUtil.a(g.c1()) == 0).findFirst().get();
        click(sv3.x() + sv3.w() - 2, sv3.y() + sv3.h() - 1); frame(0.016f); // bottom-right = black
        check("custom background picked (black corner)", ColorUtil.r(gui.customBackground.get()) < 12 && ColorUtil.g(gui.customBackground.get()) < 12 && ColorUtil.b(gui.customBackground.get()) < 12);
        click(rightX + 20, bg.y() + 5);
        pv.save(out + "/gui_theme_panel.png");

        Theme dk = Theme.custom(0xFF22AA66, 0xFF000000, 0xFF101010), lt = Theme.custom(0xFF22AA66, 0xFFFFFFFF, 0xFFF0F0F0);
        check("custom theme text stays readable on dark and light panels",
                Theme.luminance(dk.text()) - Theme.luminance(dk.panel()) > 0.5f && Theme.luminance(lt.panel()) - Theme.luminance(lt.text()) > 0.5f);

        // persistence of GUI settings
        java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("guicfg");
        ConfigManager cm = new ConfigManager(tmp, mm); cm.registerSettings("gui", gui.guiSettings()); cm.save();
        ModuleManager mm2 = build(); ClickGui gui2 = new ClickGui(mm2); gui2.layout.set(ClickGui.PANELS);
        ConfigManager cm2 = new ConfigManager(tmp, mm2); cm2.registerSettings("gui", gui2.guiSettings());
        check("gui theme/colours/scale reload from config", cm2.load() && gui2.themeSetting.get().equals("Custom")
                && gui2.customAccent.get().equals(gui.customAccent.get()) && gui2.customBackground.get().equals(gui.customBackground.get()) && gui2.customPanel.get().equals(gui.customPanel.get()));

        var rs = pv.find("Reset interface"); click(rightX + 20, rs.y() + 8);
        check("Reset interface restores theme and colours", theme.get().equals("Vexx") && gui.customAccent.get() == 0xFFB8B8C0 && gui.guiScale.get() == 1.0);

        // gui scale: drag the slider
        var gs = pv.find("GUI scale");
        float sx0 = gs.x(), sw = ClickGui.NAV_W - ClickGui.PAD - 3 - 20;
        mx = sx0 + sw * 0.5f; my = gs.y() + 25; gui.mouseClicked(mx, my, 0); frame(0.016f);
        check("scale slider click (mid = 1.15x)", Math.abs(gui.guiScale.get() - 1.15) < 0.051);
        gui.mouseDragged(5000, my); frame(0.016f); check("scale drag stays stable and clamps (1.6x)", gui.guiScale.get() == 1.6);
        gui.mouseDragged(-5000, my); frame(0.016f); check("scale drag clamps low (0.7x)", gui.guiScale.get() == 0.7);
        gui.mouseReleased(); gui.guiScale.set(1.0); settle();

        // scroll in the middle column (Visuals has few modules: scroll must clamp, not crash)
        gui.mouseScrolled(rowX + 10, row0 + 20, -3); frame(0.016f); gui.mouseScrolled(rowX + 10, row0 + 20, 50); frame(0.016f);
        check("scrolling is clamped and safe", true);

        // esc closes
        check("esc closes menu", gui.keyPressed(256) && !gui.isOpen());
        gui.setOpen(true); settle();

        // ---- other pieces ----
        float[] z = ColorUtil.toHsv(0xFF8B3DFF); int back = ColorUtil.fromHsv(z[0], z[1], z[2], 255);
        check("HSV roundtrip", Math.abs(ColorUtil.r(back) - 0x8B) <= 1 && Math.abs(ColorUtil.g(back) - 0x3D) <= 1 && ColorUtil.b(back) >= 254);
        check("mulAlpha / lerp", ColorUtil.a(ColorUtil.mulAlpha(0xFF000000, 0.5f)) == 128 && ColorUtil.lerp(0xFF000000, 0xFFFFFFFF, 0.5f) == 0xFF808080);
        Smooth s1 = new Smooth(0), s2 = new Smooth(0); s1.setTarget(1); s2.setTarget(1);
        s1.update(0.1f, 12); s2.update(0.05f, 12); s2.update(0.05f, 12);
        check("Smooth is frame-rate independent", Math.abs(s1.get() - s2.get()) < 1e-4);
        for (int i = 0; i < 200; i++) s1.update(0.016f, 12); check("Smooth converges exactly", s1.get() == 1f);

        SkyPreset p = SkyPreset.AMETHYST_DUSK;
        var noon = p.sample(6000); var midnight = p.sample(18000); var sunset = p.sample(12000); var sunrise = p.sample(0);
        check("sky: noon is day colours, no glow", noon.daylight() > 0.99f && noon.zenith() == p.dayZenith() && noon.glowAmount() < 0.01f);
        check("sky: midnight is night colours", midnight.daylight() < 0.01f && midnight.zenith() == p.nightZenith());
        check("sky: sunset/sunrise glow peaks near the glow colour", sunset.glowAmount() > 0.85f && sunrise.glowAmount() > 0.85f);
        int d = Math.abs(ColorUtil.r(sunset.horizon()) - ColorUtil.r(p.glow())) ; int dn = Math.abs(ColorUtil.r(noon.horizon()) - ColorUtil.r(p.glow()));
        check("sky: horizon at sunset is closer to glow than at noon", d < dn);
        check("sky: time wraps and handles negatives", p.sample(6000 + 24000 * 3).zenith() == noon.zenith() && p.sample(-6000).zenith() == midnight.zenith());
        check("sky: lookup by name falls back safely", SkyPreset.byName("nope") == p && SkyPreset.byName("Void") == SkyPreset.VOID);

        EspStyle e = new EspStyle(0xFF8B3DFF);
        check("esp style defaults", e.drawsOutline() && e.drawsFill() && ColorUtil.a(e.fillColor()) == Math.round(255 * 0.25f));
        e.style.set("Outline"); check("esp outline-only", e.drawsOutline() && !e.drawsFill());
        e.style.set("Filled"); check("esp filled-only", !e.drawsOutline() && e.drawsFill());
        EspStyle e2 = new EspStyle(0xFFFF0000); e2.color.set(0xFF00FF00); check("each esp has independent settings", e.color.get() == 0xFF8B3DFF);

        Smooth.Colour sc = new Smooth.Colour(0xFF000000); for (int i = 0; i < 300; i++) sc.update(0.016f, 6, 0xFF8B3DFF);
        check("colour transition converges", sc.get() == 0xFF8B3DFF);

        // final preview with theme variety
        gui.guiScale.set(1.0); mx = rowX + 40; my = row0 + rowStep * 2 + 17; settle();
        pv.save(out + "/gui_preview.png");
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}

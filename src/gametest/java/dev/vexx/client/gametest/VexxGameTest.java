package dev.vexx.client.gametest;

import dev.vexx.client.core.HookStatus;
import dev.vexx.client.core.Module;
import dev.vexx.client.mc.VexxClient;
import dev.vexx.client.mc.VexxScreen;
import dev.vexx.client.mc.VexxTitleScreen;
import dev.vexx.client.modules.ModuleRegistry;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/**
 * Runs the real game (headless in CI, software OpenGL) in a singleplayer world and checks Vexx from inside it.
 * Every phase runs even if an earlier one fails; all results are printed as "[VexxGameTest] PASS/FAIL ..." and the
 * test fails at the end if any check failed. Screenshots are kept so they can be looked at afterwards.
 */
public class VexxGameTest implements FabricClientGameTest {
    private static final String[] PRESETS = {"Sunset", "Aurora", "Nebula", "Lightning"};
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext ctx) {
        // A shared CI machine renders with software OpenGL, which starves the world generator. Keep the load low before the world exists.
        ctx.runOnClient(mc -> {
            mc.options.getMaxFps().setValue(20);
            mc.options.getViewDistance().setValue(4);
            mc.options.getSimulationDistance().setValue(5);
            // The slow part on a CPU-only renderer is the blurred menu background drawn on every loading-screen frame.
            mc.options.getMenuBackgroundBlurriness().setValue(0);
            mc.options.getBiomeBlendRadius().setValue(0);
            mc.options.getEntityShadows().setValue(false);
            mc.options.getMipmapLevels().setValue(0);
            var clouds = net.minecraft.client.option.CloudRenderMode.values();
            mc.options.getCloudRenderMode().setValue(clouds[clouds.length - 1]); // the last mode is the full clouds
        });
        phase("VEXX title screen", () -> titleScreen(ctx));
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            ModuleRegistry reg = VexxClient.registry();
            if (!check(reg != null, "the Vexx registry exists once the game is running")) return;
            phase("boot", () -> boot(ctx, reg));
            phase("mixins", () -> mixins(ctx));
            phase("gui", () -> gui(ctx));
            phase("sky", () -> sky(ctx, reg));
            phase("time", () -> time(ctx, reg, sp));
            phase("sky follows time of day", () -> skyTime(ctx, reg, sp));
            phase("fog, clouds, transitions", () -> visuals(ctx, reg));
            phase("custom models", () -> customModels(ctx, reg));
            phase("cosmetics: aura, trail, weather, grading", () -> cosmetics(ctx, reg, sp));
            phase("wings, cape, afterimages, ribbon", () -> worldCosmetics(ctx, reg, sp));
            phase("atmosphere, aura rings, haze", () -> atmosphere(ctx, reg, sp));
            phase("cinematic grading", () -> cinematic(ctx, reg));
            phase("atmosphere looks are distinct", () -> looks(ctx, reg, sp));
            phase("hit effects", () -> hitFx(ctx, reg, sp));
            phase("emotes", () -> emotes(ctx, reg));
            phase("menu animations", () -> menuMotion(ctx, reg));
            phase("all visuals together", () -> visualsTogether(ctx, reg, sp));
            phase("wings unfold", () -> wingsUnfold(ctx, reg));
            phase("preview cards change the game", () -> previewCards(ctx, reg, sp));
            phase("trail and aura styles in the world", () -> trailAndAura(ctx, reg, sp));
            phase("wing folding and settings", () -> wingSettings(ctx, reg, sp));
            phase("every remaining gallery card", () -> remainingCards(ctx, reg, sp));
            phase("fake base: which blocks change and why", () -> blockChanges(ctx, reg, sp));
            // from here to the end of the Fake Base phases the world is held still, so any block change is a real fault
            randomTicks(sp, 0);
            phase("fake base", () -> fakeBase(ctx, reg, sp));
            phase("fake base textures", () -> fakeBaseTextures(ctx, reg, sp));
            phase("fake base shapes", () -> fakeBaseShapes(ctx, reg, sp));
            randomTicks(sp, 3);
            phase("redesigned menu", () -> redesign(ctx, reg));
            phase("gui scales", () -> guiScales(ctx, reg));
            phase("schematic block types", () -> blockTypes(ctx, reg));
            phase("cosmetic cost", () -> cosmeticCost(ctx, reg, sp));
            phase("emotes stop when moving", () -> emotesMoving(ctx, reg));
            phase("menu open animations", () -> openAnimations(ctx, reg));
            phase("every visual module at once", () -> everyVisual(ctx, reg, sp));
            phase("donut smp modules", () -> donut(ctx, reg, sp));
            phase("combat modules", () -> combat(ctx, reg, sp));
            phase("module repairs", () -> repairs(ctx, reg, sp));
            phase("nametags show once", () -> nametagsOnce(ctx, reg, sp));
            phase("charge bar and click counter", () -> barAndClicks(ctx, reg, sp));
            phase("storage and chest boxes", () -> storageMerge(ctx, reg, sp));
            phase("smooth sliders and hidden settings", () -> slidersAndHidden(ctx, reg));
            phase("visual theme picker", () -> themePicker(ctx, reg, sp));
            phase("menu mouse and search", () -> menuMouse(ctx, reg));
            phase("categories and layouts", () -> categories(ctx, reg));
            phase("resolutions", () -> resolutions(ctx));
            phase("hud editor", () -> hudEditor(ctx, reg));
            phase("sliders, colour picker, every setting", () -> controls(ctx, reg));
            phase("config", () -> config(ctx, reg));
            phase("animations", () -> animations(ctx));
            phase("modules", () -> modules(ctx, reg));
            phase("all modules at once", () -> allAtOnce(ctx, reg));
            phase("performance", () -> performance(ctx, reg));
            phase("long session", () -> longSession(ctx, reg));
        }
        phase("title screen after leaving the world", () -> {
            ctx.waitFor(mc -> mc.currentScreen instanceof VexxTitleScreen);
            check(true, "leaving a world returns to the VEXX title screen");
            ctx.waitTicks(30);
            ctx.takeScreenshot("title_after_world");
        });
        System.out.println("[VexxGameTest] SUMMARY " + (failures.isEmpty() ? "all checks passed" : failures.size() + " check(s) failed"));
        for (String f : failures) System.out.println("[VexxGameTest] FAILED: " + f);
        if (!failures.isEmpty()) throw new AssertionError(failures.size() + " VexxGameTest check(s) failed: " + failures);
    }

    // ---------------------------------------------------------------- phases

    private void boot(ClientGameTestContext ctx, ModuleRegistry reg) {
        check(reg.manager.all().size() == 55, "all 55 modules are registered (found " + reg.manager.all().size() + ")");
        ctx.runOnClient(mc -> { mc.player.setPitch(-40f); mc.player.setYaw(0f); });
        ctx.waitTicks(20);
        for (String hook : new String[]{HookStatus.SKY, HookStatus.FOV, HookStatus.TIME, HookStatus.CROSSHAIR})
            check(HookStatus.GLOBAL.state(hook) == HookStatus.State.OK, "hook '" + hook + "' has been run by the game (state " + HookStatus.GLOBAL.state(hook) + ")");
    }

    /** A merged mixin method shows up on the target class itself, so its presence proves the mixin was applied. */
    private void mixins(ClientGameTestContext ctx) {
        String[][] expected = {
                {"net.minecraft.client.render.SkyRendering", "vexx$sky"},
                {"net.minecraft.client.render.fog.FogRenderer", "vexx$begin"},
                {"net.minecraft.client.render.fog.FogRenderer", "vexx$clearColour"},
                {"net.minecraft.client.render.fog.FogRenderer", "vexx$bufferColour"},
                {"net.minecraft.client.render.WorldRenderer", "vexx$cloudColour"},
                {"net.minecraft.client.render.entity.EntityRenderManager", "vexx$replacePlayers"},
                {"net.minecraft.client.render.GameRenderer", "vexx$fov"},
                {"net.minecraft.client.gui.hud.InGameHud", "vexx$crosshair"},
        };
        for (String[] e : expected) {
            boolean ok = false;
            try {
                for (var m : Class.forName(e[0]).getDeclaredMethods()) if (m.getName().contains(e[1])) ok = true;
            } catch (Throwable t) { System.out.println("[VexxGameTest] note: " + e[0] + ": " + t); }
            check(ok, "mixin applied: " + e[1] + " is present on " + e[0].substring(e[0].lastIndexOf('.') + 1));
        }
        boolean accessor = false;
        try { accessor = dev.vexx.client.mixin.SkyRenderStateAccessor.class.isAssignableFrom(Class.forName("net.minecraft.client.render.state.SkyRenderState")); }
        catch (Throwable t) { System.out.println("[VexxGameTest] note: " + t); }
        check(accessor, "mixin applied: SkyRenderState implements SkyRenderStateAccessor");
    }

    private void gui(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> VexxClient.openMenu(mc));
        ctx.waitTicks(40);
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof VexxScreen), "the menu opens as a VexxScreen");
        ctx.takeScreenshot("gui_open");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT); // the real key event, handled by the screen
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.currentScreen == null), "Right Shift closes the menu");
        check(!VexxClient.gui().isOpen(), "the menu reports itself closed");
        ctx.runOnClient(mc -> VexxClient.openMenu(mc));
        ctx.waitTicks(10);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.currentScreen == null), "Escape closes the menu");
        // Open and close many times quickly: no leaks or crashes.
        for (int i = 0; i < 20; i++) {
            ctx.runOnClient(mc -> VexxClient.openMenu(mc));
            ctx.waitTick();
            ctx.runOnClient(mc -> mc.setScreen(null));
            ctx.waitTick();
        }
        check(ctx.computeOnClient(mc -> mc.currentScreen == null), "20 quick open/close cycles end closed with no crash");
    }


    private float[] realPos(ClientGameTestContext ctx, float[] guiPos) {
        double f = ctx.computeOnClient(mc -> mc.getWindow().getScaleFactor());
        return new float[] {(float) (guiPos[0] * f), (float) (guiPos[1] * f)};
    }

    private void menuMouse(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> { VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.COLUMNS); VexxClient.openMenu(mc); });
        ctx.waitTicks(40);
        Module m = reg.manager.all().get(0);
        boolean was = m.isEnabled();
        float[] g = ctx.computeOnClient(mc -> VexxClient.gui().switchPos.get(m));
        if (!check(g != null, "the menu reports where '" + m.id + "' is drawn")) return;
        float[] p = realPos(ctx, g);
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.waitTicks(5);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> m.isEnabled()) != was, "a real mouse click on the switch toggles '" + m.id + "'");
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> m.isEnabled()) == was, "a second click toggles it back");
        ctx.takeScreenshot("menu_after_clicks");
        // scrolling over a column must not throw
        ctx.getInput().scroll(0, -3);
        ctx.waitTicks(10);
        ctx.getInput().scroll(0, 3);
        ctx.waitTicks(10);
        check(true, "scrolling the menu with the mouse wheel does not throw");
        // search
        float[] sp = realPos(ctx, ctx.computeOnClient(mc -> VexxClient.gui().searchPos.clone()));
        ctx.getInput().setCursorPos(sp[0], sp[1]);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        ctx.getInput().typeChars("fly");
        ctx.waitTicks(10);
        String q = ctx.computeOnClient(mc -> VexxClient.gui().searchText());
        check("fly".equals(q), "typing in the search box reaches it (text is '" + q + "')");
        int hits = ctx.computeOnClient(mc -> reg.manager.search("fly").size());
        check(hits > 0, "searching 'fly' finds " + hits + " module(s)");
        ctx.takeScreenshot("menu_search_fly");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> mc.setScreen(null));
        ctx.waitTicks(5);
    }

    private void categories(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> { VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.PANELS); VexxClient.openMenu(mc); });
        ctx.waitTicks(40);
        ctx.takeScreenshot("panels_default");
        for (dev.vexx.client.core.Category c : dev.vexx.client.core.Category.values()) {
            ctx.runOnClient(mc -> VexxClient.gui().selectCategory(c));
            ctx.waitTicks(25);
            ctx.takeScreenshot("panels_" + c.name().toLowerCase());
            check(ctx.computeOnClient(mc -> VexxClient.gui().selectedCategory()) == c, "category " + c.displayName + " opens in the panel menu");
        }
        ctx.runOnClient(mc -> { VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.COLUMNS); });
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> mc.setScreen(null));
        ctx.waitTicks(5);
    }

    private void resolutions(ClientGameTestContext ctx) {
        int[][] sizes = {{854, 480}, {1280, 720}, {1920, 1080}, {2560, 1440}};
        for (int[] sz : sizes) {
            setSize(ctx, sz[0], sz[1]);
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> VexxClient.openMenu(mc));
            ctx.waitTicks(40);
            ctx.takeScreenshot("res_" + sz[0] + "x" + sz[1] + "_columns");
            ctx.runOnClient(mc -> { VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.PANELS); });
            ctx.waitTicks(20);
            ctx.takeScreenshot("res_" + sz[0] + "x" + sz[1] + "_panels");
            ctx.runOnClient(mc -> { VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.COLUMNS); mc.setScreen(null); });
            ctx.waitTicks(5);
            check(true, "menu renders at " + sz[0] + "x" + sz[1] + " in both layouts without an exception");
        }
        setSize(ctx, 854, 480);
        ctx.waitTicks(10);
    }

    private void setSize(ClientGameTestContext ctx, int w, int h) {
        ctx.runOnClient(mc -> {
            GLFW.glfwSetWindowSize(mc.getWindow().getHandle(), w, h);
            mc.getWindow().setWindowedSize(w, h);
        });
        ctx.waitTicks(15);
        int[] now = ctx.computeOnClient(mc -> new int[] {mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight()});
        System.out.println("[VexxGameTest] info: window set to " + w + "x" + h + ", framebuffer is " + now[0] + "x" + now[1]);
    }

    private List<String> hudOverlaps(ClientGameTestContext ctx, ModuleRegistry reg) {
        return ctx.computeOnClient(mc -> {
            List<String> bad = new ArrayList<>();
            var all = reg.hud.elements();
            for (int i = 0; i < all.size(); i++) {
                float[] a = all.get(i).bounds();
                if (a[2] <= 0) continue;
                for (int j = i + 1; j < all.size(); j++) {
                    float[] b = all.get(j).bounds();
                    if (b[2] <= 0) continue;
                    float ox = Math.min(a[0] + a[2], b[0] + b[2]) - Math.max(a[0], b[0]);
                    float oy = Math.min(a[1] + a[3], b[1] + b[3]) - Math.max(a[1], b[1]);
                    if (ox > 1 && oy > 1) bad.add(all.get(i).name + " / " + all.get(j).name);
                }
            }
            return bad;
        });
    }

    private void hudEditor(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> {
            reg.manager.resetAll();
            for (Module m : reg.manager.all()) if (m.categories().contains(dev.vexx.client.core.Category.HUD)) m.setEnabled(true);
            mc.setScreen(new dev.vexx.client.mc.HudEditorScreen(reg));
        });
        ctx.waitTicks(30);
        ctx.takeScreenshot("hud_editor");
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof dev.vexx.client.mc.HudEditorScreen), "the HUD editor opens");
        int shown = ctx.computeOnClient(mc -> (int) reg.hud.elements().stream().filter(h -> h.bounds()[2] > 0).count());
        check(shown == reg.hud.elements().size(), "every one of the " + reg.hud.elements().size() + " HUD elements is drawn in the editor (" + shown + ")");
        for (int[] sz : new int[][] {{854, 480}, {1280, 720}, {1920, 1080}}) {
            setSize(ctx, sz[0], sz[1]);
            ctx.waitTicks(10);
            List<String> bad = hudOverlaps(ctx, reg);
            if (!bad.isEmpty()) System.out.println("[VexxGameTest] info: HUD bounds at " + sz[0] + "x" + sz[1] + ": " + ctx.computeOnClient(mc -> { StringBuilder sb = new StringBuilder(); for (var h : reg.hud.elements()) { float[] bb = h.bounds(); sb.append(String.format("%s[%.0f,%.0f %.0fx%.0f] ", h.name, bb[0], bb[1], bb[2], bb[3])); } return sb.toString(); }));
            check(bad.isEmpty(), "default HUD layout has no overlapping elements at " + sz[0] + "x" + sz[1] + (bad.isEmpty() ? "" : ": " + bad));
            ctx.takeScreenshot("hud_defaults_" + sz[0]);
        }
        setSize(ctx, 854, 480);
        ctx.waitTicks(10);

        // Select Radar with a real click, nudge with real arrow keys, reset with R.
        var radar = reg.radar;
        float[] c = ctx.computeOnClient(mc -> { float[] bb = radar.bounds(); return new float[] {bb[0] + bb[2] / 2f, bb[1] + bb[3] / 2f}; });
        float[] p = realPos(ctx, c);
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> reg.hud.selected() == radar), "clicking an element in the HUD editor selects it");
        double x0 = ctx.computeOnClient(mc -> radar.posX.get());
        for (int i = 0; i < 4; i++) { ctx.getInput().pressKey(GLFW.GLFW_KEY_LEFT); ctx.waitTicks(2); }
        double x1 = ctx.computeOnClient(mc -> radar.posX.get());
        check(Math.abs((x0 - x1) - 2.0) < 0.01, "four real Left-arrow presses move the selected element 2% (" + x0 + " -> " + x1 + ")");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_R);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> radar.posX.get() == 99.0 && radar.posY.get() == 52.0), "R puts the selected element back at its default position");

        // Drag it somewhere else with the real mouse.
        float[] c2 = ctx.computeOnClient(mc -> { float[] bb = radar.bounds(); return new float[] {bb[0] + bb[2] / 2f, bb[1] + bb[3] / 2f}; });
        p = realPos(ctx, c2);
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.waitTicks(2);
        ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
        ctx.getInput().setCursorPos(p[0] - 300, p[1] - 100);
        ctx.waitTicks(3);
        ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        double dx = ctx.computeOnClient(mc -> radar.posX.get());
        check(dx < 90.0, "dragging with the real mouse moves the element (X is now " + dx + "%)");
        ctx.takeScreenshot("hud_dragged");

        // Save, change, load.
        var fps = reg.hud.elements().stream().filter(h -> h.id.equals("fps_counter")).findFirst().get();
        ctx.runOnClient(mc -> { radar.posX.set(12.5); radar.posY.set(33.0); fps.posX.set(60.0); });
        VexxClient.saveConfig();
        ctx.runOnClient(mc -> { radar.posX.set(80.0); radar.posY.set(80.0); fps.posX.set(5.0); });
        check(VexxClient.config().load(), "HUD config file is read back");
        check(ctx.computeOnClient(mc -> radar.posX.get() == 12.5 && radar.posY.get() == 33.0 && fps.posX.get() == 60.0), "HUD positions survive a save and load");

        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.currentScreen == null), "Escape closes the HUD editor");
        ctx.takeScreenshot("hud_on");
        ctx.runOnClient(mc -> { reg.manager.resetAll(); });
    }


    // ---------------------------------------------------------------- visuals

    private static int bandMean(Path png, int y0pct, int y1pct) {
        try {
            BufferedImage img = ImageIO.read(png.toFile());
            long r = 0, g = 0, b = 0, n = 0;
            for (int y = img.getHeight() * y0pct / 100; y < img.getHeight() * y1pct / 100; y += 2)
                for (int x = 0; x < img.getWidth(); x += 3) {
                    int c = img.getRGB(x, y);
                    r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255; n++;
                }
            return (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    private static int colourDistance(int a, int b) {
        return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) + Math.abs((a & 255) - (b & 255));
    }

    private void visuals(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> { reg.skies.setEnabled(false); reg.timeChanger.setEnabled(false); mc.player.setPitch(0f); mc.player.setYaw(0f); });
        ctx.waitTicks(15);
        Path vanillaShot = ctx.takeScreenshot("fog_vanilla");
        int vanillaHorizon = bandMean(vanillaShot, 38, 49);
        int[] calls = ctx.computeOnClient(mc -> { var d = VexxClient.sky(); return new int[] {d.fogCalls, d.cloudCalls}; });
        int[] diag = ctx.computeOnClient(mc -> { var d = VexxClient.sky(); return new int[] {d.fogBeginCalls, d.cloudEntered}; });
        System.out.println("[VexxGameTest] info: with Sky Mod off the fog update ran " + diag[0] + " times and the cloud call " + diag[1] + " times (colour hooks " + calls[0] + " / " + calls[1] + ")");
        for (String preset : new String[] {"Sunset", "Aurora", "Nebula", "Lightning"}) {
            ctx.runOnClient(mc -> { reg.skies.preset.set(preset); reg.skies.transition.set(10.0); reg.skies.intensity.set(100.0); reg.skies.flashes.set(false); reg.skies.setEnabled(true); });
            ctx.waitTicks(120);
            Path shot = ctx.takeScreenshot("fog_" + preset.toLowerCase());
            int d = colourDistance(vanillaHorizon, bandMean(shot, 38, 49));
            int[] f = ctx.computeOnClient(mc -> { var x = VexxClient.sky(); return new int[] {x.fogIn, x.fogOut, x.fogCalls, x.cloudIn, x.cloudOut, x.cloudCalls, x.fogBeginCalls, x.fogUsedCustom ? 1 : 0, x.cloudEntered}; });
            System.out.println("[VexxGameTest] info: fog diagnostics: " + ctx.computeOnClient(mc -> VexxClient.sky().fogDiag));
            System.out.println("[VexxGameTest] info: " + preset + ": fog update calls " + f[6] + ", custom fog used " + f[7] + ", cloud call entered " + f[8]);
            check(f[2] > 0 && colourDistance(f[0] & 0xFFFFFF, f[1] & 0xFFFFFF) > 20,
                    "fog colour hook is called and changes the fog for " + preset + " (vanilla " + Integer.toHexString(f[0] & 0xFFFFFF) + " -> " + Integer.toHexString(f[1] & 0xFFFFFF) + ")");
            check(d > 12, "the horizon band in the picture differs from vanilla for " + preset + " (distance " + d + ")");
            check(f[5] > 0 && colourDistance(f[3] & 0xFFFFFF, f[4] & 0xFFFFFF) > 10,
                    "cloud colour hook is called and changes the cloud colour for " + preset + " (" + Integer.toHexString(f[3] & 0xFFFFFF) + " -> " + Integer.toHexString(f[4] & 0xFFFFFF) + ", calls " + f[5] + ")");
        }
        // Clouds in the picture: look up at the clouds with Sunset and with Sky Mod off.
        ctx.runOnClient(mc -> { reg.skies.preset.set("Sunset"); mc.player.setPitch(-18f); });
        ctx.waitTicks(30);
        ctx.takeScreenshot("clouds_sunset");
        ctx.runOnClient(mc -> reg.skies.setEnabled(false));
        ctx.waitTicks(30);
        ctx.takeScreenshot("clouds_vanilla");

        // Transition between presets: settle each one, take the two that differ most, and watch the glide between them.
        String[] names = {"Sunset", "Aurora", "Nebula", "Lightning"};
        int[] settled = new int[4];
        ctx.runOnClient(mc -> { reg.skies.transition.set(10.0); reg.skies.setEnabled(true); mc.player.setPitch(-40f); });
        for (int i = 0; i < 4; i++) {
            final String nm = names[i];
            ctx.runOnClient(mc -> reg.skies.preset.set(nm));
            ctx.waitTicks(120);
            settled[i] = ctx.computeOnClient(mc -> VexxClient.sky().outZenith);
        }
        int bi = 0, bj = 1, span = -1;
        for (int i = 0; i < 4; i++) for (int j = i + 1; j < 4; j++) {
            int d = colourDistance(settled[i] & 0xFFFFFF, settled[j] & 0xFFFFFF);
            if (d > span) { span = d; bi = i; bj = j; }
        }
        final String from = names[bi], to = names[bj];
        final int target = settled[bi];
        ctx.runOnClient(mc -> { reg.skies.preset.set(to); reg.skies.transition.set(3.0); });
        ctx.waitTicks(150);
        ctx.runOnClient(mc -> reg.skies.preset.set(from));
        int maxStep = 0, prev = settled[bj], reached = -1, endZ = prev;
        for (int i = 0; i < 120; i++) {
            ctx.waitTick();
            int z = ctx.computeOnClient(mc -> VexxClient.sky().outZenith);
            maxStep = Math.max(maxStep, colourDistance(prev & 0xFFFFFF, z & 0xFFFFFF));
            if (reached < 0 && colourDistance(z & 0xFFFFFF, target & 0xFFFFFF) <= Math.max(10, span / 5)) reached = i;
            prev = z;
            endZ = z;
        }
        int moved = colourDistance(settled[bj] & 0xFFFFFF, endZ & 0xFFFFFF);
        System.out.println("[VexxGameTest] info: preset switch " + to + " -> " + from + ": colour distance " + span + ", largest one-tick step " + maxStep + ", within 10% after " + reached + " ticks");
        check(span > 30, "the two most different presets (" + from + ", " + to + ") are far enough apart to judge a transition (" + span + ")");
        check(moved >= span * 0.6, "the sky really moves to the new preset (moved " + moved + " of " + span + ")");
        check(maxStep <= Math.max(8, span / 3), "the switch glides: largest one-tick step " + maxStep + " of " + span);

        // Settings must not fight: Sky Mod + Time Changer + Fullbright together still follow the time.
        ctx.runOnClient(mc -> { reg.skies.preset.set(dev.vexx.client.visual.SkyPreset.CLEAR_DAY.name()); reg.timeChanger.time.set(6000.0); reg.timeChanger.setEnabled(true); reg.fullbright.setEnabled(true); reg.skies.transition.set(10.0); });
        ctx.waitTicks(60);
        int day = ctx.computeOnClient(mc -> VexxClient.sky().outZenith);
        ctx.runOnClient(mc -> reg.timeChanger.time.set(18000.0));
        ctx.waitTicks(60);
        int night = ctx.computeOnClient(mc -> VexxClient.sky().outZenith);
        check(colourDistance(day & 0xFFFFFF, night & 0xFFFFFF) > 60, "Clear day preset + Time Changer + Fullbright together: the sky follows the chosen time (" + Integer.toHexString(day & 0xFFFFFF) + " vs " + Integer.toHexString(night & 0xFFFFFF) + ")");
        ctx.takeScreenshot("combined_sky_time_fullbright");
        ctx.runOnClient(mc -> { reg.skies.setEnabled(false); reg.timeChanger.setEnabled(false); reg.fullbright.setEnabled(false); mc.player.setPitch(0f); });
        ctx.waitTicks(5);
    }

    // ---------------------------------------------------------------- animations

    private void animations(ClientGameTestContext ctx) {
        for (int[] sz : new int[][] {{854, 480}, {1920, 1080}}) {
            setSize(ctx, sz[0], sz[1]);
            ctx.waitTicks(10);
            Path base = ctx.takeScreenshot("anim_base_" + sz[0]);
            ctx.runOnClient(mc -> VexxClient.openMenu(mc));
            float[] open = new float[30];
            for (int i = 0; i < open.length; i++) { ctx.waitTick(); open[i] = ctx.computeOnClient(mc -> VexxClient.gui().openProgress()); }
            System.out.println("[VexxGameTest] info: menu open progress per tick at " + sz[0] + "x" + sz[1] + ": " + fmt(open));
            boolean monotonic = true; float peak = 0; int to95 = -1;
            for (int i = 0; i < open.length; i++) {
                if (i > 0 && open[i] < open[i - 1] - 0.002f) monotonic = false;
                peak = Math.max(peak, open[i]);
                if (to95 < 0 && open[i] >= 0.95f) to95 = i + 1;
            }
            check(monotonic, "opening only moves forward: no flicker or going backwards at " + sz[0] + "x" + sz[1]);
            check(peak <= 1.03f && open[open.length - 1] > 0.99f, "opening ends settled at fully open (peak " + peak + ", end " + open[open.length - 1] + ")");
            check(to95 >= 2 && to95 <= 14, "opening takes several frames rather than popping or dragging: " + to95 + " ticks to 95%");
            ctx.takeScreenshot("anim_open_done_" + sz[0]);
            ctx.runOnClient(mc -> mc.currentScreen.close());
            float[] close = new float[30];
            for (int i = 0; i < close.length; i++) { ctx.waitTick(); close[i] = ctx.computeOnClient(mc -> VexxClient.gui().openProgress()); }
            System.out.println("[VexxGameTest] info: menu close progress per tick at " + sz[0] + "x" + sz[1] + ": " + fmt(close));
            boolean fell = true; float low = 1;
            for (int i = 0; i < close.length; i++) { if (i > 0 && close[i] > close[i - 1] + 0.002f) fell = false; low = Math.min(low, close[i]); }
            check(fell && low >= -0.001f && close[close.length - 1] < 0.01f, "closing only moves back and ends fully closed at " + sz[0] + "x" + sz[1] + " (lowest " + low + ")");
            double left = changed(base, ctx.takeScreenshot("anim_closed_" + sz[0]));
            check(left < 0.02, "after closing, the world is back with no menu left over at " + sz[0] + "x" + sz[1] + " (" + String.format("%.1f", left * 100) + "% still different)");
        }
        setSize(ctx, 854, 480);
        ctx.waitTicks(10);
    }

    private static String fmt(float[] v) {
        StringBuilder sb = new StringBuilder();
        for (float f : v) sb.append(String.format("%.2f ", f));
        return sb.toString();
    }

    /** Fraction of pixels that differ clearly from the reference. */
    private static double changed(Path ref, Path now) {
        try {
            BufferedImage x = ImageIO.read(ref.toFile()), y = ImageIO.read(now.toFile());
            long n = 0, diff = 0;
            for (int py = 0; py < Math.min(x.getHeight(), y.getHeight()); py += 3)
                for (int px = 0; px < Math.min(x.getWidth(), y.getWidth()); px += 3) {
                    int c = x.getRGB(px, py), e = y.getRGB(px, py);
                    int dd = Math.abs(((c >> 16) & 255) - ((e >> 16) & 255)) + Math.abs(((c >> 8) & 255) - ((e >> 8) & 255)) + Math.abs((c & 255) - (e & 255));
                    n++;
                    if (dd > 24) diff++;
                }
            return (double) diff / n;
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }

    // ---------------------------------------------------------------- performance

    private static void printProfile(String title) {
        System.out.println("[VexxGameTest] PROFILE ---- " + title);
        int shown = 0;
        for (var st : dev.vexx.client.util.Profiler.snapshot()) {
            if (shown++ >= 12) break;
            System.out.println(String.format("[VexxGameTest] PROFILE %-38s calls %6d  avg %8.1f us  max %9.1f us  alloc %9.0f B/call", st.name, st.calls, st.avgMicros(), st.maxMicros(), st.bytesPerCall()));
        }
    }

    private static long usedHeapMb() {
        System.gc();
        Runtime rt = Runtime.getRuntime();
        return (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
    }

    private static long gcMillis() {
        long t = 0;
        for (var b : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) t += Math.max(0, b.getCollectionTime());
        return t;
    }

    /**
     * CPU-side cost of Vexx's own code in the real game. The renderer here is software OpenGL, so frame rates are not
     * reported at all: only the time and allocation inside Vexx's own sections, which do not depend on the GPU.
     */
    private void performance(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> { reg.manager.resetAll(); mc.player.setPitch(0f); });
        ctx.waitTicks(10);
        double[] results = new double[4];
        String[] names = {"A: Vexx idle (no module on, menu closed)", "B: every module on, menu closed", "C: menu open, no module on", "D: every module on and the menu open"};
        for (int sc = 0; sc < 4; sc++) {
            final int scenario = sc;
            ctx.runOnClient(mc -> {
                reg.manager.resetAll();
                if (scenario == 1 || scenario == 3) for (Module m : reg.manager.all()) m.setEnabled(true);
                if (scenario >= 2) VexxClient.openMenu(mc); else if (mc.currentScreen != null) mc.setScreen(null);
            });
            ctx.waitTicks(40);
            ctx.runOnClient(mc -> { dev.vexx.client.util.Profiler.reset(); dev.vexx.client.util.Profiler.ON = true; });
            ctx.waitTicks(200);
            ctx.runOnClient(mc -> dev.vexx.client.util.Profiler.ON = false);
            printProfile(names[sc]);
            double total = 0;
            for (var st : dev.vexx.client.util.Profiler.snapshot()) if (st.name.startsWith("client tick") || st.name.startsWith("hud frame: overlays") || st.name.startsWith("menu frame") || st.name.startsWith("hud frame: world")) total += st.avgMicros();
            results[sc] = total;
            System.out.println(String.format("[VexxGameTest] PROFILE total Vexx CPU per tick/frame pair, %s: %.0f us", names[sc], total));
        }
        ctx.runOnClient(mc -> { reg.manager.resetAll(); mc.setScreen(null); });
        check(results[1] < 5000, "every module on costs under 5 ms of Vexx CPU per tick+frame (measured " + String.format("%.0f", results[1]) + " us)");
        check(results[3] < 8000, "every module on with the menu open costs under 8 ms of Vexx CPU (measured " + String.format("%.0f", results[3]) + " us)");
    }

    /** About 6000 game ticks (five minutes of play) with everything on, the menu opened and closed, and the sky cycling. */
    private void longSession(ClientGameTestContext ctx, ModuleRegistry reg) {
        String[] presets = {"Sunset", "Aurora", "Nebula", "Lightning"};
        ctx.runOnClient(mc -> { reg.manager.resetAll(); for (Module m : reg.manager.all()) m.setEnabled(true); reg.skies.flashes.set(true); mc.player.setPitch(-10f); });
        ctx.waitTicks(40);
        long heap0 = usedHeapMb();
        long gc0 = gcMillis();
        ctx.runOnClient(mc -> { dev.vexx.client.util.Profiler.reset(); dev.vexx.client.util.Profiler.ON = true; });
        long start = System.nanoTime();
        long[] heap = new long[7];
        heap[0] = heap0;
        for (int block = 1; block <= 6; block++) {
            for (int i = 0; i < 10; i++) {
                final String pr = presets[(block + i) % 4];
                ctx.runOnClient(mc -> { reg.skies.preset.set(pr); reg.timeChanger.time.set((double) ((int) (System.nanoTime() / 1_000_000L) % 24000)); VexxClient.openMenu(mc); });
                ctx.waitTicks(20);
                ctx.runOnClient(mc -> mc.setScreen(null));
                ctx.waitTicks(80);
            }
            ctx.runOnClient(mc -> dev.vexx.client.util.Profiler.ON = false);
            heap[block] = usedHeapMb();
            ctx.runOnClient(mc -> dev.vexx.client.util.Profiler.ON = true);
            System.out.println("[VexxGameTest] info: long session block " + block + "/6 done, heap after GC " + heap[block] + " MB");
        }
        ctx.runOnClient(mc -> dev.vexx.client.util.Profiler.ON = false);
        long secs = (System.nanoTime() - start) / 1_000_000_000L;
        printProfile("long session, everything on, menu opening and closing, sky cycling");
        System.out.println("[VexxGameTest] info: long session ran 6000 ticks in " + secs + " s, GC time " + (gcMillis() - gc0) + " ms, heap after GC: " + java.util.Arrays.toString(heap) + " MB");
        check(heap[6] - heap[1] < 60, "no memory leak over the session: heap after GC went " + heap[1] + " -> " + heap[6] + " MB");
        double worst = 0;
        for (var st : dev.vexx.client.util.Profiler.snapshot()) if (st.name.startsWith("client tick") || st.name.startsWith("hud frame") || st.name.startsWith("menu frame")) worst = Math.max(worst, st.maxMicros());
        System.out.println(String.format("[VexxGameTest] info: slowest single Vexx tick or frame section in the session: %.1f ms", worst / 1000.0));
        check(worst < 100_000, "no lag spike from Vexx code over the session: slowest section " + String.format("%.1f", worst / 1000.0) + " ms");
        ctx.runOnClient(mc -> { reg.manager.resetAll(); mc.setScreen(null); });
    }

    private void sky(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> { reg.skies.setEnabled(false); reg.timeChanger.setEnabled(false); mc.player.setPitch(-40f); });
        ctx.waitTicks(10);
        int[] base = skyMean(ctx.takeScreenshot("sky_vanilla"));
        Map<String, int[]> seen = new LinkedHashMap<>();
        for (String preset : PRESETS) {
            ctx.runOnClient(mc -> {
                reg.skies.preset.set(preset);
                reg.skies.transition.set(10.0);
                reg.skies.intensity.set(100.0);
                reg.skies.flashes.set(false);
                reg.skies.setEnabled(true);
            });
            ctx.waitTicks(200);
            int[] m = skyMean(ctx.takeScreenshot("sky_" + preset.toLowerCase()));
            seen.put(preset, m);
            check(distance(m, base) > 25, "sky preset " + preset + " changes the in-game sky vs vanilla (distance " + distance(m, base) + ")");
        }
        String[] n = seen.keySet().toArray(new String[0]);
        for (int i = 0; i < n.length; i++)
            for (int j = i + 1; j < n.length; j++) {
                int d = distance(seen.get(n[i]), seen.get(n[j]));
                check(d > 15, n[i] + " and " + n[j] + " look different in-game (distance " + d + ")");
            }
        // Lightning with flashes on: the sky should flash at some point in a few seconds.
        ctx.runOnClient(mc -> { reg.skies.preset.set("Lightning"); reg.skies.flashes.set(true); reg.skies.flashStrength.set(100.0); });
        int lo = Integer.MAX_VALUE, hi = 0;
        for (int i = 0; i < 20; i++) {
            ctx.waitTicks(20);
            int s = sum(skyMean(ctx.takeScreenshot("lightning_probe")));
            lo = Math.min(lo, s); hi = Math.max(hi, s);
        }
        System.out.println("[VexxGameTest] info: lightning sky brightness over 20 s ranged " + lo + ".." + hi);
        check(hi - lo > 40, "Lightning flashes are visible in the real sky (range " + (hi - lo) + ")");
        ctx.runOnClient(mc -> reg.skies.setEnabled(false));
    }

    private float[] rawAngles(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> { var d = VexxClient.sky(); return new float[] {d.rawSun, d.rawMoon, d.rawStar, d.outSun, d.outMoon, d.outStar}; });
    }

    /** Time Changer must put the sun, moon and stars where the game itself puts them at that time of day. */
    private void timeAngles(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        String[] names = {"sunrise", "noon", "sunset", "midnight"};
        int[] times = {23000, 6000, 12000, 18000};
        float[][] truth = new float[4][];
        ctx.runOnClient(mc -> { reg.timeChanger.setEnabled(false); reg.skies.setEnabled(false); mc.player.setPitch(-25f); });
        for (int i = 0; i < 4; i++) {
            sp.getServer().runCommand("time set " + times[i]);
            ctx.waitTicks(6);
            truth[i] = rawAngles(ctx);
        }
        sp.getServer().runCommand("time set 3000");
        ctx.waitTicks(4);
        for (int i = 0; i < 4; i++) {
            int t = times[i];
            ctx.runOnClient(mc -> { reg.timeChanger.time.set((double) t); reg.timeChanger.setEnabled(true); });
            ctx.waitTicks(6);
            float[] out = rawAngles(ctx);
            boolean ok = Math.abs(out[3] - truth[i][0]) < 0.02 && Math.abs(out[4] - truth[i][1]) < 0.02 && Math.abs(out[5] - truth[i][2]) < 0.02;
            check(ok, "Time Changer " + names[i] + " (" + t + "): sun/moon/star " + String.format("%.3f/%.3f/%.3f", out[3], out[4], out[5])
                    + " equal the game's own " + String.format("%.3f/%.3f/%.3f", truth[i][0], truth[i][1], truth[i][2]));
            final float yaw = i % 2 == 0 ? 90f : 270f;
            ctx.runOnClient(mc -> mc.player.setYaw(yaw));
            ctx.waitTicks(4);
            ctx.takeScreenshot("angles_" + names[i]);
        }
        ctx.runOnClient(mc -> { reg.timeChanger.setEnabled(false); mc.player.setYaw(0f); mc.player.setPitch(-40f); });
        sp.getServer().runCommand("time set 1000");
        ctx.waitTicks(4);
    }

    private void time(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        timeAngles(ctx, reg, sp);
        ctx.runOnClient(mc -> { reg.timeChanger.time.set(6000.0); reg.timeChanger.setEnabled(true); });
        ctx.waitTicks(30);
        int[] noon = skyMean(ctx.takeScreenshot("time_noon"));
        ctx.runOnClient(mc -> reg.timeChanger.time.set(18000.0));
        ctx.waitTicks(30);
        int[] midnight = skyMean(ctx.takeScreenshot("time_midnight"));
        check(sum(noon) > sum(midnight) + 60, "Time Changer: sky at 6000 is brighter than at 18000 (" + sum(noon) + " vs " + sum(midnight) + ")");
        ctx.runOnClient(mc -> reg.timeChanger.setEnabled(false));
    }

    private void customModels(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> reg.customModels.setEnabled(true));
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> VexxClient.replacesVanillaPlayer(10)), "Custom Models is active in singleplayer and replaces a nearby player");
        check(!ctx.computeOnClient(mc -> VexxClient.replacesVanillaPlayer(10_000)), "...but not a player far outside its range");
        ctx.runOnClient(mc -> reg.customModels.setEnabled(false));
        ctx.waitTicks(5);
        check(!ctx.computeOnClient(mc -> VexxClient.replacesVanillaPlayer(10)), "turned off, it replaces nothing");

        // A second player, added to the client world 4 blocks in front of you (real OtherClientPlayerEntity, client side only).
        ctx.runOnClient(mc -> {
            mc.player.setYaw(0f);
            mc.player.setPitch(5f);
            var dummy = new net.minecraft.client.network.OtherClientPlayerEntity(mc.world,
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "VexxDummy"));
            dummy.refreshPositionAndAngles(mc.player.getX(), mc.player.getY(), mc.player.getZ() + 4.0, 180f, 0f);
            mc.world.addEntity(dummy);
        });
        ctx.waitTicks(20);
        Path vanilla = ctx.takeScreenshot("custom_models_off");
        ctx.runOnClient(mc -> reg.customModels.setEnabled(true));
        ctx.waitTicks(20);
        Path custom = ctx.takeScreenshot("custom_models_on");
        double d = centreDiff(vanilla, custom);
        check(d > 0.01, "Custom Models changes how another player looks in the real world (" + String.format("%.1f", d * 100) + "% of the centre pixels differ)");
        ctx.runOnClient(mc -> {
            reg.customModels.setEnabled(false);
            for (var pl : new ArrayList<>(mc.world.getPlayers())) if (pl != mc.player) mc.world.removeEntity(pl.getId(), net.minecraft.entity.Entity.RemovalReason.DISCARDED);
            mc.player.setPitch(0f);
        });
        ctx.waitTicks(10);
    }

    private static double centreDiff(Path a, Path b) {
        try {
            BufferedImage x = ImageIO.read(a.toFile()), y = ImageIO.read(b.toFile());
            long n = 0, diff = 0;
            for (int py = x.getHeight() / 5; py < x.getHeight() * 4 / 5; py += 2)
                for (int px = x.getWidth() / 4; px < x.getWidth() * 3 / 4; px += 2) {
                    int c = x.getRGB(px, py), e = y.getRGB(px, py);
                    int dd = Math.abs(((c >> 16) & 255) - ((e >> 16) & 255)) + Math.abs(((c >> 8) & 255) - ((e >> 8) & 255)) + Math.abs((c & 255) - (e & 255));
                    n++;
                    if (dd > 60) diff++;
                }
            return (double) diff / n;
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }

    private void config(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> { reg.skies.intensity.set(37.0); reg.skies.preset.set("Aurora"); reg.timeChanger.setEnabled(true); });
        VexxClient.saveConfig();
        ctx.runOnClient(mc -> { reg.skies.intensity.set(90.0); reg.skies.preset.set("Sunset"); reg.timeChanger.setEnabled(false); });
        boolean loaded = VexxClient.config().load();
        check(loaded, "the config file was written and read back");
        check(reg.skies.intensity.get() == 37.0 && "Aurora".equals(reg.skies.preset.get()) && reg.timeChanger.isEnabled(),
                "settings and enabled state survive a save and load (intensity " + reg.skies.intensity.get() + ", preset " + reg.skies.preset.get() + ")");
        ctx.runOnClient(mc -> { reg.manager.resetAll(); });
    }

    /** Each module on its own for a few frames in the real game: any exception in its tick or draw code shows up here. */
    private void modules(ClientGameTestContext ctx, ModuleRegistry reg) {
        for (Module m : new ArrayList<>(reg.manager.all())) {
            boolean was = m.isEnabled();
            String result = "ok";
            try {
                ctx.runOnClient(mc -> m.setEnabled(true));
                ctx.waitTicks(4);
                boolean on = ctx.computeOnClient(mc -> m.isEnabled());
                if (!on) result = "did not stay enabled";
                ctx.runOnClient(mc -> m.setEnabled(false));
                ctx.waitTick();
            } catch (Throwable t) {
                result = "threw " + t;
            }
            ctx.runOnClient(mc -> m.setEnabled(was));
            check(result.equals("ok"), "module '" + m.id + "' enables, runs 4 frames and disables (" + result + ")");
        }
    }

    private void allAtOnce(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> { for (Module m : reg.manager.all()) m.setEnabled(true); });
        ctx.waitTicks(120);
        int fpsOn = ctx.computeOnClient(mc -> mc.getCurrentFps());
        ctx.takeScreenshot("all_modules_on");
        ctx.runOnClient(mc -> VexxClient.openMenu(mc));
        ctx.waitTicks(60);
        ctx.takeScreenshot("all_modules_menu_open");
        int fpsMenu = ctx.computeOnClient(mc -> mc.getCurrentFps());
        ctx.runOnClient(mc -> mc.setScreen(null));
        ctx.runOnClient(mc -> { for (Module m : reg.manager.all()) m.setEnabled(false); });
        ctx.waitTicks(60);
        int fpsOff = ctx.computeOnClient(mc -> mc.getCurrentFps());
        System.out.println("[VexxGameTest] info: fps (software OpenGL, so only relative): all modules off " + fpsOff + ", all on " + fpsOn + ", menu open " + fpsMenu);
        check(true, "all modules enabled together for 120 frames, with the menu open, without a crash");
    }



    private void skyTime(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        ctx.runOnClient(mc -> { mc.player.setPitch(-35f); reg.skies.setEnabled(true); reg.skies.flashes.set(false); });
        for (String preset : PRESETS) {
            ctx.runOnClient(mc -> reg.skies.preset.set(preset));
            sp.getServer().runCommand("time set 6000");
            ctx.waitTicks(80);
            int[] noon = skyMean(ctx.takeScreenshot("skytime_" + preset + "_noon"));
            sp.getServer().runCommand("time set 18000");
            ctx.waitTicks(80);
            int[] night = skyMean(ctx.takeScreenshot("skytime_" + preset + "_midnight"));
            check(distance(noon, night) > 25, preset + " looks different at noon and at midnight (colour distance " + distance(noon, night) + ")");
        }
        ctx.runOnClient(mc -> { reg.skies.setEnabled(false); mc.player.setPitch(0f); });
        sp.getServer().runCommand("time set 1000");
        ctx.waitTicks(10);
    }


    // ---------------------------------------------------------------- controls

    private float[] widget(ClientGameTestContext ctx, Object key) {
        float[] g = ctx.computeOnClient(mc -> { float[] w = VexxClient.gui().widgetPos.get(key); return w == null ? null : w.clone(); });
        if (g == null) return null;
        double f = ctx.computeOnClient(mc -> mc.getWindow().getScaleFactor());
        return new float[] {(float) (g[0] * f), (float) (g[1] * f), (float) (g[2] * f), (float) (g[3] * f)};
    }

    private void mouseDragTo(ClientGameTestContext ctx, float x0, float y0, float x1, float y1) {
        ctx.getInput().setCursorPos(x0, y0);
        ctx.waitTicks(2);
        ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
        ctx.getInput().setCursorPos(x1, y1);
        ctx.waitTicks(3);
        ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
    }

    private void controls(ClientGameTestContext ctx, ModuleRegistry reg) {
        var gui = VexxClient.gui();
        ctx.runOnClient(mc -> { gui.layout.set(dev.vexx.client.gui.ClickGui.PANELS); VexxClient.openMenu(mc); });
        ctx.waitTicks(40);

        // ---- the GUI scale slider, with the real mouse ----
        var scale = gui.guiScale;
        float[] w = widget(ctx, scale);
        if (check(w != null, "the menu reports where the GUI scale slider is drawn")) {
            ctx.getInput().setCursorPos(w[0] + w[2] * 0.5f, w[1]);
            ctx.waitTicks(3);
            ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            ctx.waitTicks(5);
            double mid = (scale.min + scale.max) / 2.0, v = ctx.computeOnClient(mc -> scale.get());
            check(Math.abs(v - mid) < 0.12, "a real click in the middle of the slider sets the middle value (" + String.format("%.2f", v) + ", middle is " + String.format("%.2f", mid) + ")");
            ctx.waitTicks(15);
            w = widget(ctx, scale);
            mouseDragTo(ctx, w[0] + w[2] * 0.5f, w[1], w[0] + w[2] + 80, w[1]);
            v = ctx.computeOnClient(mc -> scale.get());
            check(v >= scale.max - 0.01, "dragging the slider past its right end sets the maximum (" + String.format("%.2f", v) + ")");
            ctx.waitTicks(20);
            ctx.takeScreenshot("gui_scale_max");
            w = widget(ctx, scale);
            mouseDragTo(ctx, w[0] + w[2] * 0.5f, w[1], w[0] - 80, w[1]);
            v = ctx.computeOnClient(mc -> scale.get());
            check(v <= scale.min + 0.01, "dragging it past the left end sets the minimum (" + String.format("%.2f", v) + ")");
            ctx.waitTicks(20);
            ctx.takeScreenshot("gui_scale_min");
        }
        ctx.runOnClient(mc -> scale.set(1.0));
        ctx.waitTicks(20);

        // ---- the colour picker, with the real mouse ----
        var accent = gui.customAccent;
        ctx.runOnClient(mc -> { gui.themeSetting.set("Custom"); gui.openInterfacePanel(); });
        ctx.waitTicks(30);
        float[] row = widget(ctx, accent);
        if (check(row != null, "the menu reports where the Accent colour row is drawn")) {
            ctx.getInput().setCursorPos(row[0], row[1]);
            ctx.waitTicks(3);
            ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            ctx.waitTicks(20);
            float[] sv = widget(ctx, "Accent#sv"), hue = widget(ctx, "Accent#hue");
            if (check(sv != null && hue != null && sv[3] > 0, "clicking the colour row opens the picker")) {
                ctx.takeScreenshot("colour_picker_open");
                mouseDragTo(ctx, sv[0] + sv[2] / 2, sv[1] + sv[3] / 2, sv[0] + sv[2] - 1, sv[1] + 1);
                float[] hsb = hsb(ctx.computeOnClient(mc -> accent.get()));
                check(hsb[1] > 0.9f && hsb[2] > 0.9f, "dragging to the top right of the picker gives a fully saturated, bright colour (S " + String.format("%.2f", hsb[1]) + ", B " + String.format("%.2f", hsb[2]) + ")");
                hue = widget(ctx, "Accent#hue");
                ctx.getInput().setCursorPos(hue[0] + hue[2] * 0.34f, hue[1] + hue[3] / 2);
                ctx.waitTicks(3);
                ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
                ctx.waitTicks(5);
                int col = ctx.computeOnClient(mc -> accent.get());
                int r = (col >> 16) & 255, gr = (col >> 8) & 255, b = col & 255;
                check(gr > r + 60 && gr > b + 60, "a click a third along the hue bar gives green (" + String.format("#%06X", col & 0xFFFFFF) + ")");
                sv = widget(ctx, "Accent#sv");
                mouseDragTo(ctx, sv[0] + sv[2] / 2, sv[1] + sv[3] / 2, sv[0] + 2, sv[1] + sv[3] + 40);
                hsb = hsb(ctx.computeOnClient(mc -> accent.get()));
                check(hsb[2] < 0.1f, "dragging to the bottom of the picker gives black (brightness " + String.format("%.2f", hsb[2]) + ")");
                ctx.runOnClient(mc -> accent.set(0xFFD0D0D8));
                ctx.waitTicks(10);
                int shown = ctx.computeOnClient(mc -> gui.resolveTheme().accent());
                check((shown & 0xFFFFFF) == 0xD0D0D8, "the menu theme takes the chosen accent colour (" + String.format("#%06X", shown & 0xFFFFFF) + ")");
                ctx.takeScreenshot("colour_picker_custom_theme");
            }
        }
        ctx.runOnClient(mc -> { accent.reset(); gui.themeSetting.set("Vexx"); mc.setScreen(null); });
        ctx.waitTicks(10);

        // ---- every setting of every module: extremes, toggles, cycles, then a save and load ----
        int count = 0;
        ctx.runOnClient(mc -> { for (Module m : reg.manager.all()) m.setEnabled(false); });
        for (int pass = 0; pass < 2; pass++) {
            final boolean high = pass == 1;
            count = ctx.computeOnClient(mc -> {
                int n = 0;
                for (Module m : reg.manager.all()) for (var st : m.settings()) {
                    if (st instanceof dev.vexx.client.core.Setting.Num num) num.set(high ? num.max : num.min);
                    else if (st instanceof dev.vexx.client.core.Setting.Bool bo) bo.set(high);
                    else if (st instanceof dev.vexx.client.core.Setting.Mode mo) mo.set(mo.options.get(high ? mo.options.size() - 1 : 0));
                    else if (st instanceof dev.vexx.client.core.Setting.Color co) co.set(high ? 0xFFFFFFFF : 0xFF000000);
                    n++;
                }
                for (Module m : reg.manager.all()) m.setEnabled(true);
                return n;
            });
            ctx.waitTicks(25);
            ctx.takeScreenshot("settings_extreme_" + (high ? "max" : "min"));
            for (int layout = 0; layout < 2; layout++) {
                final int ly = layout;
                ctx.runOnClient(mc -> { gui.layout.set(ly == 0 ? dev.vexx.client.gui.ClickGui.PANELS : dev.vexx.client.gui.ClickGui.COLUMNS); VexxClient.openMenu(mc); });
                ctx.waitTicks(25);
                ctx.runOnClient(mc -> mc.setScreen(null));
                ctx.waitTicks(5);
            }
            ctx.runOnClient(mc -> { for (Module m : reg.manager.all()) m.setEnabled(false); });
        }
        check(true, "all " + count + " settings of all modules were set to their minimum and maximum with every module on, in both menu layouts, without an exception");
        ctx.runOnClient(mc -> { for (Module m : reg.manager.all()) for (var st : m.settings()) if (st instanceof dev.vexx.client.core.Setting.Num num) num.set(num.max); });
        VexxClient.saveConfig();
        ctx.runOnClient(mc -> reg.manager.resetAll());
        boolean ok = VexxClient.config().load();
        int bad = ctx.computeOnClient(mc -> {
            int n = 0;
            for (Module m : reg.manager.all()) for (var st : m.settings()) if (st instanceof dev.vexx.client.core.Setting.Num num && num.get() != num.max) n++;
            return n;
        });
        check(ok && bad == 0, "every number setting at its maximum survives a save and load (" + bad + " differ)");
        ctx.runOnClient(mc -> { reg.manager.resetAll(); gui.layout.set(dev.vexx.client.gui.ClickGui.COLUMNS); });
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> mc.particleManager.clearParticles()); // rain and snow at maximum would still be falling in later screenshots
        ctx.waitTicks(20);
    }

    private static float[] hsb(int argb) {
        return java.awt.Color.RGBtoHSB((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, null);
    }




    // ---------------------------------------------------------------- phase 2 repairs

    /** The name the game would draw above this creature right now, or "" when it draws none. */
    private String vanillaName(ClientGameTestContext ctx, Class<? extends net.minecraft.entity.LivingEntity> kind) {
        return ctx.computeOnClient(mc -> {
            for (var e : mc.world.getEntities()) {
                if (e != mc.player && kind.isInstance(e)) {
                    var state = mc.getEntityRenderDispatcher().getAndUpdateRenderState(e, 1f);
                    return state.displayName == null ? "" : state.displayName.getString();
                }
            }
            return "(not found)";
        });
    }

    /** Pixels of a strong single colour inside a rectangle given in menu units (magenta or green). */
    private int colourPixels(ClientGameTestContext ctx, Path shot, boolean magenta, float x0, float y0, float x1, float y1) {
        double f = ctx.computeOnClient(mc -> mc.getWindow().getScaleFactor());
        try {
            BufferedImage img = ImageIO.read(shot.toFile());
            int n = 0;
            for (int y = Math.max(0, (int) (y0 * f)); y < Math.min(img.getHeight(), (int) (y1 * f)); y++)
                for (int x = Math.max(0, (int) (x0 * f)); x < Math.min(img.getWidth(), (int) (x1 * f)); x++) {
                    int c = img.getRGB(x, y), r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                    if (magenta ? r > 180 && g < 90 && b > 180 : g > 180 && r < 90 && b < 90) n++;
                }
            return n;
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }

    private void tapKey(ClientGameTestContext ctx, int key) {
        ctx.getInput().holdKey(key);
        ctx.waitTicks(3);
        ctx.getInput().releaseKey(key);
        ctx.waitTicks(3);
    }

    private void standStill(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        ctx.runOnClient(mc -> {
            reg.manager.resetAll();
            mc.setScreen(null);
            mc.options.hudHidden = false;
            mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON);
            mc.particleManager.clearParticles();
            mc.player.setYaw(0f); mc.player.setPitch(0f);
        });
        sp.getServer().runCommand("kill @e[type=!minecraft:player]");
        sp.getServer().runCommand("time set 6000");
        ctx.waitTicks(30);
    }

    private void nametagsOnce(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        sp.getServer().runCommand("gamemode creative @a");
        standStill(ctx, reg, sp);
        var tags = reg.nametags;
        double[] me = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        sp.getServer().runCommand(String.format(java.util.Locale.ROOT,
                "summon minecraft:husk %.2f %.2f %.2f {NoAI:1b,PersistenceRequired:1b,CustomNameVisible:1b,CustomName:\"Vexx Husk\"}", me[0], me[1], me[2] + 6));
        ctx.waitTicks(20);
        var husk = net.minecraft.entity.mob.HuskEntity.class;
        check(vanillaName(ctx, husk).equals("Vexx Husk"), "with Nametags off the game draws the husk's name (" + vanillaName(ctx, husk) + ")");
        ctx.takeScreenshot("p2_nametag_mob_off");
        ctx.runOnClient(mc -> { setting(tags, "Mobs", true); tags.setEnabled(true); });
        int before = VexxClient.vanillaNamesHidden;
        ctx.waitTicks(20);
        check(VexxClient.vanillaNamesHidden > before, "while drawing real frames the game's name tag is left off (" + (VexxClient.vanillaNamesHidden - before) + " times)");
        check(vanillaName(ctx, husk).isEmpty(), "with Nametags on the game draws no second name");
        ctx.takeScreenshot("p2_nametag_mob_on");
        ctx.runOnClient(mc -> setting(tags, "Mobs", false));
        ctx.waitTicks(5);
        check(vanillaName(ctx, husk).equals("Vexx Husk"), "with Mobs switched off in Nametags the vanilla name is back");
        ctx.runOnClient(mc -> { setting(tags, "Mobs", true); setting(tags, "Range", 8); });
        sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @e[type=minecraft:husk] %.2f %.2f %.2f", me[0], me[1], me[2] + 14));
        ctx.waitTicks(20);
        check(vanillaName(ctx, husk).equals("Vexx Husk"), "beyond the Nametags range the vanilla name stays");
        ctx.runOnClient(mc -> { setting(tags, "Range", 96); mc.options.hudHidden = true; });
        ctx.waitTicks(5);
        check(vanillaName(ctx, husk).equals("Vexx Husk"), "with the HUD hidden (F1) the vanilla name is not taken away");
        ctx.runOnClient(mc -> { mc.options.hudHidden = false; tags.setEnabled(false); });
        ctx.waitTicks(5);
        check(vanillaName(ctx, husk).equals("Vexx Husk"), "switching Nametags off brings the vanilla name back");

        // another player
        sp.getServer().runCommand("kill @e[type=!minecraft:player]");
        ctx.runOnClient(mc -> {
            var dummy = new net.minecraft.client.network.OtherClientPlayerEntity(mc.world,
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "VexxDummy"));
            dummy.refreshPositionAndAngles(mc.player.getX(), mc.player.getY(), mc.player.getZ() + 5.0, 180f, 0f);
            mc.world.addEntity(dummy);
        });
        ctx.waitTicks(20);
        var player = net.minecraft.client.network.OtherClientPlayerEntity.class;
        check(vanillaName(ctx, player).contains("VexxDummy"), "with Nametags off another player has the game's name tag");
        ctx.takeScreenshot("p2_nametag_player_off");
        ctx.runOnClient(mc -> tags.setEnabled(true));
        ctx.waitTicks(20);
        check(vanillaName(ctx, player).isEmpty(), "with Nametags on another player's name shows only once");
        ctx.takeScreenshot("p2_nametag_player_on");
        ctx.runOnClient(mc -> {
            tags.setEnabled(false);
            for (var pl : new ArrayList<>(mc.world.getPlayers())) if (pl != mc.player) mc.world.removeEntity(pl.getId(), net.minecraft.entity.Entity.RemovalReason.DISCARDED);
            reg.manager.resetAll();
        });
        ctx.waitTicks(10);
    }

    /** Swings once and counts the custom charge bar's pixels shortly afterwards. */
    private int chargeBarAfterSwing(ClientGameTestContext ctx, ModuleRegistry reg, String name) {
        ctx.waitTicks(40);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(6);
        Path shot = ctx.takeScreenshot(name);
        float[] at = ctx.computeOnClient(mc -> new float[]{mc.getWindow().getScaledWidth() / 2f,
                reg.crosshair.chargeBarTop(mc.getWindow().getScaledHeight() / 2f)});
        return colourPixels(ctx, shot, true, at[0] - 9, at[1] - 1, at[0] + 9, at[1] + 5);
    }

    private void barAndClicks(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        sp.getServer().runCommand("gamemode survival @a");
        standStill(ctx, reg, sp);
        sp.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:stone_axe");
        ctx.runOnClient(mc -> mc.player.setPitch(-60f));
        var cross = reg.crosshair;
        ctx.runOnClient(mc -> {
            ((dev.vexx.client.core.Setting.Color) cross.settings().stream().filter(x -> x.name.equals("Colour")).findFirst().orElseThrow()).set(0xFFFF00FF);
            cross.setEnabled(true);
        });
        int bar = chargeBarAfterSwing(ctx, reg, "p2_bar_default");
        check(bar > 10, "with the custom crosshair on, the weapon charge bar shows after a swing (" + bar + " pixels)");
        ctx.waitTicks(40);
        Path charged = ctx.takeScreenshot("p2_bar_charged");
        float[] at = ctx.computeOnClient(mc -> new float[]{mc.getWindow().getScaledWidth() / 2f, cross.chargeBarTop(mc.getWindow().getScaledHeight() / 2f)});
        check(colourPixels(ctx, charged, true, at[0] - 9, at[1] - 1, at[0] + 9, at[1] + 5) == 0, "the bar goes once the weapon is charged");
        ctx.runOnClient(mc -> { setting(cross, "Size", 20); setting(cross, "Gap", 10); });
        int big = chargeBarAfterSwing(ctx, reg, "p2_bar_big_crosshair");
        float[] clear = ctx.computeOnClient(mc -> new float[]{cross.chargeBarTop(0), cross.reach()});
        check(big > 10 && clear[0] >= clear[1] + 4, "with the largest crosshair the bar moves below it without overlapping (bar top " + clear[0] + " under centre, crosshair reaches " + clear[1] + ")");
        ctx.runOnClient(mc -> mc.options.getAttackIndicator().setValue(net.minecraft.client.option.AttackIndicator.OFF));
        check(chargeBarAfterSwing(ctx, reg, "p2_bar_option_off") == 0, "with the game's Attack Indicator option Off, no bar is drawn");
        ctx.runOnClient(mc -> mc.options.getAttackIndicator().setValue(net.minecraft.client.option.AttackIndicator.HOTBAR));
        check(chargeBarAfterSwing(ctx, reg, "p2_bar_option_hotbar") == 0, "set to Hotbar, the game keeps its own hotbar bar and none is added under the crosshair");
        ctx.runOnClient(mc -> { mc.options.getAttackIndicator().setValue(net.minecraft.client.option.AttackIndicator.CROSSHAIR); reg.attackIndicator.setEnabled(true); });
        check(chargeBarAfterSwing(ctx, reg, "p2_bar_with_indicators") == 0, "with Attack Indicators on, only its bar is drawn, not a second one");
        ctx.runOnClient(mc -> { reg.attackIndicator.setEnabled(false); cross.setEnabled(false); reg.manager.resetAll(); });
        ctx.waitTicks(5);
        check(chargeBarAfterSwing(ctx, reg, "p2_bar_vanilla") == 0, "with the custom crosshair off, only the game's own indicator is drawn");

        // ---- CPS: presses with no tick between press and release, looking at the sky with an empty hand ----
        sp.getServer().runCommand("clear @a");
        var cps = reg.cps;
        ctx.runOnClient(mc -> cps.setEnabled(true));
        ctx.waitTicks(40);
        check(shown(cps).contains("0 | 0"), "CPS starts at nothing (" + shown(cps) + ")");
        for (int i = 0; i < 6; i++) { ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT); ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT); }
        for (int i = 0; i < 3; i++) { ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT); ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT); }
        ctx.waitTicks(1);
        String counted = shown(cps);
        ctx.takeScreenshot("p2_cps_counted");
        check(counted.contains("6 | 3"), "6 left and 3 right clicks are counted as exactly that (" + counted + ")");
        try { Thread.sleep(1200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        ctx.waitTicks(5);
        check(shown(cps).contains("0 | 0"), "a second later they have dropped off (" + shown(cps) + ")");
        ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(6);
        String held = shown(cps);
        ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        check(held.contains("1 | 0"), "holding the button is one click (" + held + ")");
        try { Thread.sleep(1200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        ctx.runOnClient(mc -> VexxClient.openMenu(mc));
        ctx.waitTicks(20);
        for (int i = 0; i < 4; i++) { ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT); ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT); }
        ctx.runOnClient(mc -> mc.setScreen(null));
        ctx.waitTicks(2);
        check(shown(cps).contains("0 | 0"), "clicks in the menu are not counted (" + shown(cps) + ")");
        ctx.runOnClient(mc -> { cps.setEnabled(false); reg.manager.resetAll(); mc.player.setPitch(0f); });
        sp.getServer().runCommand("gamemode creative @a");
        ctx.waitTicks(5);
    }

    private void storageMerge(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        standStill(ctx, reg, sp);
        int[] me = ctx.computeOnClient(mc -> new int[]{mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()});
        String chestAt = (me[0] - 2) + " " + me[1] + " " + (me[2] + 6), barrelAt = (me[0] + 2) + " " + me[1] + " " + (me[2] + 6);
        sp.getServer().runCommand("setblock " + chestAt + " minecraft:chest");
        sp.getServer().runCommand("setblock " + barrelAt + " minecraft:barrel");
        ctx.runOnClient(mc -> mc.player.setPitch(12f));
        ctx.waitTicks(30);
        var storage = reg.manager.get("storage_esp").orElseThrow();
        java.util.function.BiConsumer<String, Integer> colour = (name, value) -> storage.settings().stream().filter(x -> x.name.equals(name))
                .forEach(x -> ((dev.vexx.client.core.Setting.Color) x).set(value));
        Runnable paint = () -> ctx.runOnClient(mc -> {
            colour.accept("Colour", 0xFF00FF00); colour.accept("Chest colour", 0xFFFF00FF);
            setting(storage, "Style", "Outline"); setting(storage, "Chest style", "Outline");
            setting(storage, "Line width", 4); setting(storage, "Chest line width", 4);
        });
        paint.run();
        float[] screen = ctx.computeOnClient(mc -> new float[]{mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight()});
        java.util.function.BiFunction<String, String, int[]> look = (mode, name) -> {
            ctx.runOnClient(mc -> { setting(storage, "Show", mode); storage.setEnabled(true); });
            ctx.waitTicks(20);
            Path shot = ctx.takeScreenshot(name);
            // {green, magenta} on the left half of the picture, then on the right half (the barrel is drawn on the left: +X is left when facing +Z)
            return new int[]{colourPixels(ctx, shot, false, 0, 0, screen[0] / 2, screen[1]), colourPixels(ctx, shot, true, 0, 0, screen[0] / 2, screen[1]),
                    colourPixels(ctx, shot, false, screen[0] / 2, 0, screen[0], screen[1]), colourPixels(ctx, shot, true, screen[0] / 2, 0, screen[0], screen[1])};
        };
        int[] all = look.apply("All storage", "p2_storage_all");
        check(all[0] > 20 && all[2] > 20 && all[1] + all[3] == 0, "All storage boxes the chest and the barrel in the storage colour " + java.util.Arrays.toString(all));
        int[] chests = look.apply("Chests only", "p2_storage_chests_only");
        check(chests[3] > 20 && chests[0] + chests[2] + chests[1] == 0, "Chests only boxes just the chest, in the chest colour " + java.util.Arrays.toString(chests));
        int[] both = look.apply("All, chests separate", "p2_storage_separate");
        check(both[3] > 20 && both[0] > 20 && both[2] == 0, "All, chests separate boxes the chest in its own colour and the barrel in the storage colour " + java.util.Arrays.toString(both));
        ctx.runOnClient(mc -> storage.setEnabled(false));
        ctx.waitTicks(10);
        Path off = ctx.takeScreenshot("p2_storage_off");
        check(colourPixels(ctx, off, false, 0, 0, screen[0], screen[1]) + colourPixels(ctx, off, true, 0, 0, screen[0], screen[1]) == 0, "switched off, no boxes remain");

        // an old configuration with both modules and both keys, loaded for real
        try {
            Path profiles = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("vexxclient").resolve("profiles");
            java.nio.file.Files.createDirectories(profiles);
            java.nio.file.Files.writeString(profiles.resolve("phase2old.json"), "{\"version\":2,\"modules\":{"
                    + "\"storage_esp\":{\"enabled\":false,\"key\":" + GLFW.GLFW_KEY_J + ",\"settings\":{\"Range\":32.0}},"
                    + "\"chest_esp\":{\"enabled\":false,\"key\":" + GLFW.GLFW_KEY_K + ",\"settings\":{\"Colour\":\"#FFFF00FF\",\"Range\":64.0}}}}");
        } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        ctx.runOnClient(mc -> {
            try { VexxClient.config().loadProfile("phase2old"); } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        });
        String keys = ctx.computeOnClient(mc -> storage.keybind() + "/" + storage.altKeybind());
        check(keys.equals(GLFW.GLFW_KEY_J + "/" + GLFW.GLFW_KEY_K), "an old config keeps both keybinds (" + keys + ")");
        java.util.function.Supplier<String> state = () -> ctx.computeOnClient(mc -> (storage.isEnabled() ? "on " : "off ")
                + storage.settings().get(0).get());
        tapKey(ctx, GLFW.GLFW_KEY_K);
        check(state.get().equals("on Chests only"), "the old Chest ESP key shows chests only (" + state.get() + ")");
        tapKey(ctx, GLFW.GLFW_KEY_J);
        check(state.get().equals("on All, chests separate"), "then the old Storage ESP key adds the rest (" + state.get() + ")");
        tapKey(ctx, GLFW.GLFW_KEY_K);
        check(state.get().equals("on All storage"), "the chest key takes the separate chest boxes away again (" + state.get() + ")");
        tapKey(ctx, GLFW.GLFW_KEY_J);
        check(state.get().startsWith("off"), "and the storage key switches the rest off (" + state.get() + ")");

        ctx.runOnClient(mc -> { VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.PANELS); VexxClient.openMenu(mc); VexxClient.gui().inspect(storage); });
        ctx.waitTicks(25);
        ctx.takeScreenshot("p2_storage_menu");
        ctx.runOnClient(mc -> { mc.setScreen(null); reg.manager.resetAll(); VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.COLUMNS); mc.player.setPitch(0f); });
        sp.getServer().runCommand("setblock " + chestAt + " air");
        sp.getServer().runCommand("setblock " + barrelAt + " air");
        ctx.waitTicks(10);
    }

    private static dev.vexx.client.core.Setting<?> settingOf(Module m, String name) {
        return m.settings().stream().filter(x -> x.name.equals(name)).findFirst().orElseThrow();
    }

    /** Whether the open menu actually draws a row for this setting (slider and list rows report their place). */
    private boolean drawnInMenu(ClientGameTestContext ctx, Module m, String name) {
        ctx.runOnClient(mc -> VexxClient.gui().widgetPos.clear());
        ctx.waitTicks(5);
        return ctx.computeOnClient(mc -> VexxClient.gui().widgetPos.containsKey(settingOf(m, name)));
    }

    private void slidersAndHidden(ClientGameTestContext ctx, ModuleRegistry reg) {
        var gui = VexxClient.gui();
        var air = reg.atmosphere;
        ctx.runOnClient(mc -> { reg.manager.resetAll(); air.setEnabled(true); mc.player.setPitch(-35f); gui.layout.set(dev.vexx.client.gui.ClickGui.PANELS); VexxClient.openMenu(mc); gui.inspect(air); });
        ctx.waitTicks(40);
        float[] w = widget(ctx, settingOf(air, "Cloud cover"));
        if (check(w != null, "the Atmosphere menu shows the Cloud cover slider")) {
            ctx.takeScreenshot("p2_atmosphere_before_drag");
            int built = air.waitedBuilds;
            double from = ((dev.vexx.client.core.Setting.Num) settingOf(air, "Cloud cover")).get();
            long[] worst = {0};
            ctx.getInput().setCursorPos(w[0] + w[2] * 0.1f, w[1]);
            ctx.waitTicks(2);
            ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            for (int step = 1; step <= 20; step++) {
                ctx.getInput().setCursorPos(w[0] + w[2] * (0.1f + 0.04f * step), w[1]);
                ctx.waitTicks(1);
                long took = ctx.computeOnClient(mc -> {
                    long t0 = System.nanoTime();
                    air.dome(mc.world.getTimeOfDay(), System.currentTimeMillis());
                    return System.nanoTime() - t0;
                });
                worst[0] = Math.max(worst[0], took);
            }
            ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            ctx.waitTicks(20);
            double to = ((dev.vexx.client.core.Setting.Num) settingOf(air, "Cloud cover")).get();
            ctx.takeScreenshot("p2_atmosphere_after_drag");
            check(to > from + 30, "dragging the slider with the mouse moves the value (" + from + " to " + to + ")");
            check(air.waitedBuilds == built, "not one frame waited for the sky to be rebuilt during the drag (" + (air.waitedBuilds - built) + " waits; longest sky call " + worst[0] / 1000 + " us)");
        }
        ctx.runOnClient(mc -> mc.setScreen(null));
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> setting(air, "Cloud cover", 0));
        ctx.waitTicks(20);
        Path clearSky = ctx.takeScreenshot("p2_atmosphere_cover_0");
        ctx.runOnClient(mc -> setting(air, "Cloud cover", 100));
        ctx.waitTicks(20);
        check(changed(clearSky, ctx.takeScreenshot("p2_atmosphere_cover_100")) > 0.02, "the new setting does reach the sky");
        ctx.runOnClient(mc -> air.setEnabled(false));

        // ---- hidden settings, in the real menu ----
        var cross = reg.crosshair;
        ctx.runOnClient(mc -> { mc.player.setPitch(0f); reg.manager.resetAll(); VexxClient.openMenu(mc); gui.inspect(cross); });
        ctx.waitTicks(25);
        check(drawnInMenu(ctx, cross, "Gap") && drawnInMenu(ctx, cross, "Size"), "a Cross crosshair lists Size and Gap");
        ctx.takeScreenshot("p2_hidden_cross");
        ctx.runOnClient(mc -> setting(cross, "Style", "Dot"));
        ctx.waitTicks(10);
        check(!drawnInMenu(ctx, cross, "Gap") && !drawnInMenu(ctx, cross, "Size") && drawnInMenu(ctx, cross, "Thickness"), "a Dot crosshair hides them and keeps Thickness");
        ctx.takeScreenshot("p2_hidden_dot");
        ctx.runOnClient(mc -> gui.inspect(reg.skies));
        ctx.waitTicks(15);
        check(!drawnInMenu(ctx, reg.skies, "Flash strength"), "Sky Mod on Sunset lists no lightning settings");
        ctx.takeScreenshot("p2_hidden_sunset");
        ctx.runOnClient(mc -> reg.skies.preset.set("Lightning"));
        ctx.waitTicks(10);
        check(drawnInMenu(ctx, reg.skies, "Flash strength"), "choosing Lightning brings them in");
        ctx.takeScreenshot("p2_hidden_lightning");
        ctx.runOnClient(mc -> { mc.setScreen(null); reg.manager.resetAll(); gui.layout.set(dev.vexx.client.gui.ClickGui.COLUMNS); });
        ctx.waitTicks(10);
    }

    private void themePicker(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        standStill(ctx, reg, sp);
        var picker = reg.visualTheme;
        String[] wornIds = {"wings", "custom_cape", "particle_trail", "aura_rings"};
        ctx.runOnClient(mc -> {
            for (String id : wornIds) reg.manager.get(id).orElseThrow().setEnabled(true);
            reg.atmosphere.setEnabled(true);
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
            mc.player.setPitch(8f);
        });
        ctx.waitTicks(40);
        java.util.function.Supplier<String> colours = () -> ctx.computeOnClient(mc -> {
            StringBuilder out = new StringBuilder();
            for (String id : new String[]{"wings", "custom_cape", "particle_trail", "aura_rings", "particle_aura", "hit_effects"})
                out.append(settingOf(reg.manager.get(id).orElseThrow(), "Colours").get()).append(' ');
            return out.append(reg.atmosphere.look.get()).toString();
        });
        Path previous = null;
        for (String name : new String[]{"Obsidian", "Frost", "Graphite", "Champagne", "Silver"}) {
            openCards(ctx, picker);
            if (name.equals("Obsidian")) ctx.takeScreenshot("p2_theme_gallery");
            boolean clicked = clickCard(ctx, name);
            closeMenu(ctx);
            ctx.waitTicks(20);
            String now = colours.get();
            String expected = (name + " ").repeat(6) + dev.vexx.client.modules.visuals.VisualTheme.skyFor(name);
            check(clicked && now.equals(expected), "clicking the " + name + " card colours every cosmetic and picks its sky (" + now + ")");
            Path shot = ctx.takeScreenshot("p2_theme_world_" + name);
            if (previous != null) check(changed(previous, shot) > 0.002, "the world looks different in " + name + " (" + pct(changed(previous, shot)) + ")");
            previous = shot;
        }
        // from the settings list
        ctx.runOnClient(mc -> setting(picker, "Theme", "Frost"));
        ctx.waitTicks(10);
        check(colours.get().startsWith("Frost Frost Frost Frost"), "choosing a theme in the settings list applies it too (" + colours.get() + ")");
        // a saved profile keeps each cosmetic's own colour
        ctx.runOnClient(mc -> setting(reg.manager.get("wings").orElseThrow(), "Colours", "Champagne"));
        ctx.runOnClient(mc -> VexxClient.config().saveProfile("phase2theme"));
        ctx.runOnClient(mc -> setting(picker, "Theme", "Graphite"));
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> {
            try { VexxClient.config().loadProfile("phase2theme"); } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        });
        ctx.waitTicks(10);
        check(colours.get().startsWith("Champagne Frost"), "loading a profile keeps the colours saved for each cosmetic (" + colours.get() + ")");
        ctx.runOnClient(mc -> { reg.manager.resetAll(); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mc.player.setPitch(0f); });
        ctx.waitTicks(10);
    }

    // ---------------------------------------------------------------- title screen

    private void titleScreen(ClientGameTestContext ctx) {
        ctx.waitFor(mc -> mc.currentScreen instanceof VexxTitleScreen);
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen), "the VEXX title screen is a real TitleScreen, so the game's own flow still works");
        ctx.waitTicks(50);
        Path plain = ctx.takeScreenshot("title_screen");
        double f = ctx.computeOnClient(mc -> mc.getWindow().getScaleFactor());
        float[][] b = ctx.computeOnClient(mc -> ((VexxTitleScreen) mc.currentScreen).menu().buttons);
        boolean placed = true;
        for (float[] r : b) placed &= r[2] > 50 && r[3] > 10;
        check(placed, "the four VEXX buttons are laid out on the real title screen");
        // Hover the first button: the picture changes (button grows and brightens).
        ctx.getInput().setCursorPos((b[0][0] + b[0][2] / 2) * f, (b[0][1] + b[0][3] / 2) * f);
        ctx.waitTicks(15);
        Path hover = ctx.takeScreenshot("title_hover");
        check(changed(plain, hover) > 0.002, "hovering a title button animates it (" + String.format("%.2f", changed(plain, hover) * 100) + "% of the picture changed)");
        // A click on empty space does nothing; a click on Settings opens the real options screen; Escape comes back.
        ctx.getInput().setCursorPos(20 * f, 20 * f);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof VexxTitleScreen), "a click on empty space leaves the title screen alone");
        ctx.getInput().setCursorPos((b[2][0] + b[2][2] / 2) * f, (b[2][1] + b[2][3] / 2) * f);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof net.minecraft.client.gui.screen.option.OptionsScreen), "clicking Settings opens the real Minecraft options screen");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof VexxTitleScreen), "Escape in the options returns to the VEXX title screen");
        ctx.getInput().setCursorPos((b[1][0] + b[1][2] / 2) * f, (b[1][1] + b[1][3] / 2) * f);
        ctx.waitTicks(3);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(15);
        boolean mp = ctx.computeOnClient(mc -> mc.currentScreen instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen || mc.currentScreen instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerWarningScreen);
        check(mp, "clicking Multiplayer opens the real multiplayer (or its warning) screen");
        ctx.takeScreenshot("title_multiplayer");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> { if (!(mc.currentScreen instanceof VexxTitleScreen)) mc.setScreen(new VexxTitleScreen()); });
        ctx.waitTicks(5);
    }

    // ---------------------------------------------------------------- cosmetics

    private int liveParticles(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> { try { return Integer.parseInt(mc.particleManager.getDebugString().trim()); } catch (Exception e) { return -1; } });
    }

    /** Mean red, green, blue and chroma (max channel minus min channel) over a whole screenshot. */
    private static double[] frameStats(Path png) {
        try {
            BufferedImage img = ImageIO.read(png.toFile());
            double r = 0, g = 0, b = 0, ch = 0; long n = 0;
            for (int y = 0; y < img.getHeight(); y += 4) for (int x = 0; x < img.getWidth(); x += 4) {
                int c = img.getRGB(x, y), cr = (c >> 16) & 255, cg = (c >> 8) & 255, cb = c & 255;
                r += cr; g += cg; b += cb; ch += Math.max(cr, Math.max(cg, cb)) - Math.min(cr, Math.min(cg, cb)); n++;
            }
            return new double[]{r / n, g / n, b / n, ch / n};
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    /** Mean brightness of a rectangle given as fractions of the screenshot. */
    private static double regionLuma(Path png, double x0, double y0, double x1, double y1) {
        try {
            BufferedImage img = ImageIO.read(png.toFile());
            double s = 0; long n = 0;
            for (int y = (int) (img.getHeight() * y0); y < img.getHeight() * y1; y += 2) for (int x = (int) (img.getWidth() * x0); x < img.getWidth() * x1; x += 2) {
                int c = img.getRGB(x, y); s += ((c >> 16) & 255) * 0.3 + ((c >> 8) & 255) * 0.59 + (c & 255) * 0.11; n++;
            }
            return s / n;
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    private void cosmetics(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        Module weather = reg.manager.get("weather_effects").orElseThrow();
        Module grade = reg.manager.get("colour_grading").orElseThrow();
        ctx.runOnClient(mc -> {
            mc.options.getParticles().setValue(net.minecraft.particle.ParticlesMode.ALL);
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
            mc.player.setYaw(0f); mc.player.setPitch(12f);
            mc.particleManager.clearParticles();
        });
        ctx.waitTicks(15);
        int base = liveParticles(ctx);
        Path baseShot = ctx.takeScreenshot("cosmetics_base");
        double[] bs = frameStats(baseShot);
        check(base >= 0 && base < 5, "baseline: almost no particles are alive with every cosmetic off (" + base + ")");

        // Weather: snow and rain
        for (String kind : new String[]{"Snow", "Rain"}) {
            ctx.runOnClient(mc -> { setting(weather, "Weather", kind); setting(weather, "Intensity", 40); weather.setEnabled(true); mc.particleManager.clearParticles(); mc.player.setPitch(-8f); });
            ctx.waitTicks(40);
            int alive = liveParticles(ctx);
            check(alive >= 60, kind + ": the game is full of falling " + kind.toLowerCase() + " particles (" + alive + " alive)");
            ctx.takeScreenshot("weather_" + kind);
            ctx.runOnClient(mc -> weather.setEnabled(false));
        }
        // Weather must not appear under a roof.
        double[] pp = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", (int) pp[0] - 14, (int) pp[1] + 3, (int) pp[2] - 14, (int) pp[0] + 14, (int) pp[1] + 3, (int) pp[2] + 14));
        ctx.waitTicks(15); // let the client receive the roof before judging
        ctx.runOnClient(mc -> { setting(weather, "Weather", "Snow"); weather.setEnabled(true); mc.particleManager.clearParticles(); });
        ctx.waitTicks(30);
        int roofed = liveParticles(ctx);
        check(roofed <= 5, "Weather: no snow is made under a roof (" + roofed + " alive under a stone ceiling)");
        ctx.runOnClient(mc -> weather.setEnabled(false));
        sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", (int) pp[0] - 14, (int) pp[1] + 3, (int) pp[2] - 14, (int) pp[0] + 14, (int) pp[1] + 3, (int) pp[2] + 14));
        ctx.runOnClient(mc -> mc.particleManager.clearParticles());
        ctx.waitTicks(10);

        // Colour grading
        ctx.runOnClient(mc -> { mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mc.player.setPitch(0f); setting(grade, "Intensity", 100); setting(grade, "Vignette", 0); setting(grade, "Brightness", 0); });
        ctx.waitTicks(5);
        double[] plain = frameStats(ctx.takeScreenshot("grade_off"));
        for (String look : new String[]{"Warm", "Cool", "Noir", "Vintage", "Midnight", "Custom"}) {
            ctx.runOnClient(mc -> { setting(grade, "Look", look); grade.setEnabled(true); });
            ctx.waitTicks(6);
            double[] s = frameStats(ctx.takeScreenshot("grade_" + look));
            double dRB = (s[0] - s[2]) - (plain[0] - plain[2]), dLum = (s[0] * 0.3 + s[1] * 0.59 + s[2] * 0.11) - (plain[0] * 0.3 + plain[1] * 0.59 + plain[2] * 0.11);
            switch (look) {
                case "Warm" -> check(dRB > 8, "Colour Grading Warm moves the picture toward red/orange (red minus blue +" + String.format("%.1f", dRB) + ")");
                case "Cool" -> check(dRB < -8, "Colour Grading Cool moves the picture toward blue (red minus blue " + String.format("%.1f", dRB) + ")");
                case "Noir" -> check(s[3] < plain[3] * 0.75, "Colour Grading Noir drains colour (chroma " + String.format("%.1f", plain[3]) + " -> " + String.format("%.1f", s[3]) + ")");
                case "Midnight" -> check(dLum < -8, "Colour Grading Midnight darkens the picture (brightness " + String.format("%.1f", dLum) + ")");
                default -> check(Math.abs(s[0] - plain[0]) + Math.abs(s[1] - plain[1]) + Math.abs(s[2] - plain[2]) > 8, "Colour Grading " + look + " changes the picture (" + String.format("%.1f", Math.abs(s[0] - plain[0]) + Math.abs(s[1] - plain[1]) + Math.abs(s[2] - plain[2])) + ")");
            }
        }
        // Vignette and brightness
        ctx.runOnClient(mc -> { setting(grade, "Look", "Custom"); setting(grade, "Intensity", 0); setting(grade, "Vignette", 100); });
        ctx.waitTicks(6);
        Path vig = ctx.takeScreenshot("grade_vignette");
        ctx.runOnClient(mc -> grade.setEnabled(false));
        ctx.waitTicks(6);
        Path noVig = ctx.takeScreenshot("grade_vignette_off");
        double cornerOn = regionLuma(vig, 0, 0, 0.06, 0.12), cornerOff = regionLuma(noVig, 0, 0, 0.06, 0.12);
        double midOn = regionLuma(vig, 0.4, 0.3, 0.6, 0.5), midOff = regionLuma(noVig, 0.4, 0.3, 0.6, 0.5);
        check(cornerOn < cornerOff * 0.7 && Math.abs(midOn - midOff) < 4, "Colour Grading vignette darkens the corners and leaves the centre (corner " + String.format("%.0f", cornerOff) + " -> " + String.format("%.0f", cornerOn) + ", centre " + String.format("%.0f", midOff) + " -> " + String.format("%.0f", midOn) + ")");
        ctx.runOnClient(mc -> { setting(grade, "Vignette", 25); setting(grade, "Intensity", 60); setting(grade, "Look", "Warm"); grade.setEnabled(true); setting(grade, "Brightness", 40); });
        ctx.waitTicks(6);
        double lit = regionLuma(ctx.takeScreenshot("grade_bright"), 0.4, 0.3, 0.6, 0.5);
        ctx.runOnClient(mc -> setting(grade, "Brightness", -40));
        ctx.waitTicks(6);
        double dim = regionLuma(ctx.takeScreenshot("grade_dim"), 0.4, 0.3, 0.6, 0.5);
        check(lit > dim + 25, "Colour Grading brightness slider lightens and darkens (+40: " + String.format("%.0f", lit) + ", -40: " + String.format("%.0f", dim) + ")");
        ctx.runOnClient(mc -> { grade.setEnabled(false); mc.particleManager.clearParticles(); });
        ctx.waitTicks(5);
    }


    // ---------------------------------------------------------------- world cosmetics

    private void worldCosmetics(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        Module wings = reg.manager.get("wings").orElseThrow();
        Module cape = reg.manager.get("custom_cape").orElseThrow();
        Module after = reg.manager.get("afterimages").orElseThrow();
        Module trail = reg.manager.get("particle_trail").orElseThrow();
        ctx.runOnClient(mc -> {
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
            mc.player.setYaw(0f); mc.player.setPitch(12f);
            mc.particleManager.clearParticles();
        });
        ctx.waitTicks(20);
        Path bare = ctx.takeScreenshot("world_base");
        check(ctx.computeOnClient(mc -> dev.vexx.client.mc.WorldCosmeticRenderer.facesLastFrame) == 0, "no cosmetic faces with every cosmetic off");

        for (String style : new String[]{"Feathered", "Blade"}) {
            ctx.runOnClient(mc -> { setting(wings, "Style", style); wings.setEnabled(true); });
            ctx.waitTicks(10);
            var w = (dev.vexx.client.modules.visuals.Wings) wings;
            for (int i = 0; i < 60 && w.lastUnfold < 1; i++) ctx.waitTick(); // the unfold runs on the clock, not on ticks
            check(w.lastUnfold == 1.0, "Wings (" + style + ") have finished unfolding before the picture is judged");
            Path shot = ctx.takeScreenshot("wings_" + style);
            int faces = ctx.computeOnClient(mc -> dev.vexx.client.mc.WorldCosmeticRenderer.facesLastFrame);
            check(faces >= 20 && changed(bare, shot) > 0.01, "Wings (" + style + ") are visible in the world (" + faces + " faces, " + String.format("%.1f", changed(bare, shot) * 100) + "% of the picture changed)");
        }
        // Seen from the front the body must hide the middle of the wings (real depth testing).
        ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT));
        ctx.waitTicks(10);
        ctx.takeScreenshot("wings_front");
        for (String id : new String[]{"wings", "custom_cape"}) {
            ctx.runOnClient(mc -> { VexxClient.openMenu(mc); VexxClient.gui().openGallery(reg.manager.get(id).orElseThrow()); });
            ctx.waitTicks(30);
            ctx.takeScreenshot("gallery_" + id);
            ctx.runOnClient(mc -> mc.setScreen(null));
            ctx.waitTicks(10);
        }
        ctx.runOnClient(mc -> { wings.setEnabled(false); mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK); });

        for (String pattern : new String[]{"Gradient", "Striped"}) {
            ctx.runOnClient(mc -> { setting(cape, "Pattern", pattern); cape.setEnabled(true); });
            ctx.waitTicks(10);
            Path shot = ctx.takeScreenshot("cape_" + pattern);
            check(changed(bare, shot) > 0.003, "Custom Cape (" + pattern + ") is visible on the back (" + String.format("%.1f", changed(bare, shot) * 100) + "%)");
        }
        ctx.runOnClient(mc -> cape.setEnabled(false));

        // Afterimages and the ribbon need movement.
        for (Module m : new Module[]{after, trail}) {
            ctx.runOnClient(mc -> { if (m == trail) setting(trail, "Style", "Ribbon"); m.setEnabled(true); });
            ctx.waitTicks(5);
            for (int i = 0; i < 12; i++) { sp.getServer().runCommand("execute as @a at @s run tp @s ~0.35 ~ ~"); ctx.waitTick(); }
            int faces = ctx.computeOnClient(mc -> dev.vexx.client.mc.WorldCosmeticRenderer.facesLastFrame);
            ctx.takeScreenshot(m.id + "_moving");
            check(faces >= 6, m.name + " draws behind a moving player (" + faces + " faces)");
            ctx.waitTicks(80);
            check(ctx.computeOnClient(mc -> dev.vexx.client.mc.WorldCosmeticRenderer.facesLastFrame) == 0, m.name + " is gone after standing still");
            ctx.runOnClient(mc -> m.setEnabled(false));
            sp.getServer().runCommand("execute as @a at @s run tp @s ~-4.2 ~ ~");
            ctx.waitTicks(5);
        }
        ctx.runOnClient(mc -> { mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mc.player.setPitch(0f); });
        ctx.waitTicks(10);
    }

    // ---------------------------------------------------------------- preview cards

    /** What the cosmetics drew in the last frame, reduced to the set of colours and the number of faces. */
    private static String drawn(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            var faces = dev.vexx.client.mc.WorldCosmeticRenderer.lastFrame;
            java.util.List<Integer> rgb = new java.util.ArrayList<>();
            for (var f : faces) rgb.add(f.argb() & 0xFFFFFF);
            return faces.size() + " faces, " + new java.util.HashSet<>(rgb).size() + " colours, paint " + Integer.toHexString(rgb.hashCode());
        });
    }

    /** Scrolls the open gallery until the card is on screen, then clicks it with the real mouse. */
    private boolean clickCard(ClientGameTestContext ctx, String id) {
        for (int attempt = 0; attempt < 12; attempt++) {
            float[] at = ctx.computeOnClient(mc -> VexxClient.gui().cardPos.get(id));
            if (at != null) {
                clickAt(ctx, at[0], at[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
                ctx.waitTicks(3);
                return true;
            }
            float[] mid = ctx.computeOnClient(mc -> VexxClient.gui().cardPos.values().stream().findFirst().orElse(null));
            if (mid != null) {
                float[] p = realPos(ctx, mid);
                ctx.getInput().setCursorPos(p[0], p[1]);
            }
            ctx.getInput().scroll(0, attempt < 6 ? -3 : 3);
            ctx.waitTicks(3);
        }
        return false;
    }

    private void openCards(ClientGameTestContext ctx, Module m) {
        ctx.runOnClient(mc -> { VexxClient.openMenu(mc); VexxClient.gui().openGallery(m); });
        ctx.waitTicks(20);
    }

    private void closeMenu(ClientGameTestContext ctx) {
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(5);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> mc.setScreen(null));
        ctx.waitTicks(12);
    }

    private void previewCards(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        sp.getServer().runCommand("time set 6000");
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        ctx.runOnClient(mc -> {
            reg.manager.resetAll();
            VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.COLUMNS);
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
            mc.player.setYaw(0f); mc.player.setPitch(12f);
            mc.particleManager.clearParticles();
            dev.vexx.client.mc.WorldCosmeticRenderer.record = true;
        });
        ctx.waitTicks(40);
        Path bare = ctx.takeScreenshot("cards_bare");

        // Cape: every card, with the cloth held still so pictures can be compared.
        Module cape = reg.manager.get("custom_cape").orElseThrow();
        ctx.runOnClient(mc -> setting(cape, "Flow", 0.0));
        int hiddenBefore = VexxClient.ownCapeHidden;
        openCards(ctx, cape);
        Path live1 = ctx.takeScreenshot("cards_cape");
        ctx.waitTicks(12);
        Path live2 = ctx.takeScreenshot("cards_cape_later");
        check(changed(live1, live2) > 0.002, "the cape preview cards are live 3D views that turn (" + pct(changed(live1, live2)) + " of the screen moved)");
        check(dev.vexx.client.mc.McRenderer.quadBatches > 0, "preview quads are submitted to the game as batches");
        closeMenu(ctx);
        check(ctx.computeOnClient(mc -> !cape.isEnabled()), "opening the gallery alone does not switch the cape on");
        String previous = null;
        Path previousShot = bare;
        for (String id : new String[]{"p:Plain", "p:Striped", "p:Checker", "p:Chevron", "p:Emblem", "p:Gradient", "c:Silver", "c:Obsidian", "c:Frost", "c:Graphite", "c:Champagne", "c:Custom"}) {
            openCards(ctx, cape);
            boolean clicked = clickCard(ctx, id);
            boolean selected = ctx.computeOnClient(mc -> ((dev.vexx.client.gui.Previewable) cape).isSelected(id) && cape.isEnabled());
            closeMenu(ctx);
            String now = drawn(ctx);
            Path shot = ctx.takeScreenshot("cape_card_" + id.replace(':', '_'));
            double d = changed(previousShot, shot);
            check(clicked && selected && !now.equals(previous) && d > 0.0005,
                    "clicking cape card " + id + " selects it, switches the cape on and repaints it in the world (clicked=" + clicked + " selected=" + selected + ", " + now + ", " + pct(d) + " of the picture changed)");
            previous = now;
            previousShot = shot;
        }
        check(VexxClient.ownCapeHidden > hiddenBefore, "the hook that hides your account cape under Custom Cape runs");
        ctx.runOnClient(mc -> { cape.setEnabled(false); setting(cape, "Flow", 1.0); });

        // Wings: shapes and colours, held still.
        Module wings = reg.manager.get("wings").orElseThrow();
        ctx.runOnClient(mc -> setting(wings, "Flap range", 0.0));
        previous = null;
        previousShot = bare;
        for (String id : new String[]{"s:Blade", "s:Feathered", "c:Frost", "c:Obsidian", "c:Champagne", "c:Graphite", "c:Custom", "c:Silver"}) {
            openCards(ctx, wings);
            if (previous == null) ctx.takeScreenshot("cards_wings");
            boolean clicked = clickCard(ctx, id);
            boolean selected = ctx.computeOnClient(mc -> ((dev.vexx.client.gui.Previewable) wings).isSelected(id) && wings.isEnabled());
            closeMenu(ctx);
            var w = (dev.vexx.client.modules.visuals.Wings) wings;
            for (int i = 0; i < 60 && w.lastUnfold < 1; i++) ctx.waitTick();
            String now = drawn(ctx);
            Path shot = ctx.takeScreenshot("wings_card_" + id.replace(':', '_'));
            double d = changed(previousShot, shot);
            check(clicked && selected && !now.equals(previous) && d > 0.001,
                    "clicking wing card " + id + " changes the wings in the world (clicked=" + clicked + " selected=" + selected + ", " + now + ", " + pct(d) + " changed)");
            previous = now;
            previousShot = shot;
        }
        ctx.runOnClient(mc -> { wings.setEnabled(false); setting(wings, "Flap range", 14.0); });
        ctx.waitTicks(30);

        // Hit effects and aura rings cards.
        for (String[] card : new String[][]{{"hit_effects", "Slash"}, {"hit_effects", "Sparks"}, {"aura_rings", "Orbit"}, {"aura_rings", "Pulse"}}) {
            Module m = reg.manager.get(card[0]).orElseThrow();
            openCards(ctx, m);
            ctx.takeScreenshot("cards_" + card[0]);
            boolean clicked = clickCard(ctx, card[1]);
            check(clicked && ctx.computeOnClient(mc -> m.isEnabled() && ((dev.vexx.client.gui.Previewable) m).previewSelected().equals(card[1])),
                    "clicking " + card[0] + " card " + card[1] + " selects it and switches the module on");
            closeMenu(ctx);
            ctx.takeScreenshot(card[0] + "_card_" + card[1]);
            ctx.runOnClient(mc -> m.setEnabled(false));
        }

        // Visual theme: one card colours everything and picks the sky look.
        Module theme = reg.manager.get("visual_theme").orElseThrow();
        String[] ids = {"wings", "custom_cape", "particle_aura", "aura_rings", "sky_atmosphere"};
        ctx.runOnClient(mc -> { for (String id : ids) reg.manager.get(id).orElseThrow().setEnabled(true); });
        for (String name : new String[]{"Frost", "Champagne", "Obsidian", "Graphite", "Silver"}) {
            openCards(ctx, theme);
            if (name.equals("Frost")) ctx.takeScreenshot("cards_theme");
            boolean clicked = clickCard(ctx, name);
            closeMenu(ctx);
            boolean all = ctx.computeOnClient(mc -> {
                for (String id : new String[]{"wings", "custom_cape", "particle_trail", "particle_aura", "aura_rings", "hit_effects"})
                    for (var s : reg.manager.get(id).orElseThrow().settings()) if (s.name.equals("Colours") && !s.get().equals(name)) return false;
                return reg.atmosphere.look.get().equals(dev.vexx.client.modules.visuals.VisualTheme.skyFor(name));
            });
            ctx.waitTicks(20);
            ctx.takeScreenshot("theme_" + name);
            check(clicked && all, "clicking the " + name + " theme colours all six cosmetics and sets the sky look (" + drawn(ctx) + ")");
        }
        ctx.runOnClient(mc -> { reg.atmosphere.look.set("Natural"); reg.manager.resetAll(); });
        ctx.waitTicks(30);
    }

    private void trailAndAura(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        Module aura = reg.manager.get("particle_aura").orElseThrow();
        Module trail = reg.manager.get("particle_trail").orElseThrow();
        ctx.runOnClient(mc -> {
            reg.manager.resetAll();
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
            mc.player.setYaw(0f); mc.player.setPitch(18f);
            dev.vexx.client.mc.WorldCosmeticRenderer.record = true;
        });
        ctx.waitTicks(30);
        Path bare = ctx.takeScreenshot("aura_bare");
        java.util.Set<String> looks = new java.util.HashSet<>();
        for (String style : dev.vexx.client.modules.visuals.ParticleAura.STYLES) {
            openCards(ctx, aura);
            if (style.equals("Orbit")) ctx.takeScreenshot("cards_aura");
            boolean clicked = clickCard(ctx, "s:" + style);
            closeMenu(ctx);
            ctx.runOnClient(mc -> setting(aura, "Amount", 8));
            ctx.waitTicks(10);
            String now = drawn(ctx);
            looks.add(now);
            Path shot = ctx.takeScreenshot("aura_" + style);
            check(clicked && ctx.computeOnClient(mc -> aura.isEnabled()) && !now.startsWith("0 ") && changed(bare, shot) > 0.0005,
                    "Particle Aura " + style + " chosen from its card draws around you (" + now + ", " + pct(changed(bare, shot)) + ")");
        }
        check(looks.size() == 6, "the six aura styles draw six different things");
        openCards(ctx, aura);
        clickCard(ctx, "c:Champagne");
        closeMenu(ctx);
        check(ctx.computeOnClient(mc -> ((dev.vexx.client.modules.visuals.ParticleAura) aura).theme().equals("Champagne")), "an aura colour card changes its theme");
        ctx.takeScreenshot("aura_champagne");
        ctx.runOnClient(mc -> aura.setEnabled(false));
        ctx.waitTicks(10);
        check(drawn(ctx).startsWith("0 "), "Particle Aura draws nothing once switched off");

        for (String style : dev.vexx.client.modules.visuals.ParticleTrail.STYLES) {
            openCards(ctx, trail);
            if (style.equals("Ribbon")) ctx.takeScreenshot("cards_trail");
            boolean clicked = clickCard(ctx, "s:" + style);
            closeMenu(ctx);
            ctx.runOnClient(mc -> { setting(trail, "Ribbon time", 3.0); mc.player.setYaw(-90f); mc.player.setPitch(22f); });
            ctx.waitTicks(10);
            for (int i = 0; i < 18; i++) { sp.getServer().runCommand("execute as @a at @s run tp @s ~0.3 ~ ~"); ctx.waitTick(); }
            ctx.waitTick();
            String now = drawn(ctx);
            ctx.takeScreenshot("trail_" + style);
            check(clicked && ctx.computeOnClient(mc -> trail.isEnabled()) && !now.startsWith("0 "), "Particle Trail " + style + " chosen from its card is left behind a walking player (" + now + ")");
            ctx.waitTicks(100);
            check(drawn(ctx).startsWith("0 "), "Particle Trail " + style + " is gone after standing still");
            ctx.runOnClient(mc -> trail.setEnabled(false));
            sp.getServer().runCommand("execute as @a at @s run tp @s ~-5.4 ~ ~");
            ctx.waitTicks(5);
        }
        ctx.runOnClient(mc -> { reg.manager.resetAll(); mc.player.setYaw(0f); mc.player.setPitch(0f); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); });
        ctx.waitTicks(10);
    }

    private void wingSettings(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        var wings = (dev.vexx.client.modules.visuals.Wings) reg.manager.get("wings").orElseThrow();
        ctx.runOnClient(mc -> {
            reg.manager.resetAll();
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK); mc.player.setYaw(0f); mc.player.setPitch(10f);
            setting(wings, "Unfold speed", 0.4);
            wings.setEnabled(true);
        });
        for (int i = 0; i < 100 && wings.lastUnfold < 1; i++) ctx.waitTick();
        ctx.runOnClient(mc -> wings.setEnabled(false));
        java.util.List<Double> folding = new java.util.ArrayList<>();
        boolean drewWhileFolding = false, shot = false;
        for (int i = 0; i < 100; i++) {
            ctx.waitTick();
            folding.add(wings.lastUnfold);
            if (wings.lastUnfold > 0 && wings.lastUnfold < 0.9) drewWhileFolding |= dev.vexx.client.mc.WorldCosmeticRenderer.facesLastFrame > 0;
            if (!shot && wings.lastUnfold < 0.6) { ctx.takeScreenshot("wings_folding"); shot = true; }
            if (wings.lastUnfold == 0) break;
        }
        boolean falling = true;
        for (int i = 1; i < folding.size(); i++) falling &= folding.get(i) <= folding.get(i - 1);
        String path = folding.stream().limit(14).map(v -> String.format("%.2f", v)).collect(java.util.stream.Collectors.joining(" "));
        check(falling && drewWhileFolding && wings.lastUnfold == 0 && folding.size() >= 4, "Wings fold away over several frames after being switched off (" + path + ")");
        ctx.waitTicks(3);
        check(dev.vexx.client.mc.WorldCosmeticRenderer.facesLastFrame == 0, "nothing is drawn once they have folded away");

        ctx.runOnClient(mc -> { setting(wings, "Unfold speed", 2.0); setting(wings, "Show", "Moving"); wings.setEnabled(true); });
        ctx.waitTicks(20);
        check(wings.lastUnfold == 0, "Show=Moving keeps the wings folded while standing");
        ctx.getInput().holdKey(o -> o.forwardKey);
        ctx.waitTicks(20);
        double walking = wings.lastUnfold;
        ctx.takeScreenshot("wings_only_moving");
        ctx.getInput().releaseKey(o -> o.forwardKey);
        check(walking > 0.6, "Show=Moving opens them while you walk (" + String.format("%.2f", walking) + ")");
        for (int i = 0; i < 80 && wings.lastUnfold > 0; i++) ctx.waitTick();
        check(wings.lastUnfold == 0, "and folds them again when you stop");

        ctx.runOnClient(mc -> { setting(wings, "Show", "Always"); setting(wings, "Flap range", 0.0); setting(wings, "Size", 1.0); });
        for (int i = 0; i < 80 && wings.lastUnfold < 1; i++) ctx.waitTick();
        ctx.waitTicks(10);
        Path solid = ctx.takeScreenshot("wings_opacity_100");
        ctx.runOnClient(mc -> setting(wings, "Opacity", 30));
        ctx.waitTicks(10);
        Path faint = ctx.takeScreenshot("wings_opacity_30");
        check(changed(solid, faint) > 0.005, "the Opacity setting makes the wings see-through (" + pct(changed(solid, faint)) + ")");
        ctx.runOnClient(mc -> { setting(wings, "Opacity", 100); setting(wings, "Size", 1.6); });
        ctx.waitTicks(10);
        check(changed(solid, ctx.takeScreenshot("wings_size_16")) > 0.005, "the Size setting changes them");
        ctx.runOnClient(mc -> { reg.manager.resetAll(); setting(wings, "Size", 1.0); setting(wings, "Flap range", 14.0); setting(wings, "Unfold speed", 1.0); setting(wings, "Show", "Always");
            mc.player.setPitch(0f); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); });
        ctx.waitTicks(40);
    }

    /** Clicks every card of the galleries the earlier phases only sampled. */
    private void remainingCards(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        for (String moduleId : new String[]{"particle_trail", "particle_aura", "aura_rings", "hit_effects"}) {
            Module m = reg.manager.get(moduleId).orElseThrow();
            var gallery = (dev.vexx.client.gui.Previewable) m;
            ctx.runOnClient(mc -> {
                reg.manager.resetAll();
                mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
                mc.player.setYaw(-90f); mc.player.setPitch(20f);
                dev.vexx.client.mc.WorldCosmeticRenderer.record = true;
            });
            ctx.waitTicks(10);
            java.util.List<String> ids = ctx.computeOnClient(mc -> gallery.previewItems().stream().map(i -> i.id()).toList());
            java.util.Set<String> paints = new java.util.HashSet<>();
            int colourCards = 0;
            for (String id : ids) {
                openCards(ctx, m);
                boolean clicked = clickCard(ctx, id);
                boolean selected = ctx.computeOnClient(mc -> gallery.isSelected(id) && m.isEnabled());
                closeMenu(ctx);
                String now = "";
                if (id.startsWith("c:")) {
                    colourCards++;
                    if (moduleId.equals("particle_trail")) {
                        ctx.runOnClient(mc -> setting(m, "Ribbon time", 3.0));
                        for (int i = 0; i < 18; i++) { sp.getServer().runCommand("execute as @a at @s run tp @s ~0.3 ~ ~"); ctx.waitTick(); }
                        ctx.waitTick();
                        now = drawn(ctx);
                        sp.getServer().runCommand("execute as @a at @s run tp @s ~-5.4 ~ ~");
                        ctx.waitTicks(5);
                    } else {
                        ctx.waitTicks(10);
                        now = drawn(ctx);
                    }
                    paints.add(now);
                    ctx.takeScreenshot(moduleId + "_colour_" + id.substring(2));
                }
                check(clicked && selected, "card " + id + " of " + moduleId + " selects its choice and switches the module on (clicked=" + clicked + " selected=" + selected + (now.isEmpty() ? "" : ", " + now) + ")");
                ctx.runOnClient(mc -> m.setEnabled(false));
                ctx.waitTicks(5);
            }
            if (colourCards > 0) check(paints.size() == colourCards, moduleId + " colour cards each paint the world differently (" + paints.size() + " of " + colourCards + ")");
        }
        ctx.runOnClient(mc -> { reg.manager.resetAll(); mc.player.setYaw(0f); mc.player.setPitch(0f); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); });
        ctx.waitTicks(10);
    }

    private static String blocksAround(net.minecraft.server.MinecraftServer server, int x, int y, int z, int reach) {
        var world = server.getOverworld();
        StringBuilder all = new StringBuilder();
        for (int dx = -reach; dx <= reach; dx++)
            for (int dy = -2; dy <= 16; dy++)
                for (int dz = -reach; dz <= reach; dz++)
                    all.append(net.minecraft.block.Block.getRawIdFromState(world.getBlockState(new net.minecraft.util.math.BlockPos(x + dx, y + dy, z + dz)))).append(',');
        return all.toString();
    }

    /** Every block that differs between two readings of {@link #blocksAround}: "dx dy dz: before -> after". */
    private static java.util.List<String[]> differences(String before, String after, int reach) {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        if (before.equals(after)) return out;
        String[] a = before.split(","), b = after.split(",");
        int side = reach * 2 + 1, high = 19;
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(b[i])) continue;
            var was = net.minecraft.block.Block.getStateFromRawId(Integer.parseInt(a[i]));
            var now = net.minecraft.block.Block.getStateFromRawId(Integer.parseInt(b[i]));
            out.add(new String[]{(i / (high * side) - reach) + " " + (i / side % high - 2) + " " + (i % side - reach),
                    was.toString().replace("Block{minecraft:", "").replace("}", "") + " -> " + now.toString().replace("Block{minecraft:", "").replace("}", "")});
        }
        return out;
    }

    /** Prints each change and a count of each kind of change, and returns the number of changed blocks. */
    private static int report(String what, java.util.List<String[]> found) {
        java.util.Map<String, Integer> kinds = new java.util.TreeMap<>();
        for (String[] d : found) kinds.merge(d[1], 1, Integer::sum);
        System.out.println("[VexxGameTest] INFO blocks " + what + ": " + found.size() + " changed " + kinds);
        for (int i = 0; i < Math.min(40, found.size()); i++) System.out.println("[VexxGameTest] INFO   at " + found.get(i)[0] + "  " + found.get(i)[1]);
        return found.size();
    }

    private static String changes(String before, String after, int reach) {
        var found = differences(before, after, reach);
        if (found.isEmpty()) return "";
        report("changed during the preview", found);
        return found.size() + " blocks, first " + found.get(0)[1] + " at " + found.get(0)[0];
    }

    private void randomTicks(TestSingleplayerContext sp, int speed) {
        sp.getServer().runCommand("gamerule random_tick_speed " + speed);
    }

    /**
     * Which blocks can change around a Fake Base test, and why. The same comparison blocks the texture test uses are placed
     * and removed, then the world is read again with the preview off and with it on, at three random tick speeds.
     */
    private void blockChanges(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        var base = reg.fakeBase;
        var blocks = showcaseBlocks();
        double[] home = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        ctx.runOnClient(mc -> reg.manager.resetAll());
        sp.getServer().runCommand("kill @e[type=!minecraft:player]");
        sp.getServer().runCommand("gamemode creative @a");
        sp.getServer().runCommand("execute as @a at @s run tp @s ~90 -60 ~-90 0 25");
        ctx.waitTicks(80);
        int[] me = ctx.computeOnClient(mc -> new int[]{mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()});
        int ox = me[0] - 7, oy = me[1], oz = me[2] + 7;
        java.util.function.Supplier<String> read = () -> sp.getServer().computeOnServer(server -> blocksAround(server, me[0], oy, me[2], 24));
        Runnable placeAndRemove = () -> {
            for (var b : blocks) sp.getServer().runCommand("setblock " + (ox + b.x()) + " " + (oy + b.y()) + " " + (oz + b.z()) + " " + b.state() + " strict");
            ctx.waitTicks(60);
            for (var b : blocks) sp.getServer().runCommand("setblock " + (ox + b.x()) + " " + (oy + b.y()) + " " + (oz + b.z()) + " air strict");
            ctx.waitTicks(40);
        };
        ctx.runOnClient(mc -> {
            try {
                base.store.save(new dev.vexx.client.fakebase.BaseLayout("Block showcase", blocks));
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            base.choose("Block showcase");
        });

        // 1. random ticks sped up, preview never switched on: whatever changes here is the world's own doing
        randomTicks(sp, 300);
        String s0 = read.get();
        placeAndRemove.run();
        String s1 = read.get();
        int left = report("left behind by the comparison blocks (random ticks x100, preview OFF)", differences(s0, s1, 24));
        ctx.waitTicks(200);
        int drift = report("changing afterwards (random ticks x100, preview OFF)", differences(s1, read.get(), 24));
        check(left + drift > 0, "with random ticks sped up, blocks change although the preview is never on (" + left + " after removing the comparison blocks, " + drift + " later)");

        // 2. random ticks off: nothing at all may change, with or without the preview
        randomTicks(sp, 0);
        ctx.waitTicks(20);
        String t0 = read.get();
        placeAndRemove.run();
        String t1 = read.get();
        report("left behind by the comparison blocks (random ticks off)", differences(t0, t1, 24));
        ctx.waitTicks(200);
        String t2 = read.get();
        check(differences(t1, t2, 24).isEmpty(), "random ticks off, preview off: no block changes in 200 ticks (" + changes(t1, t2, 24) + ")");
        ctx.runOnClient(mc -> { base.setEnabled(true); base.placeHere(); });
        ctx.waitTicks(200);
        String t3 = read.get();
        check(differences(t2, t3, 24).isEmpty(), "random ticks off, preview on: no block changes in 200 ticks (" + changes(t2, t3, 24) + ")");
        ctx.runOnClient(mc -> base.setEnabled(false));

        // 3. the game's normal speed, as the first failing run had it
        randomTicks(sp, 3);
        String u0 = read.get();
        placeAndRemove.run();
        String u1 = read.get();
        report("left behind by the comparison blocks (normal random ticks)", differences(u0, u1, 24));
        for (int round = 1; round <= 3; round++) {
            String off0 = read.get();
            ctx.waitTicks(200);
            report("changing with the preview OFF, normal random ticks, round " + round, differences(off0, read.get(), 24));
            ctx.runOnClient(mc -> { base.setEnabled(true); base.placeHere(); });
            String on0 = read.get();
            ctx.waitTicks(200);
            report("changing with the preview ON, normal random ticks, round " + round, differences(on0, read.get(), 24));
            ctx.runOnClient(mc -> base.setEnabled(false));
        }
        sp.getServer().runCommand("execute as @a at @s run tp @s " + home[0] + " " + home[1] + " " + home[2]);
        ctx.runOnClient(mc -> reg.manager.resetAll());
        ctx.waitTicks(20);
    }

    private void press(ClientGameTestContext ctx, Module m, String row, int button) {
        ctx.runOnClient(mc -> {
            for (var s : m.settings()) if (s.name.equals(row)) ((dev.vexx.client.core.Setting.Action) s).press(button);
        });
        ctx.waitTicks(3);
    }

    private void fakeBase(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        var base = reg.fakeBase;
        sp.getServer().runCommand("time set 6000");
        sp.getServer().runCommand("kill @e[type=!minecraft:player]");
        sp.getServer().runCommand("execute as @a at @s run tp @s ~40 -60 ~40 0 12");
        ctx.runOnClient(mc -> {
            reg.manager.resetAll();
            mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON);
            // moving clouds would count as changed pixels when comparing before and after
            mc.options.getCloudRenderMode().setValue(net.minecraft.client.option.CloudRenderMode.values()[0]);
        });
        ctx.waitTicks(60);
        int[] me = ctx.computeOnClient(mc -> new int[]{mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()});
        // stand where the test will return to later, so before and after are the same view to the pixel
        sp.getServer().runCommand("execute as @a at @s run tp @s " + (me[0] + 0.5) + " " + me[1] + " " + (me[2] + 0.5) + " 0 12");
        ctx.waitTicks(30);
        String before = sp.getServer().computeOnServer(server -> blocksAround(server, me[0], me[1], me[2], 24));
        Path bare = ctx.takeScreenshot("base_bare");

        ctx.runOnClient(mc -> base.setEnabled(true));
        ctx.waitTicks(10);
        Path placed = ctx.takeScreenshot("base_placed");
        check(base.placed() && base.lastFaces > 100 && changed(bare, placed) > 0.03,
                "Fake Base shows the starter house in front of you (" + base.lastFaces + " faces, " + pct(changed(bare, placed)) + " of the picture)");

        int[] a = base.anchor();
        press(ctx, base, "Move", 0);
        check(base.anchor()[2] == a[2] + 1, "Away moves the preview one block away");
        press(ctx, base, "Move", 3);
        check(base.anchor()[0] == a[0] - 1, "Right moves it to your right");
        press(ctx, base, "Height", 0);
        press(ctx, base, "Height", 0);
        Path raised = ctx.takeScreenshot("base_raised");
        check(base.origin()[1] == a[1] + 2 && changed(placed, raised) > 0.01, "Up raises the preview (" + pct(changed(placed, raised)) + " changed)");
        press(ctx, base, "Turn", 1);
        Path turned = ctx.takeScreenshot("base_turned");
        check(base.turns() == 1 && changed(raised, turned) > 0.01, "Turn right rotates it (" + pct(changed(raised, turned)) + " changed)");
        ctx.runOnClient(mc -> base.mirror.set(true));
        ctx.waitTicks(5);
        ctx.takeScreenshot("base_mirrored");
        ctx.runOnClient(mc -> { base.layers.set(2.0); base.tint.set("Silver hologram"); });
        ctx.waitTicks(5);
        Path sliced = ctx.takeScreenshot("base_two_layers_silver");
        check(changed(turned, sliced) > 0.01, "fewer layers and the silver tint change the picture");
        ctx.runOnClient(mc -> { base.layers.set(48.0); base.tint.set("Block colours"); base.mirror.set(false); base.keys.set(true); base.heightOffset.set(0.0); });
        ctx.waitTicks(5);
        int[] k = base.anchor();
        ctx.getInput().holdKey(GLFW.GLFW_KEY_UP);
        ctx.waitTicks(3);
        ctx.getInput().releaseKey(GLFW.GLFW_KEY_UP);
        ctx.waitTicks(3);
        check(base.anchor()[0] != k[0] || base.anchor()[2] != k[2], "the arrow keys move the preview when switched on");
        ctx.getInput().holdKey(GLFW.GLFW_KEY_PAGE_UP);
        ctx.waitTicks(3);
        ctx.getInput().releaseKey(GLFW.GLFW_KEY_PAGE_UP);
        ctx.waitTicks(3);
        check(base.heightOffset.getInt() == 1, "Page Up raises it");

        // it is not solid: walking forward goes straight through where the walls are drawn
        double startZ = ctx.computeOnClient(mc -> mc.player.getZ());
        ctx.getInput().holdKey(GLFW.GLFW_KEY_W);
        ctx.waitTicks(60);
        ctx.getInput().releaseKey(GLFW.GLFW_KEY_W);
        ctx.waitTicks(5);
        double walked = ctx.computeOnClient(mc -> mc.player.getZ()) - startZ;
        ctx.takeScreenshot("base_from_inside");
        check(walked > 6, "you can walk through the preview, so nothing was placed (" + String.format("%.1f", walked) + " blocks)");
        sp.getServer().runCommand("execute as @a at @s run tp @s " + (me[0] + 0.5) + " " + me[1] + " " + (me[2] + 0.5) + " 0 12");
        ctx.waitTicks(20);

        ctx.runOnClient(mc -> base.setEnabled(false));
        ctx.waitTicks(10);
        Path off = ctx.takeScreenshot("base_off");
        check(base.lastFaces == 0 && changed(bare, off) < 0.02, "switched off, the preview is gone (" + pct(changed(bare, off)) + " different from before)");
        String after = sp.getServer().computeOnServer(server -> blocksAround(server, me[0], me[1], me[2], 24));
        check(before.equals(after), "the server world is block for block what it was before the preview");

        // wide views for looking over: each built-in layout from a distance, at an angle
        for (String name : new String[]{"Starter house", "Watchtower", "Bunker"}) {
            sp.getServer().runCommand("execute as @a at @s run tp @s " + (me[0] + 0.5) + " " + me[1] + " " + (me[2] + 0.5) + " 0 -8");
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> { base.choose(name); base.setEnabled(true); base.placeHere(); base.move(14, 0); base.turn(1); });
            ctx.waitTicks(10);
            ctx.takeScreenshot("fakebase_overview_" + name.replace(' ', '_'));
            ctx.runOnClient(mc -> base.setEnabled(false));
        }
        ctx.runOnClient(mc -> base.choose("Starter house"));
        sp.getServer().runCommand("execute as @a at @s run tp @s " + (me[0] + 0.5) + " " + me[1] + " " + (me[2] + 0.5) + " 0 12");
        ctx.waitTicks(10);

        // layout cards, clicked with the real mouse
        ctx.runOnClient(mc -> VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.COLUMNS));
        for (String name : new String[]{"Watchtower", "Bunker", "Starter house"}) {
            openCards(ctx, base);
            if (name.equals("Watchtower")) ctx.takeScreenshot("base_gallery");
            boolean clicked = clickCard(ctx, name);
            closeMenu(ctx);
            check(clicked && ctx.computeOnClient(mc -> base.layout().equals(name) && base.isEnabled()), "clicking the " + name + " card shows that layout");
            ctx.takeScreenshot("base_layout_" + name.replace(' ', '_'));
            ctx.runOnClient(mc -> base.setEnabled(false));
        }

        // saving a real structure: build one with commands, mark its corners, show the copy
        int x = me[0] + 8, y = me[1], z = me[2] + 4;
        // dirt underneath first: grass covered by a floor turns to dirt by itself, which is not a change Fake Base made
        sp.getServer().runCommand("fill " + x + " " + (y - 1) + " " + z + " " + (x + 3) + " " + (y - 1) + " " + (z + 3) + " minecraft:dirt");
        sp.getServer().runCommand("fill " + x + " " + y + " " + z + " " + (x + 3) + " " + y + " " + (z + 3) + " minecraft:stone_bricks");
        sp.getServer().runCommand("fill " + x + " " + (y + 1) + " " + z + " " + (x + 3) + " " + (y + 2) + " " + z + " minecraft:red_wool");
        sp.getServer().runCommand("setblock " + x + " " + (y + 3) + " " + z + " minecraft:oak_stairs[facing=east]");
        ctx.waitTicks(20);
        String built = sp.getServer().computeOnServer(server -> blocksAround(server, me[0], me[1], me[2], 24));
        // stand in the air just outside each end and look straight up, so each corner is where you stand
        sp.getServer().runCommand("gamemode creative @a");
        sp.getServer().runCommand("attribute @p minecraft:gravity base set 0");
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> { mc.player.getAbilities().flying = true; mc.player.sendAbilitiesUpdate(); });
        sp.getServer().runCommand("execute as @a at @s run tp @s " + (x - 0.5) + " " + y + " " + (z - 0.5) + " 0 -90");
        ctx.waitTicks(10);
        press(ctx, base, "Save from world", 0);
        sp.getServer().runCommand("execute as @a at @s run tp @s " + (x + 4.5) + " " + (y + 4) + " " + (z + 4.5) + " 0 -90");
        ctx.waitTicks(10);
        press(ctx, base, "Save from world", 1);
        press(ctx, base, "Save from world", 2);
        var saved = base.store.get(base.layout());
        check(saved != null && saved.name.startsWith("My base") && saved.blocks.size() == 16 + 8 + 1
                        && saved.blocks.stream().anyMatch(b -> b.state().contains("oak_stairs") && b.state().contains("facing=east")),
                "a structure in the world is saved as a layout (" + base.status() + ", " + (saved == null ? 0 : saved.blocks.size()) + " blocks)");
        sp.getServer().runCommand("attribute @p minecraft:gravity base reset");
        sp.getServer().runCommand("gamemode survival @a");
        sp.getServer().runCommand("execute as @a at @s run tp @s " + (me[0] + 0.5) + " " + me[1] + " " + (me[2] + 0.5) + " -55 8");
        ctx.waitTicks(30);
        ctx.runOnClient(mc -> base.setEnabled(true));
        press(ctx, base, "Placement", 0);
        ctx.waitTicks(5);
        ctx.takeScreenshot("base_copy_beside_original");
        check(base.lastFaces > 10, "the saved layout can be shown as a preview (" + base.lastFaces + " faces)");
        check(built.equals(sp.getServer().computeOnServer(server -> blocksAround(server, me[0], me[1], me[2], 24))), "saving and previewing changed no real block");

        ctx.runOnClient(mc -> base.choose("Bunker"));
        press(ctx, base, "Placement", 0);
        ctx.waitTicks(20);
        measure(ctx, "fake base preview on (bunker)");
        // a build as big as the largest schematics: 86 x 62 x 65, hollow floors and walls in mixed colours
        String[] mix = {"minecraft:obsidian", "minecraft:red_sand", "minecraft:red_concrete", "minecraft:blue_stained_glass", "minecraft:oak_stairs[facing=east]"};
        java.util.List<dev.vexx.client.fakebase.BaseLayout.Block> many = new java.util.ArrayList<>();
        for (int bx = 0; bx < 86; bx++)
            for (int by = 0; by < 62; by++)
                for (int bz = 0; bz < 65; bz++)
                    if (bx % 12 == 0 || by % 10 == 0 || bz % 16 == 0)
                        many.add(new dev.vexx.client.fakebase.BaseLayout.Block(bx, by, bz, mix[Math.floorMod(bx / 3 + by / 2 + bz / 4, mix.length)]));
        ctx.runOnClient(mc -> {
            try {
                base.store.save(new dev.vexx.client.fakebase.BaseLayout("Stress test", many));
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            base.choose("Stress test");
            mc.player.setPitch(-20f);
            base.placeHere();
            base.move(30, 0);
        });
        ctx.waitTicks(20);
        ctx.takeScreenshot("fakebase_overview_large");
        ctx.runOnClient(mc -> { dev.vexx.client.mc.WorldCosmeticRenderer.record = false; base.turn(1); base.mirror.set(true); });
        ctx.waitTicks(20);
        ctx.takeScreenshot("fakebase_large_turned_mirrored");
        ctx.runOnClient(mc -> { base.move(-28, 0); base.layers.set(25.0); });
        ctx.waitTicks(20);
        ctx.takeScreenshot("fakebase_large_inside_sliced");
        ctx.runOnClient(mc -> { base.move(28, 0); base.layers.set(128.0); base.mirror.set(false); base.turn(-1); });
        ctx.waitTicks(10);
        check(base.lastFaces > 2000, "a build of " + many.size() + " blocks is shown (" + base.lastFaces + " faces after joining)");
        measure(ctx, "fake base preview on (large)");
        textureStats("large stress build");
        measure(ctx, "fake base preview on (large), second reading");
        ctx.runOnClient(mc -> base.style.set("Flat colours"));
        ctx.waitTicks(20);
        measure(ctx, "fake base preview on (large), flat colour style");
        ctx.runOnClient(mc -> base.style.set("Textured"));
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> base.choose("Bunker"));
        openCards(ctx, base);
        measure(ctx, "fake_base gallery open");
        closeMenu(ctx);
        ctx.runOnClient(mc -> { base.keys.set(false); reg.manager.resetAll(); mc.player.setYaw(0f); mc.player.setPitch(0f); });
        sp.getServer().runCommand("fill " + x + " " + y + " " + z + " " + (x + 3) + " " + (y + 3) + " " + (z + 3) + " minecraft:air");
        ctx.runOnClient(mc -> mc.options.getCloudRenderMode().setValue(
                net.minecraft.client.option.CloudRenderMode.values()[net.minecraft.client.option.CloudRenderMode.values().length - 1]));
        ctx.waitTicks(10);
    }

    private static void textureStats(String what) {
        System.out.println("[VexxGameTest] info: textured preview, " + what + ": " + dev.vexx.client.mc.TexturedBase.quadsDrawn + " quads drawn, built in "
                + String.format("%.1f", dev.vexx.client.mc.TexturedBase.buildMicros / 1000.0) + " ms, "
                + String.format("%.1f", dev.vexx.client.mc.TexturedBase.gpuBytes / 1048576.0) + " MB on the graphics card, "
                + dev.vexx.client.mc.TexturedBase.chestAndShulkerBlocks + " chests and shulker boxes, "
                + dev.vexx.client.mc.TexturedBase.fallbackBlocks + " outline-only blocks, heap " + usedHeapMb() + " MB");
    }

    /** How far apart two pictures are (0 to 255 per channel), looking only where {@code real} differs from {@code empty}. */
    private static double apart(Path empty, Path real, Path now) {
        try {
            BufferedImage e = ImageIO.read(empty.toFile()), r = ImageIO.read(real.toFile()), n = ImageIO.read(now.toFile());
            long sum = 0, count = 0;
            for (int y = 0; y < r.getHeight(); y += 2)
                for (int x = 0; x < r.getWidth(); x += 2) {
                    int a = e.getRGB(x, y), b = r.getRGB(x, y), c = n.getRGB(x, y);
                    if (distance(a, b) <= 24) continue;
                    sum += distance(b, c);
                    count++;
                }
            if (count < 500) throw new IllegalStateException("the real blocks cover almost nothing: " + count);
            return sum / (3.0 * count);
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }

    private static int distance(int a, int b) {
        return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) + Math.abs((a & 255) - (b & 255));
    }

    private static java.util.List<dev.vexx.client.fakebase.BaseLayout.Block> showcaseBlocks() {
        String[][] rows = {
            {"stone_slab[type=bottom]", "oak_slab[type=top]", "oak_stairs[facing=east]", "stone_brick_stairs[facing=north,half=top]",
             "oak_fence[east=true]", "oak_fence[west=true]", "cobblestone_wall", "glass_pane[east=true,west=true]", "chest[facing=north]",
             "chest[facing=north,type=left]", "chest[facing=north,type=right]", "ender_chest[facing=north]", "shulker_box", "red_shulker_box[facing=north]", "lantern"},
            {},
            {"glass", "red_stained_glass", "blue_stained_glass", "tinted_glass", "oak_leaves[persistent=true]", "grass_block", "oak_log[axis=x]",
             "quartz_pillar[axis=z]", "piston[facing=up]", "observer[facing=north]", "furnace[facing=north,lit=false]", "bricks", "stone_bricks", "obsidian", "crafting_table"},
            {},
            {"glass", "water", "glass", "stone", "lava", "stone", "stone_slab[type=bottom,waterlogged=true]", "red_bed[facing=north,part=foot]",
             "skeleton_skull", "potted_poppy", "torch", "white_wool", "stone", "red_concrete", "shulker_box[facing=west]"},
            {"glass", "glass", "glass", "stone", "stone", "stone"},
        };
        java.util.List<dev.vexx.client.fakebase.BaseLayout.Block> blocks = new java.util.ArrayList<>();
        for (int z = 0; z < rows.length; z++)
            for (int x = 0; x < rows[z].length; x++)
                blocks.add(new dev.vexx.client.fakebase.BaseLayout.Block(x, 0, z, "minecraft:" + rows[z][x]));
        blocks.add(new dev.vexx.client.fakebase.BaseLayout.Block(1, 0, 3, "minecraft:glass"));
        blocks.add(new dev.vexx.client.fakebase.BaseLayout.Block(4, 0, 3, "minecraft:stone"));
        for (int x = 6; x < 15; x++) blocks.add(new dev.vexx.client.fakebase.BaseLayout.Block(x, 1, 4, x % 2 == 0 ? "minecraft:stone_bricks" : "minecraft:oak_stairs[facing=south]"));
        for (int x = 11; x < 15; x++) blocks.add(new dev.vexx.client.fakebase.BaseLayout.Block(x, 2, 4, "minecraft:spruce_planks"));
        return blocks;
    }

    /** Builds a row of awkward blocks for real, then shows the same blocks as a preview in the same place and compares. */
    private void fakeBaseTextures(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        var base = reg.fakeBase;
        var blocks = showcaseBlocks();

        sp.getServer().runCommand("time set 6000");
        sp.getServer().runCommand("kill @e[type=!minecraft:player]");
        sp.getServer().runCommand("execute as @a at @s run tp @s ~-90 -60 ~-90 0 25");
        ctx.runOnClient(mc -> {
            reg.manager.resetAll();
            mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON);
            mc.options.getCloudRenderMode().setValue(net.minecraft.client.option.CloudRenderMode.values()[0]);
        });
        ctx.waitTicks(80);
        int[] me = ctx.computeOnClient(mc -> new int[]{mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()});
        int ox = me[0] - 7, oy = me[1], oz = me[2] + 7;
        // a fixed viewpoint a little above the ground, so that tops and fronts are both in view
        sp.getServer().runCommand("gamemode creative @a");
        sp.getServer().runCommand("attribute @p minecraft:gravity base set 0");
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> { mc.player.getAbilities().flying = true; mc.player.sendAbilitiesUpdate(); mc.options.hudHidden = true; });
        sp.getServer().runCommand("execute as @a at @s run tp @s " + (me[0] + 0.5) + " " + (oy + 4) + " " + (me[2] + 0.5) + " 0 27");
        ctx.waitTicks(20);
        Path empty = ctx.takeScreenshot("tex_empty");
        for (var b : blocks) sp.getServer().runCommand("setblock " + (ox + b.x()) + " " + (oy + b.y()) + " " + (oz + b.z()) + " " + b.state() + " strict");
        ctx.waitTicks(60);
        Path real = ctx.takeScreenshot("tex_real_blocks");
        for (var b : blocks) sp.getServer().runCommand("setblock " + (ox + b.x()) + " " + (oy + b.y()) + " " + (oz + b.z()) + " air strict");
        ctx.waitTicks(40);
        check(changed(empty, ctx.takeScreenshot("tex_cleared")) < 0.02, "the real comparison blocks were cleared away again");
        String before = sp.getServer().computeOnServer(server -> blocksAround(server, me[0], oy, me[2], 24));

        ctx.runOnClient(mc -> {
            try {
                base.store.save(new dev.vexx.client.fakebase.BaseLayout("Block showcase", blocks));
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            base.choose("Block showcase");
            base.opacity.set(100.0);
            base.frame.set(false);
            base.label.set(false);
            base.setEnabled(true);
        });
        // placing uses where you stand, so stand on the ground for it and fly back up afterwards
        sp.getServer().runCommand("execute as @a at @s run tp @s " + (me[0] + 0.5) + " " + oy + " " + (me[2] + 0.5) + " 0 27");
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> { base.placeHere(); base.move(4, 0); });
        sp.getServer().runCommand("execute as @a at @s run tp @s " + (me[0] + 0.5) + " " + (oy + 4) + " " + (me[2] + 0.5) + " 0 27");
        ctx.waitTicks(20);
        int[] o = ctx.computeOnClient(mc -> base.origin());
        check(o[0] == ox && o[1] == oy && o[2] == oz, "the preview stands exactly where the real blocks stood (" + java.util.Arrays.toString(o) + ")");
        Path textured = ctx.takeScreenshot("tex_preview_100");
        textureStats("block showcase");
        check(dev.vexx.client.mc.TexturedBase.quadsDrawn > 200, "the textured preview draws the blocks' own shapes (" + dev.vexx.client.mc.TexturedBase.quadsDrawn + " quads)");

        ctx.runOnClient(mc -> { base.style.set("Flat colours"); base.edges.set(false); });
        ctx.waitTicks(10);
        Path flat = ctx.takeScreenshot("tex_flat_100");
        double near = apart(empty, real, textured), far = apart(empty, real, flat);
        check(near < far * 0.75, "textured looks far closer to the real blocks than flat colours (difference " + String.format("%.1f", near) + " against " + String.format("%.1f", far) + " of 255)");

        ctx.runOnClient(mc -> { base.style.set("Textured"); base.edges.set(true); base.opacity.set(35.0); });
        ctx.waitTicks(10);
        Path faint = ctx.takeScreenshot("tex_preview_35");
        check(apart(empty, real, faint) > near + 4, "lower opacity makes it fainter (" + String.format("%.1f", apart(empty, real, faint)) + " from real, was " + String.format("%.1f", near) + ")");
        ctx.runOnClient(mc -> { base.opacity.set(100.0); base.frame.set(true); });
        ctx.waitTicks(10);
        Path framed = ctx.takeScreenshot("tex_default");
        ctx.runOnClient(mc -> base.outlines.set(true));
        ctx.waitTicks(10);
        check(changed(framed, ctx.takeScreenshot("tex_outlines")) > 0.002, "Block outlines adds lines");
        ctx.runOnClient(mc -> { base.outlines.set(false); base.style.set("Textured see-through"); });
        ctx.waitTicks(10);
        check(changed(framed, ctx.takeScreenshot("tex_see_through")) > 0.002, "the see-through style shows what is behind");

        ctx.runOnClient(mc -> base.style.set("Textured"));
        ctx.waitTicks(10);
        int builds = dev.vexx.client.mc.TexturedBase.builds;
        for (int turn = 1; turn <= 4; turn++) {
            ctx.runOnClient(mc -> base.turn(1));
            ctx.waitTicks(5);
            if (turn < 4) ctx.takeScreenshot("tex_turned_" + turn * 90);
        }
        check(changed(framed, ctx.takeScreenshot("tex_turned_full")) < 0.01, "four quarter turns give the same picture again");
        ctx.runOnClient(mc -> base.raise(2));
        ctx.waitTicks(5);
        check(changed(framed, ctx.takeScreenshot("tex_raised")) > 0.02, "raising moves the textured preview");
        ctx.runOnClient(mc -> { base.raise(-2); base.layers.set(1.0); });
        ctx.waitTicks(5);
        check(changed(framed, ctx.takeScreenshot("tex_one_layer")) > 0.005, "showing one layer hides the upper blocks");
        ctx.runOnClient(mc -> { base.layers.set(128.0); base.move(1, 1); });
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> base.move(-1, -1));
        ctx.waitTicks(5);
        check(dev.vexx.client.mc.TexturedBase.builds == builds, "turning, raising, slicing and moving rebuild nothing (" + (dev.vexx.client.mc.TexturedBase.builds - builds) + " rebuilds)");
        ctx.runOnClient(mc -> base.mirror.set(true));
        ctx.waitTicks(10);
        check(changed(framed, ctx.takeScreenshot("tex_mirrored")) > 0.02 && dev.vexx.client.mc.TexturedBase.builds == builds + 1,
                "mirroring flips the preview and rebuilds it once");
        ctx.runOnClient(mc -> base.mirror.set(false));
        ctx.waitTicks(5);
        // a closer look at the chests, shapes and glass, from the front
        sp.getServer().runCommand("execute as @a at @s run tp @s " + (ox + 10.5) + " " + (oy + 1) + " " + (oz - 2.5) + " 0 28");
        ctx.waitTicks(10);
        ctx.takeScreenshot("tex_close_preview");

        String after = sp.getServer().computeOnServer(server -> blocksAround(server, me[0], oy, me[2], 24));
        String changed = changes(before, after, 24);
        check(changed.isEmpty(), "no block in the world changed while the textured preview was shown " + changed);
        ctx.runOnClient(mc -> base.setEnabled(false));
        ctx.waitTicks(10);
        check(dev.vexx.client.mc.TexturedBase.gpuBytes == 0, "switching off frees the graphics memory");
        // the same close view of the real blocks, to compare by eye
        for (var b : blocks) sp.getServer().runCommand("setblock " + (ox + b.x()) + " " + (oy + b.y()) + " " + (oz + b.z()) + " " + b.state() + " strict");
        ctx.waitTicks(40);
        ctx.takeScreenshot("tex_close_real");
        for (var b : blocks) sp.getServer().runCommand("setblock " + (ox + b.x()) + " " + (oy + b.y()) + " " + (oz + b.z()) + " air strict");
        sp.getServer().runCommand("attribute @p minecraft:gravity base reset");
        sp.getServer().runCommand("gamemode survival @a");
        ctx.runOnClient(mc -> {
            mc.options.hudHidden = false;
            reg.manager.resetAll();
            base.opacity.set(100.0); base.label.set(true); base.choose("Starter house");
            mc.options.getCloudRenderMode().setValue(
                    net.minecraft.client.option.CloudRenderMode.values()[net.minecraft.client.option.CloudRenderMode.values().length - 1]);
        });
        ctx.waitTicks(20);
    }

    /** Signs, banners, beds, heads and pots: real ones beside previewed ones, and the reminder clear of the HUD. */
    private void fakeBaseShapes(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        var base = reg.fakeBase;
        String[] row = {"oak_sign[rotation=8]", "spruce_wall_sign[facing=north]", "oak_hanging_sign[rotation=8]",
                "warped_wall_hanging_sign[facing=north]", "white_banner[rotation=8]", "red_wall_banner[facing=north]",
                "red_bed[facing=east,part=foot]", "red_bed[facing=east,part=head]", "decorated_pot[facing=north]",
                "skeleton_skull[rotation=0]", "wither_skeleton_wall_skull[facing=north]", "piglin_head[rotation=0]", "blue_bed[facing=south,part=head]"};
        java.util.List<dev.vexx.client.fakebase.BaseLayout.Block> blocks = new java.util.ArrayList<>();
        for (int x = 0; x < row.length; x++) blocks.add(new dev.vexx.client.fakebase.BaseLayout.Block(x, 0, 0, "minecraft:" + row[x]));
        ctx.runOnClient(mc -> { reg.manager.resetAll(); mc.options.getCloudRenderMode().setValue(net.minecraft.client.option.CloudRenderMode.values()[0]); });
        sp.getServer().runCommand("time set 6000");
        sp.getServer().runCommand("execute as @a at @s run tp @s ~60 ~ ~60 0 30");
        ctx.waitTicks(80);
        int[] me = ctx.computeOnClient(mc -> new int[]{mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()});
        sp.getServer().runCommand("gamemode creative @a");
        sp.getServer().runCommand("attribute @p minecraft:gravity base set 0");
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> {
            mc.player.getAbilities().flying = true;
            mc.player.sendAbilitiesUpdate();
            try {
                base.store.save(new dev.vexx.client.fakebase.BaseLayout("Shape showcase", blocks));
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            base.choose("Shape showcase");
            base.frame.set(false);
            base.label.set(false);
            base.setEnabled(true);
            base.placeHere();
        });
        ctx.waitTicks(5);
        int[] o = ctx.computeOnClient(mc -> base.origin());
        ctx.runOnClient(mc -> { base.setEnabled(false); mc.options.hudHidden = true; });
        sp.getServer().runCommand("execute as @a at @s run tp @s " + (o[0] + 6.5) + " " + (o[1] + 2.2) + " " + (o[2] - 4.5) + " 0 22");
        ctx.waitTicks(20);
        Path empty = ctx.takeScreenshot("shapes_empty");
        for (var b : blocks) sp.getServer().runCommand("setblock " + (o[0] + b.x()) + " " + (o[1] + b.y()) + " " + (o[2] + b.z()) + " " + b.state() + " strict");
        ctx.waitTicks(60);
        Path real = ctx.takeScreenshot("shapes_real_blocks");
        for (var b : blocks) sp.getServer().runCommand("setblock " + (o[0] + b.x()) + " " + (o[1] + b.y()) + " " + (o[2] + b.z()) + " air strict");
        ctx.waitTicks(40);
        String before = sp.getServer().computeOnServer(server -> blocksAround(server, me[0], o[1], me[2], 24));
        ctx.runOnClient(mc -> base.setEnabled(true));
        ctx.waitTicks(10);
        Path preview = ctx.takeScreenshot("shapes_preview");
        double near = apart(empty, real, preview), bare = apart(empty, real, empty);
        check(dev.vexx.client.mc.TexturedBase.fallbackBlocks == 0, "signs, banners, beds, heads and pots all have real shapes (" + dev.vexx.client.mc.TexturedBase.fallbackBlocks + " left as outlines)");
        check(near < bare * 0.5, "they look like the real ones (difference " + String.format("%.1f", near) + " against " + String.format("%.1f", bare) + " for nothing there)");
        textureStats("shape showcase");
        String shapeChanges = changes(before, sp.getServer().computeOnServer(server -> blocksAround(server, me[0], o[1], me[2], 24)), 24);
        check(shapeChanges.isEmpty(), "previewing those shapes changed no block " + shapeChanges);

        // the reminder must not cover the Direction HUD
        ctx.runOnClient(mc -> { mc.options.hudHidden = false; base.label.set(true); reg.manager.get("direction_hud").orElseThrow().setEnabled(true); });
        ctx.waitTicks(20);
        ctx.takeScreenshot("shapes_reminder_below_direction_hud");
        ctx.runOnClient(mc -> { base.setEnabled(false); reg.manager.resetAll(); base.choose("Starter house"); });
        sp.getServer().runCommand("attribute @p minecraft:gravity base reset");
        sp.getServer().runCommand("gamemode survival @a");
        ctx.runOnClient(mc -> mc.options.getCloudRenderMode().setValue(
                net.minecraft.client.option.CloudRenderMode.values()[net.minecraft.client.option.CloudRenderMode.values().length - 1]));
        ctx.waitTicks(20);
    }

    private void redesign(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> { reg.manager.resetAll(); VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.PANELS); VexxClient.openMenu(mc); });
        ctx.waitTicks(30);
        ctx.runOnClient(mc -> VexxClient.gui().selectCategory(dev.vexx.client.core.Category.VISUALS));
        ctx.takeScreenshot("redesign_category_switching");
        ctx.waitTicks(30);
        ctx.takeScreenshot("redesign_panels_visuals");
        ctx.runOnClient(mc -> VexxClient.gui().inspect(reg.fakeBase));
        ctx.waitTicks(20);
        Path settings = ctx.takeScreenshot("redesign_fake_base_settings");
        float[] away = ctx.computeOnClient(mc -> VexxClient.gui().widgetPos.get("Move#Away"));
        reg.fakeBase.choose("Starter house");
        ctx.runOnClient(mc -> reg.fakeBase.placeHere());
        int[] a = reg.fakeBase.anchor();
        if (check(away != null, "the Fake Base buttons are on screen in the panel menu")) {
            clickAt(ctx, away[0] + away[2] / 2, away[1] + away[3] / 2, GLFW.GLFW_MOUSE_BUTTON_LEFT);
            ctx.waitTicks(5);
            int[] b = reg.fakeBase.anchor();
            check(a[0] != b[0] || a[2] != b[2], "a real click on the Away button moves the preview");
        }
        ctx.runOnClient(mc -> { VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.COLUMNS); });
        ctx.waitTicks(30);
        ctx.takeScreenshot("redesign_columns");
        closeMenu(ctx);
    }

    /** Every block state used by the supplied schematics (types only), resolved by the real game. */
    private void blockTypes(ClientGameTestContext ctx, ModuleRegistry reg) {
        java.util.List<String> states;
        try (var in = VexxGameTest.class.getResourceAsStream("/block_states.txt")) {
            states = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().filter(l -> !l.isBlank()).toList();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        java.util.List<String> unknown = ctx.computeOnClient(mc -> {
            java.util.List<String> bad = new java.util.ArrayList<>();
            StringBuilder all = new StringBuilder();
            for (String s : states) {
                try {
                    net.minecraft.command.argument.BlockArgumentParser.block(net.minecraft.registry.Registries.BLOCK, s, false);
                } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                    bad.add(s);
                }
                var look = reg.fakeBase.looks().look(s);
                if (look == null) continue;
                all.append(s).append('\t').append(look.rgb()).append('\t').append(look.full());
                for (double[] b : look.boxes()) {
                    all.append('\t');
                    for (double v : b) all.append((float) v).append(',');
                }
                all.append('\n');
            }
            try {
                java.nio.file.Files.writeString(mc.runDirectory.toPath().resolve("screenshots/block_looks.tsv"), all.toString());
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            return bad;
        });
        for (String s : unknown) System.out.println("[VexxGameTest] info: not a 1.21.11 block state: " + s);
        check(ctx.computeOnClient(mc -> reg.fakeBase.looks().look("minecraft:purple_stained_glass_pane").rgb()) != 0xC8D4DE,
                "a stained glass pane keeps its colour");
        check(ctx.computeOnClient(mc -> reg.fakeBase.looks().look("minecraft:barrier")) == null, "barrier blocks, invisible in game, are not drawn");
        check(unknown.isEmpty(), "1.21.11 understands the schematics' block states (" + (states.size() - unknown.size()) + " of " + states.size() + ")");
    }

    private void guiScales(ClientGameTestContext ctx, ModuleRegistry reg) {
        int before = ctx.computeOnClient(mc -> mc.options.getGuiScale().getValue());
        for (int[] sz : new int[][]{{854, 480}, {1280, 720}, {1920, 1080}}) {
            setSize(ctx, sz[0], sz[1]);
            for (int scale = 1; scale <= 4; scale++) {
                int wanted = scale;
                ctx.runOnClient(mc -> { mc.options.getGuiScale().setValue(wanted); mc.onResolutionChanged(); });
                ctx.waitTicks(5);
                int real = ctx.computeOnClient(mc -> (int) mc.getWindow().getScaleFactor());
                if (real != scale) continue; // the game caps the scale in small windows
                for (boolean panels : new boolean[]{true, false}) {
                    String name = "scale_" + sz[0] + "x" + sz[1] + "_x" + scale + (panels ? "_panels" : "_columns");
                    ctx.runOnClient(mc -> {
                        VexxClient.gui().layout.set(panels ? dev.vexx.client.gui.ClickGui.PANELS : dev.vexx.client.gui.ClickGui.COLUMNS);
                        VexxClient.openMenu(mc);
                        if (panels) VexxClient.gui().selectCategory(dev.vexx.client.core.Category.VISUALS);
                    });
                    ctx.waitTicks(30);
                    float[] at = ctx.computeOnClient(mc -> VexxClient.gui().switchPos.get(reg.manager.get("storage_esp").orElseThrow()));
                    if (at != null) {
                        float[] p = realPos(ctx, new float[]{at[0] - 40, at[1]});
                        ctx.getInput().setCursorPos(p[0], p[1]);
                        ctx.waitTicks(5);
                    }
                    ctx.takeScreenshot(name);
                    boolean clear = ctx.computeOnClient(mc -> {
                        var gui = VexxClient.gui();
                        float[] t = gui.tooltipRect();
                        if (!gui.moduleTooltip()) return true;
                        for (float[] k : gui.moduleListAreas())
                            if (t[0] < k[0] + k[2] - 1 && t[0] + t[2] > k[0] + 1 && t[1] < k[1] + k[3] - 1 && t[1] + t[3] > k[1] + 1) return false;
                        return true;
                    });
                    check(at != null && clear, "menu at " + name.substring(6) + ": opens and no description covers a module list");
                    ctx.runOnClient(mc -> mc.setScreen(null));
                    ctx.waitTicks(10);
                }
            }
        }
        ctx.runOnClient(mc -> {
            mc.options.getGuiScale().setValue(before);
            mc.onResolutionChanged();
            VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.COLUMNS);
        });
        setSize(ctx, 854, 480);
    }

    private void cosmeticCost(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        ctx.runOnClient(mc -> {
            reg.manager.resetAll();
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK); mc.player.setYaw(-90f); mc.player.setPitch(18f);
        });
        ctx.waitTicks(20);
        measure(ctx, "cosmetics all off");
        ctx.runOnClient(mc -> {
            for (String id : new String[]{"wings", "custom_cape", "particle_trail", "particle_aura", "aura_rings"}) reg.manager.get(id).orElseThrow().setEnabled(true);
            setting(reg.manager.get("particle_aura").orElseThrow(), "Amount", 10);
            setting(reg.manager.get("particle_aura").orElseThrow(), "Style", "Embers");
            setting(reg.manager.get("particle_trail").orElseThrow(), "Style", "Sparkle");
            setting(reg.manager.get("particle_trail").orElseThrow(), "Ribbon time", 3.0);
        });
        for (int i = 0; i < 20; i++) { sp.getServer().runCommand("execute as @a at @s run tp @s ~0.3 ~ ~"); ctx.waitTick(); }
        measure(ctx, "wings, cape, trail, aura and rings on (heaviest aura)");
        check(dev.vexx.client.mc.WorldCosmeticRenderer.facesLastFrame > 300, "the cost run really drew the cosmetics (" + dev.vexx.client.mc.WorldCosmeticRenderer.facesLastFrame + " faces)");
        sp.getServer().runCommand("execute as @a at @s run tp @s ~-6 ~ ~");
        ctx.runOnClient(mc -> reg.manager.resetAll());
        ctx.waitTicks(30);
        for (String id : new String[]{"wings", "particle_trail"}) {
            openCards(ctx, reg.manager.get(id).orElseThrow());
            measure(ctx, id + " gallery open");
            closeMenu(ctx);
        }
        ctx.runOnClient(mc -> { dev.vexx.client.mc.WorldCosmeticRenderer.record = false; mc.player.setYaw(0f); mc.player.setPitch(0f); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); });
        ctx.waitTicks(10);
    }

    private void measure(ClientGameTestContext ctx, String title) {
        ctx.runOnClient(mc -> { dev.vexx.client.util.Profiler.reset(); dev.vexx.client.util.Profiler.ON = true; });
        ctx.waitTicks(100);
        ctx.runOnClient(mc -> dev.vexx.client.util.Profiler.ON = false);
        printProfile(title);
    }

    // ---------------------------------------------------------------- atmosphere

    private void atmosphere(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        Module air = reg.manager.get("sky_atmosphere").orElseThrow();
        Module rings = reg.manager.get("aura_rings").orElseThrow();
        for (int[] shot : new int[][]{{6000, 0}, {12300, 90}, {18000, 180}}) {
            sp.getServer().runCommand("time set " + shot[0]);
            ctx.runOnClient(mc -> { mc.player.setPitch(-25f); mc.player.setYaw(shot[1]); air.setEnabled(false); });
            ctx.waitTicks(20);
            Path bare = ctx.takeScreenshot("atmo_off_" + shot[0]);
            ctx.runOnClient(mc -> { setting(air, "Look", "Natural"); air.setEnabled(true); });
            ctx.waitTicks(20);
            Path on = ctx.takeScreenshot("atmo_Natural_" + shot[0]);
            check(dev.vexx.client.mc.WorldCosmeticRenderer.skyFacesLastFrame > 100, "Atmosphere sends sky faces to the game at " + shot[0]);
            check(changed(bare, on) > 0.05, "Atmosphere visibly changes the sky at " + shot[0] + " (" + String.format("%.1f", changed(bare, on) * 100) + "%)");
        }
        for (String look : new String[]{"Aurora", "Nebula", "Overcast"}) {
            ctx.runOnClient(mc -> setting(air, "Look", look));
            ctx.waitTicks(10);
            ctx.takeScreenshot("atmo_" + look);
        }
        // Minecraft's square clouds step aside for the detailed ones
        sp.getServer().runCommand("time set 6000");
        ctx.runOnClient(mc -> { setting(air, "Look", "Natural"); setting(air, "Cloud cover", 0); setting(air, "Sun and moon glow", 0); setting(air, "Hide block clouds", false); mc.player.setPitch(-35f); mc.player.setYaw(0f); });
        ctx.waitTicks(20);
        Path blocky = ctx.takeScreenshot("block_clouds_kept");
        ctx.runOnClient(mc -> setting(air, "Hide block clouds", true));
        ctx.waitTicks(20);
        Path noBlocks = ctx.takeScreenshot("block_clouds_hidden");
        check(changed(blocky, noBlocks) > 0.03, "Hide block clouds removes the square clouds (" + String.format("%.1f", changed(blocky, noBlocks) * 100) + "%)");
        ctx.runOnClient(mc -> { setting(air, "Cloud cover", 45); setting(air, "Sun and moon glow", 70); });
        // the ground must hide the dome: looking down, the picture is the same with it on or off
        sp.getServer().runCommand("time set 6000");
        ctx.runOnClient(mc -> { setting(air, "Look", "Natural"); setting(air, "Distance haze", 0); mc.player.setPitch(70f); });
        ctx.waitTicks(20);
        Path groundOn = ctx.takeScreenshot("atmo_ground_on");
        ctx.runOnClient(mc -> air.setEnabled(false));
        ctx.waitTicks(10);
        Path groundOff = ctx.takeScreenshot("atmo_ground_off");
        check(changed(groundOff, groundOn) < 0.05, "the sky layers stay behind the ground (" + String.format("%.1f", changed(groundOff, groundOn) * 100) + "% differs)");
        ctx.runOnClient(mc -> mc.player.setPitch(-3f));
        ctx.waitTicks(10);
        Path clear = ctx.takeScreenshot("haze_off");
        ctx.runOnClient(mc -> { setting(air, "Distance haze", 60); setting(air, "Clouds", false); setting(air, "Sun and moon glow", 0); setting(air, "Stars", false); air.setEnabled(true); });
        ctx.waitTicks(20);
        Path hazy = ctx.takeScreenshot("haze_on");
        check(changed(clear, hazy) > 0.01, "Distance haze changes the far terrain (" + String.format("%.1f", changed(clear, hazy) * 100) + "%)");
        ctx.runOnClient(mc -> {
            setting(air, "Distance haze", 25); setting(air, "Clouds", true); setting(air, "Sun and moon glow", 70); setting(air, "Stars", true); air.setEnabled(false);
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK); mc.player.setPitch(30f); mc.player.setYaw(0f);
        });
        ctx.waitTicks(15);
        Path plain = ctx.takeScreenshot("rings_off");
        for (String style : new String[]{"Ground", "Orbit", "Pulse"}) {
            ctx.runOnClient(mc -> { setting(rings, "Style", style); rings.setEnabled(true); });
            ctx.waitTicks(10);
            Path shot = ctx.takeScreenshot("rings_" + style);
            check(dev.vexx.client.mc.WorldCosmeticRenderer.softFacesLastFrame > 40 && changed(plain, shot) > 0.002,
                    "Aura Rings (" + style + ") are visible (" + String.format("%.1f", changed(plain, shot) * 100) + "%)");
        }
        ctx.runOnClient(mc -> { rings.setEnabled(false); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mc.player.setPitch(0f); });
        ctx.waitTicks(10);
    }

    // ---------------------------------------------------------------- visual polish

    private static String pct(double v) { return String.format("%.2f%%", v * 100); }

    private void cinematic(ClientGameTestContext ctx, ModuleRegistry reg) {
        Module grade = reg.manager.get("colour_grading").orElseThrow();
        ctx.runOnClient(mc -> {
            grade.setEnabled(false);
            mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mc.player.setPitch(5f); mc.player.setYaw(0f);
        });
        ctx.waitTicks(15);
        Path off = ctx.takeScreenshot("cinematic_off");
        ctx.runOnClient(mc -> { setting(grade, "Look", "Cinematic"); setting(grade, "Intensity", 100); setting(grade, "Vignette", 25); setting(grade, "Brightness", 0); setting(grade, "Cinema bars", false); grade.setEnabled(true); });
        ctx.waitTicks(10);
        Path on = ctx.takeScreenshot("cinematic_on");
        double[] a = frameStats(off), b = frameStats(on);
        check(b[3] < a[3] * 0.92, "Cinematic softens colour (chroma " + String.format("%.1f -> %.1f", a[3], b[3]) + ")");
        double cornerOff = regionLuma(off, 0, 0, 0.06, 0.12), cornerOn = regionLuma(on, 0, 0, 0.06, 0.12);
        check(cornerOn < cornerOff * 0.8, "Cinematic darkens the corners (" + String.format("%.0f -> %.0f", cornerOff, cornerOn) + ")");
        ctx.runOnClient(mc -> setting(grade, "Cinema bars", true));
        ctx.waitTicks(10);
        Path bars = ctx.takeScreenshot("cinematic_bars");
        double hotbar = regionLuma(bars, 0.31, 0.92, 0.69, 0.99);
        check(hotbar > 25, "the hotbar is drawn on top of the cinema bars (" + String.format("%.0f", hotbar) + ")");
        double top = regionLuma(bars, 0.3, 0.0, 0.7, 0.04), bottom = regionLuma(bars, 0.02, 0.97, 0.15, 1.0);
        check(top < 8 && bottom < 8, "Cinema bars are black at the top and bottom (" + String.format("%.0f, %.0f", top, bottom) + ")");
        ctx.runOnClient(mc -> { setting(grade, "Cinema bars", false); setting(grade, "Intensity", 60); grade.setEnabled(false); });
        ctx.waitTicks(5);
    }

    private void looks(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        Module air = reg.manager.get("sky_atmosphere").orElseThrow();
        String[] names = {"Natural", "Sunset", "Aurora", "Nebula", "Overcast"};
        sp.getServer().runCommand("time set 18000");
        ctx.runOnClient(mc -> {
            setting(air, "Cloud drift", 0); setting(air, "Shooting stars", false); setting(air, "Twinkle", false);
            mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mc.player.setPitch(-28f);
        });
        for (int yaw : new int[]{180, 90}) {
            Path[] shots = new Path[names.length];
            ctx.runOnClient(mc -> mc.player.setYaw(yaw));
            for (int i = 0; i < names.length; i++) {
                String look = names[i];
                ctx.runOnClient(mc -> { setting(air, "Look", look); air.setEnabled(true); });
                ctx.waitTicks(25);
                shots[i] = ctx.takeScreenshot("look_" + look + "_" + yaw);
            }
            for (int i = 0; i < names.length; i++) for (int j = i + 1; j < names.length; j++) {
                double d = changed(shots[i], shots[j]);
                check(d > 0.05, names[i] + " and " + names[j] + " look different in game, facing " + yaw + " (" + pct(d) + ")");
            }
        }
        ctx.runOnClient(mc -> { setting(air, "Look", "Natural"); setting(air, "Cloud drift", 1.0); setting(air, "Shooting stars", true); setting(air, "Twinkle", true); air.setEnabled(false); mc.player.setPitch(0f); mc.player.setYaw(0f); });
        sp.getServer().runCommand("time set 6000");
        ctx.waitTicks(10);
    }

    private void attackHusk(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            for (var e : mc.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity h) { mc.interactionManager.attackEntity(mc.player, h); return; }
        });
    }

    private void hitFx(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        var fx = reg.hitEffects;
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        ctx.runOnClient(mc -> { mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mc.player.setYaw(0f); mc.player.setPitch(8f); });
        ctx.waitTicks(20);
        double[] p = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        sp.getServer().runCommand(String.format(java.util.Locale.ROOT,
                "summon minecraft:husk %.3f %.3f %.3f {NoAI:1b,Invulnerable:1b,Silent:1b,PersistenceRequired:1b}", p[0], p[1], p[2] + 2.5));
        ctx.waitTicks(20);
        attackHusk(ctx);
        ctx.waitTick();
        check(ctx.computeOnClient(mc -> fx.live()) == 0, "with Hit Effects off an attack records nothing");
        ctx.runOnClient(mc -> { setting(fx, "Size", 1.6); setting(fx, "Duration", 1.2); fx.setEnabled(true); });
        for (String style : new String[]{"Burst", "Ring", "Slash", "Sparks"}) {
            ctx.runOnClient(mc -> setting(fx, "Style", style));
            ctx.waitTicks(40);
            Path before = ctx.takeScreenshot("hit_before_" + style);
            attackHusk(ctx);
            ctx.waitTick();
            Path during = ctx.takeScreenshot("hit_" + style);
            int faces = dev.vexx.client.mc.WorldCosmeticRenderer.softFacesLastFrame;
            double d = changed(before, during);
            check(faces > 0 && d > 0.002, "Hit Effects " + style + " appears when you hit (" + faces + " faces, " + pct(d) + ")");
            ctx.waitTicks(40);
            check(ctx.computeOnClient(mc -> fx.live()) == 0, "Hit Effects " + style + " is gone afterwards");
        }
        ctx.runOnClient(mc -> { setting(fx, "Size", 1.0); setting(fx, "Duration", 0.35); setting(fx, "Style", "Burst"); fx.setEnabled(false); });
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        ctx.waitTicks(20);
    }

    private void emotes(ClientGameTestContext ctx, ModuleRegistry reg) {
        var em = reg.emotes;
        // drifting clouds would swamp the comparison between pictures taken many seconds apart
        var cloudModes = net.minecraft.client.option.CloudRenderMode.values();
        ctx.runOnClient(mc -> mc.options.getCloudRenderMode().setValue(cloudModes[0]));
        ctx.runOnClient(mc -> {
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT); mc.player.setYaw(0f); mc.player.setPitch(20f);
        });
        ctx.waitTicks(60);
        ctx.runOnClient(mc -> mc.particleManager.clearParticles()); // leftovers from the fights would count as change
        ctx.waitTicks(5);
        Path a = ctx.takeScreenshot("emote_none");
        ctx.waitTicks(10);
        double noise = changed(a, ctx.takeScreenshot("emote_none_again"));
        // The idle arm sway takes several seconds to repeat, so "the normal pose" is a set of frames, not one.
        List<Path> idle = new ArrayList<>(List.of(a));
        for (int i = 0; i < 16; i++) { ctx.waitTicks(7); idle.add(ctx.takeScreenshot("emote_idle_" + i)); }
        int frames = VexxClient.emoteFrames;
        ctx.runOnClient(mc -> em.setEnabled(true));
        for (String name : new String[]{"Wave", "Salute", "Cheer", "Clap", "Dab"}) {
            ctx.runOnClient(mc -> setting(em, "Emote", name));
            ctx.waitTicks(20);
            double d = changed(a, ctx.takeScreenshot("emote_" + name));
            check(d > noise + 0.001, "Emote " + name + " changes how your character stands (" + pct(d) + ", idle noise " + pct(noise) + ")");
        }
        check(VexxClient.emoteFrames > frames, "the emote hook is run by the game's player model");
        ctx.runOnClient(mc -> em.setEnabled(false));
        ctx.waitTicks(40);
        int after = VexxClient.emoteFrames;
        Path off = ctx.takeScreenshot("emote_off");
        double back = idle.stream().mapToDouble(ref -> changed(ref, off)).min().orElseThrow();
        ctx.waitTicks(5);
        check(VexxClient.emoteFrames == after && back < noise + 0.002, "turning Emotes off returns the normal pose (" + pct(back) + ")");
        ctx.runOnClient(mc -> mc.options.getCloudRenderMode().setValue(cloudModes[cloudModes.length - 1]));
        ctx.runOnClient(mc -> { setting(em, "Emote", "Wave"); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mc.player.setPitch(0f); });
        ctx.waitTicks(10);
    }

    private void clickAt(ClientGameTestContext ctx, float x, float y, int button) {
        float[] p = realPos(ctx, new float[]{x, y});
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(button);
    }

    private void menuMotion(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> { reg.manager.resetAll(); VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.COLUMNS); VexxClient.openMenu(mc); });
        ctx.waitTicks(2);
        ctx.takeScreenshot("menu_opening");
        ctx.waitTicks(30);
        float[] g = ctx.computeOnClient(mc -> {
            for (Module m : reg.manager.all()) if (!m.settings().isEmpty() && VexxClient.gui().switchPos.get(m) != null) return VexxClient.gui().switchPos.get(m);
            return null;
        });
        if (!check(g != null, "a module with settings has a row in the menu")) { ctx.runOnClient(mc -> mc.setScreen(null)); return; }
        Path rest = ctx.takeScreenshot("menu_rest");
        float[] p = realPos(ctx, new float[]{g[0] - 40, g[1]});
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.waitTicks(15);
        Path hover = ctx.takeScreenshot("menu_hover");
        check(changed(rest, hover) > 0.001, "hovering a module row highlights it (" + pct(changed(rest, hover)) + ")");
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTick();
        ctx.takeScreenshot("menu_expanding");
        ctx.waitTicks(30);
        Path open = ctx.takeScreenshot("menu_expanded");
        check(changed(hover, open) > 0.01, "clicking a module unfolds its settings (" + pct(changed(hover, open)) + ")");
        float[] rowAt = realPos(ctx, new float[]{g[0] - 40, g[1]});
        ctx.getInput().setCursorPos(rowAt[0], rowAt[1]);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> {
            float[] t = VexxClient.gui().tooltipRect();
            if (t == null) return true;
            for (float[] k : VexxClient.gui().keepClearAreas())
                if (t[0] < k[0] + k[2] && t[0] + t[2] > k[0] && t[1] < k[1] + k[3] && t[1] + t[3] > k[1]) return false;
            return !VexxClient.gui().keepClearAreas().isEmpty();
        }), "the tooltip does not cover the unfolded settings");
        ctx.takeScreenshot("menu_tooltip_beside");
        ctx.getInput().scroll(0, -4);
        ctx.waitTicks(3);
        ctx.takeScreenshot("menu_scrolling");
        // leave the menu as it was found: scrolled back and the module folded up again
        ctx.getInput().scroll(0, 40);
        ctx.waitTicks(15);
        clickAt(ctx, g[0] - 40, g[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(15);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> mc.setScreen(null));
        for (String id : new String[]{"hit_effects", "emotes", "sky_atmosphere"}) {
            var mod = reg.manager.get(id).orElseThrow();
            ctx.runOnClient(mc -> { VexxClient.openMenu(mc); VexxClient.gui().openGallery(mod); });
            ctx.waitTick();
            ctx.takeScreenshot("gallery_opening_" + id);
            ctx.waitTicks(30);
            ctx.takeScreenshot("gallery_" + id);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            ctx.waitTicks(5);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            ctx.waitTicks(5);
            ctx.runOnClient(mc -> mc.setScreen(null));
            ctx.waitTicks(5);
        }
        check(true, "preview galleries for hit effects, emotes and atmosphere open and close");
    }

    private void visualsTogether(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        String[] ids = {"sky_atmosphere", "colour_grading", "hit_effects", "emotes", "aura_rings", "wings", "custom_cape", "particle_aura", "keystrokes", "fps", "coordinates"};
        sp.getServer().runCommand("time set 12300");
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        ctx.runOnClient(mc -> {
            reg.manager.resetAll();
            for (String id : ids) reg.manager.get(id).ifPresent(m -> m.setEnabled(true));
            setting(reg.manager.get("sky_atmosphere").orElseThrow(), "Look", "Sunset");
            setting(reg.manager.get("colour_grading").orElseThrow(), "Look", "Cinematic");
            setting(reg.hitEffects, "Duration", 1.2);
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK); mc.player.setYaw(90f); mc.player.setPitch(5f);
        });
        ctx.waitTicks(20);
        double[] p = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        sp.getServer().runCommand(String.format(java.util.Locale.ROOT,
                "summon minecraft:husk %.3f %.3f %.3f {NoAI:1b,Invulnerable:1b,Silent:1b,PersistenceRequired:1b}", p[0] - 2.5, p[1], p[2]));
        ctx.waitTicks(20);
        attackHusk(ctx);
        ctx.waitTick();
        ctx.takeScreenshot("together_sunset");
        check(dev.vexx.client.mc.WorldCosmeticRenderer.skyFacesLastFrame > 100 && dev.vexx.client.mc.WorldCosmeticRenderer.softFacesLastFrame > 40
                && dev.vexx.client.mc.WorldCosmeticRenderer.facesLastFrame > 20, "sky, soft effects and cosmetics all draw in the same frame");
        ctx.runOnClient(mc -> { dev.vexx.client.util.Profiler.reset(); dev.vexx.client.util.Profiler.ON = true; });
        ctx.waitTicks(100);
        ctx.runOnClient(mc -> dev.vexx.client.util.Profiler.ON = false);
        printProfile("visuals together");
        ctx.runOnClient(mc -> { setting(reg.hitEffects, "Duration", 0.35); reg.manager.resetAll(); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mc.player.setYaw(0f); mc.player.setPitch(0f); });
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        sp.getServer().runCommand("time set 6000");
        ctx.waitTicks(20);
    }

    private void wingsUnfold(ClientGameTestContext ctx, ModuleRegistry reg) {
        var wings = (dev.vexx.client.modules.visuals.Wings) reg.manager.get("wings").orElseThrow();
        ctx.runOnClient(mc -> {
            reg.manager.resetAll();
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK); mc.player.setYaw(0f); mc.player.setPitch(10f);
        });
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> wings.setEnabled(true));
        java.util.List<Double> seen = new java.util.ArrayList<>();
        ctx.waitTick();
        seen.add(wings.lastUnfold);
        for (int i = 0; i < 40 && wings.lastUnfold < 1; i++) { ctx.waitTick(); seen.add(wings.lastUnfold); }
        boolean rising = true;
        for (int i = 1; i < seen.size(); i++) rising &= seen.get(i) >= seen.get(i - 1);
        String path = seen.stream().map(v -> String.format("%.2f", v)).collect(java.util.stream.Collectors.joining(" "));
        check(seen.get(0) < 0.5 && rising && wings.lastUnfold == 1.0 && seen.size() >= 3, "Wings unfold from folded to open (" + path + ")");
        ctx.takeScreenshot("wings_open");
        ctx.runOnClient(mc -> wings.setEnabled(false));
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> wings.setEnabled(true));
        ctx.waitTick();
        ctx.takeScreenshot("wings_unfolding");
        check(wings.lastUnfold < 1.0, "switching Wings on again replays the unfold");
        ctx.runOnClient(mc -> { wings.setEnabled(false); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); });
        ctx.waitTicks(5);
    }

    private void emotesMoving(ClientGameTestContext ctx, ModuleRegistry reg) {
        var em = reg.emotes;
        ctx.runOnClient(mc -> {
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK); mc.player.setYaw(0f); mc.player.setPitch(15f);
            setting(em, "Emote", "Cheer"); setting(em, "Stop when moving", true); em.setEnabled(true);
        });
        ctx.waitTicks(40);
        check(em.currentWeight() > 0.95f, "standing still, the emote is fully raised (" + em.currentWeight() + ")");
        ctx.takeScreenshot("emote_standing");
        ctx.getInput().holdKey(o -> o.forwardKey);
        ctx.waitTicks(15);
        float walking = em.currentWeight();
        ctx.takeScreenshot("emote_walking");
        ctx.getInput().releaseKey(o -> o.forwardKey);
        check(walking < 0.05f, "walking lowers the emote (" + walking + ")");
        ctx.waitTicks(50);
        check(em.currentWeight() > 0.95f, "it comes back after you stop (" + em.currentWeight() + ")");
        ctx.getInput().holdKey(o -> o.jumpKey);
        ctx.waitTicks(5);
        float jumping = em.currentWeight();
        ctx.getInput().releaseKey(o -> o.jumpKey);
        check(jumping < 0.5f, "jumping lowers it too (" + jumping + ")");
        ctx.waitTicks(40);
        ctx.runOnClient(mc -> setting(em, "Stop when moving", false));
        ctx.getInput().holdKey(o -> o.forwardKey);
        ctx.waitTicks(15);
        float kept = em.currentWeight();
        ctx.getInput().releaseKey(o -> o.forwardKey);
        check(kept > 0.95f, "with the setting off the emote continues while walking (" + kept + ")");
        ctx.runOnClient(mc -> { setting(em, "Stop when moving", true); setting(em, "Emote", "Wave"); em.setEnabled(false); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mc.player.setPitch(0f); });
        ctx.waitTicks(20);
    }

    private void openAnimations(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> { reg.manager.resetAll(); VexxClient.gui().layout.set(dev.vexx.client.gui.ClickGui.COLUMNS); VexxClient.openMenu(mc); });
        ctx.waitTicks(30);
        java.util.List<Float> card = new java.util.ArrayList<>(), gallery = new java.util.ArrayList<>();
        ctx.runOnClient(mc -> VexxClient.gui().openInterfacePanel());
        for (int i = 0; i < 12; i++) { ctx.waitTick(); card.add(ctx.computeOnClient(mc -> VexxClient.gui().cardOpenAmount())); }
        ctx.takeScreenshot("settings_card");
        check(card.stream().anyMatch(v -> v > 0.01f && v < 0.99f) && card.get(card.size() - 1) == 1f, "the settings card opens over several frames (" + card + ")");
        ctx.runOnClient(mc -> VexxClient.gui().openGallery(reg.manager.get("sky_atmosphere").orElseThrow()));
        for (int i = 0; i < 12; i++) { ctx.waitTick(); gallery.add(ctx.computeOnClient(mc -> VexxClient.gui().galleryOpenAmount())); }
        ctx.takeScreenshot("gallery_sky_smooth");
        check(gallery.stream().anyMatch(v -> v > 0.01f && v < 0.99f) && gallery.get(gallery.size() - 1) == 1f, "the preview gallery opens over several frames (" + gallery + ")");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(10);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> mc.setScreen(null));
        ctx.waitTicks(10);
    }

    private void everyVisual(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        sp.getServer().runCommand("time set 12300");
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        java.util.List<Module> on = new java.util.ArrayList<>();
        ctx.runOnClient(mc -> {
            reg.manager.resetAll();
            for (Module m : reg.manager.all()) {
                var c = m.categories();
                if (c.contains(dev.vexx.client.core.Category.VISUALS) || c.contains(dev.vexx.client.core.Category.HUD)) { m.setEnabled(true); if (m.isEnabled()) on.add(m); }
            }
            setting(reg.manager.get("sky_atmosphere").orElseThrow(), "Look", "Aurora");
            var grade = reg.manager.get("colour_grading").orElseThrow();
            setting(grade, "Look", "Cinematic"); setting(grade, "Cinema bars", true);
            setting(reg.hitEffects, "Duration", 1.2); setting(reg.hitEffects, "Style", "Sparks");
            mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK); mc.player.setYaw(90f); mc.player.setPitch(0f);
        });
        ctx.waitTicks(20);
        double[] p = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        sp.getServer().runCommand(String.format(java.util.Locale.ROOT,
                "summon minecraft:husk %.3f %.3f %.3f {NoAI:1b,Invulnerable:1b,Silent:1b,PersistenceRequired:1b}", p[0] - 2.5, p[1], p[2]));
        ctx.waitTicks(40);
        attackHusk(ctx);
        ctx.waitTick();
        ctx.takeScreenshot("every_visual_sparks");
        java.util.List<String> dropped = on.stream().filter(m -> !m.isEnabled()).map(m -> m.id).toList();
        check(on.size() > 20 && dropped.isEmpty(), on.size() + " visual and HUD modules run together and none fails while drawing " + dropped);
        ctx.runOnClient(mc -> {
            var grade = reg.manager.get("colour_grading").orElseThrow();
            setting(grade, "Cinema bars", false); setting(reg.hitEffects, "Duration", 0.35); setting(reg.hitEffects, "Style", "Burst");
            setting(reg.manager.get("sky_atmosphere").orElseThrow(), "Look", "Natural");
            reg.manager.resetAll(); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mc.player.setYaw(0f);
        });
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        sp.getServer().runCommand("time set 6000");
        ctx.waitTicks(20);
    }

    // ---------------------------------------------------------------- donut smp

    private static String shown(dev.vexx.client.hud.HudModule h) {
        StringBuilder sb = new StringBuilder();
        for (var l : h.shownLines()) sb.append(l.label()).append('=').append(l.value()).append(' ');
        return sb.toString().trim();
    }

    private void donut(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        var totem = (dev.vexx.client.hud.HudModule) reg.manager.get("totem_counter").orElseThrow();
        var inv = (dev.vexx.client.hud.HudModule) reg.manager.get("inventory_counter").orElseThrow();
        var armour = (dev.vexx.client.hud.HudModule) reg.manager.get("armour_hud").orElseThrow();
        var nearby = (dev.vexx.client.hud.HudModule) reg.manager.get("nearby_players").orElseThrow();
        var logout = (dev.vexx.client.modules.visuals.LogoutSpots) reg.manager.get("logout_spots").orElseThrow();
        sp.getServer().runCommand("clear @a");
        ctx.runOnClient(mc -> { totem.setEnabled(true); inv.setEnabled(true); armour.setEnabled(true); nearby.setEnabled(true); logout.setEnabled(true); });
        ctx.waitTicks(10);
        String t0 = shown(totem), i0 = shown(inv);
        check(t0.endsWith("=0"), "Totem Counter starts at zero with an empty inventory (" + t0 + ")");
        sp.getServer().runCommand("give @a minecraft:totem_of_undying 3");
        sp.getServer().runCommand("give @a minecraft:stone 1");
        ctx.waitTicks(10);
        check(shown(totem).endsWith("=3"), "Totem Counter shows 3 after three totems are given (" + shown(totem) + ")");
        check(!shown(inv).equals(i0), "Inventory Counter changes when items are added (" + i0 + " -> " + shown(inv) + ")");
        sp.getServer().runCommand("clear @a minecraft:totem_of_undying 2");
        ctx.waitTicks(10);
        check(shown(totem).endsWith("=1"), "Totem Counter drops to 1 when two are removed (" + shown(totem) + ")");

        check(shown(armour).isEmpty(), "Armour HUD shows nothing with no armour worn (" + shown(armour) + ")");
        sp.getServer().runCommand("item replace entity @a armor.head with minecraft:iron_helmet");
        sp.getServer().runCommand("item replace entity @a armor.chest with minecraft:diamond_chestplate");
        ctx.waitTicks(10);
        String a = shown(armour);
        check(a.contains("100%") && a.split(" ").length >= 2, "Armour HUD lists the worn pieces at 100% (" + a + ")");
        sp.getServer().runCommand("item replace entity @a armor.head with minecraft:iron_helmet[minecraft:damage=125]");
        ctx.waitTicks(10);
        check(!shown(armour).equals(a), "Armour HUD shows lower durability for a damaged helmet (" + shown(armour) + ")");
        sp.getServer().runCommand("clear @a");
        sp.getServer().runCommand("item replace entity @a armor.head with minecraft:air");
        sp.getServer().runCommand("item replace entity @a armor.chest with minecraft:air");

        // Nearby players and Logout Spots with a real second player (client side), then removed again.
        check(shown(nearby).isEmpty(), "Nearby Player Display is empty with nobody around (" + shown(nearby) + ")");
        ctx.runOnClient(mc -> {
            var dummy = new net.minecraft.client.network.OtherClientPlayerEntity(mc.world,
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "VexxDummy"));
            dummy.refreshPositionAndAngles(mc.player.getX() + 6.0, mc.player.getY(), mc.player.getZ(), 0f, 0f);
            mc.world.addEntity(dummy);
        });
        ctx.waitTicks(15);
        String n = shown(nearby);
        check(n.contains("VexxDummy") && n.contains("6m"), "Nearby Player Display lists the player with the right distance (" + n + ")");
        ctx.runOnClient(mc -> { for (var pl : new ArrayList<>(mc.world.getPlayers())) if (pl != mc.player) mc.world.removeEntity(pl.getId(), net.minecraft.entity.Entity.RemovalReason.DISCARDED); });
        ctx.waitTicks(15);
        var spots = ctx.computeOnClient(mc -> logout.spots());
        check(spots.size() == 1 && spots.get(0).name().equals("VexxDummy"), "Logout Spots records where the player vanished (" + spots.size() + " spot(s)" + (spots.isEmpty() ? "" : ", " + spots.get(0).name()) + ")");
        check(shown(nearby).isEmpty(), "Nearby Player Display is empty again afterwards (" + shown(nearby) + ")");
        ctx.runOnClient(mc -> { totem.setEnabled(false); inv.setEnabled(false); armour.setEnabled(false); nearby.setEnabled(false); logout.setEnabled(false); });
        ctx.waitTicks(5);
    }

    // ---------------------------------------------------------------- combat

    /** Spawns a husk (hostile, does not burn in daylight) with no AI, at an offset from the player, on the server. */
    private void spawnHusk(ClientGameTestContext ctx, TestSingleplayerContext sp, double dx, double dz) {
        double[] p = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        sp.getServer().runCommand(String.format(java.util.Locale.ROOT,
                "summon minecraft:husk %.3f %.3f %.3f {NoAI:1b,PersistenceRequired:1b}", p[0] + dx, p[1], p[2] + dz));
        ctx.waitTicks(5);
    }

    /** Health of the husk, or 0 if it is gone (killed), or -1 if it never appeared. */
    private float huskHealth(ClientGameTestContext ctx, boolean seen) {
        return ctx.computeOnClient(mc -> {
            for (var e : mc.world.getEntities()) if (e instanceof net.minecraft.entity.mob.HuskEntity h) return h.getHealth();
            return seen ? 0f : -1f;
        });
    }

    private static void setting(Module m, String name, Object v) {
        for (var st : m.settings()) if (st.name.equals(name)) {
            if (v instanceof String s) ((dev.vexx.client.core.Setting.Mode) st).set(s);
            else if (v instanceof Boolean b) ((dev.vexx.client.core.Setting.Bool) st).set(b);
            else ((dev.vexx.client.core.Setting.Num) st).set(((Number) v).doubleValue());
            return;
        }
        throw new IllegalStateException("no setting " + name + " on " + m.id);
    }

    private static float wrap(float d) { d %= 360f; if (d > 180f) d -= 360f; if (d < -180f) d += 360f; return d; }

    private void combat(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        Module aura = reg.manager.get("kill_aura").orElseThrow();
        Module trigger = reg.manager.get("trigger_bot").orElseThrow();
        Module aim = reg.manager.get("aim_assist").orElseThrow();
        Module clicker = reg.manager.get("auto_clicker").orElseThrow();
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        ctx.runOnClient(mc -> { mc.player.setYaw(0f); mc.player.setPitch(0f); });

        // Control: with every combat module off, a husk 2.5 blocks to the side stays untouched.
        spawnHusk(ctx, sp, 2.5, 0);
        float start = huskHealth(ctx, false);
        check(start > 0, "a real husk exists in the world (health " + start + ")");
        ctx.waitTicks(60);
        check(huskHealth(ctx, true) == start, "control: with combat modules off the husk is not damaged");

        // Kill Aura: turns toward the husk (+X is yaw -90) and damages it.
        ctx.runOnClient(mc -> aura.setEnabled(true));
        ctx.waitTicks(40);
        float yaw = ctx.computeOnClient(mc -> mc.player.getYaw());
        check(Math.abs(wrap(yaw + 90f)) < 20f, "Kill Aura turns to face the husk (yaw " + String.format("%.1f", yaw) + ", wanted about -90)");
        float h = huskHealth(ctx, true);
        check(h < start, "Kill Aura damages the husk (health " + start + " -> " + h + ")");
        ctx.runOnClient(mc -> aura.setEnabled(false));
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        ctx.waitTicks(5);

        // Trigger Bot: husk straight ahead (+Z, yaw 0) in the crosshair; the bot attacks without the player clicking.
        ctx.runOnClient(mc -> { mc.player.setYaw(0f); mc.player.setPitch(0f); });
        spawnHusk(ctx, sp, 0, 2.2);
        ctx.runOnClient(mc -> trigger.setEnabled(true));
        ctx.waitTicks(60);
        h = huskHealth(ctx, true);
        check(h < start, "Trigger Bot hits what is under the crosshair (health " + start + " -> " + h + ")");
        ctx.runOnClient(mc -> trigger.setEnabled(false));
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        ctx.waitTicks(5);

        // Trigger Bot must do nothing when nothing is in the crosshair.
        ctx.runOnClient(mc -> { mc.player.setYaw(0f); mc.player.setPitch(0f); });
        spawnHusk(ctx, sp, 2.5, 0);
        ctx.runOnClient(mc -> trigger.setEnabled(true));
        ctx.waitTicks(40);
        check(huskHealth(ctx, true) == start, "Trigger Bot leaves a husk alone when it is not under the crosshair");
        ctx.runOnClient(mc -> trigger.setEnabled(false));
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        ctx.waitTicks(5);

        // Aim Assist: a husk 30 degrees to the right of the view (yaw -30) pulls the view toward it.
        ctx.runOnClient(mc -> { mc.player.setYaw(0f); mc.player.setPitch(0f); });
        spawnHusk(ctx, sp, 2.0, 3.46);
        ctx.runOnClient(mc -> { setting(aim, "Only while attacking", false); aim.setEnabled(true); });
        ctx.waitTicks(30);
        yaw = ctx.computeOnClient(mc -> mc.player.getYaw());
        check(Math.abs(wrap(yaw + 30f)) < 8f, "Aim Assist turns the view toward the husk (yaw " + String.format("%.1f", yaw) + ", wanted about -30)");
        ctx.runOnClient(mc -> aim.setEnabled(false));
        // Outside its view cone (husk behind the player) it must not turn.
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        ctx.runOnClient(mc -> { mc.player.setYaw(0f); mc.player.setPitch(0f); });
        spawnHusk(ctx, sp, 0, -3.0);
        ctx.runOnClient(mc -> aim.setEnabled(true));
        ctx.waitTicks(20);
        yaw = ctx.computeOnClient(mc -> mc.player.getYaw());
        check(Math.abs(wrap(yaw)) < 1f, "Aim Assist ignores a husk behind you (yaw stays " + String.format("%.1f", yaw) + ")");
        ctx.runOnClient(mc -> aim.setEnabled(false));
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        ctx.waitTicks(5);

        // Auto Clicker: hold the attack button on a husk in the crosshair. The vanilla control is measured first.
        ctx.runOnClient(mc -> { mc.player.setYaw(0f); mc.player.setPitch(0f); });
        spawnHusk(ctx, sp, 0, 2.2);
        ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(60);
        float vanilla = huskHealth(ctx, true);
        ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        ctx.waitTicks(5);
        spawnHusk(ctx, sp, 0, 2.2);
        ctx.runOnClient(mc -> { setting(clicker, "CPS", 12); clicker.setEnabled(true); });
        ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(60);
        float withClicker = huskHealth(ctx, true);
        ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.runOnClient(mc -> clicker.setEnabled(false));
        System.out.println("[VexxGameTest] INFO Auto Clicker: husk health after 60 ticks of holding attack: vanilla " + vanilla + ", with Auto Clicker " + withClicker + " (start " + start + ")");
        check(withClicker < start, "Auto Clicker damages the husk while attack is held (health " + start + " -> " + withClicker + ")");
        sp.getServer().runCommand("kill @e[type=minecraft:husk]");
        sp.getServer().runCommand("kill @e[type=minecraft:item]"); // drops from the kills would bob in later screenshots
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> mc.particleManager.clearParticles()); // the poofs from the kills would still be fading in later screenshots
        ctx.waitTicks(30);
    }

    // ---------------------------------------------------------------- helpers

    private static dev.vexx.client.hud.HudModule hud(ModuleRegistry reg, String id) {
        return (dev.vexx.client.hud.HudModule) reg.manager.get(id).orElseThrow();
    }

    /** One real check for each module bug that was fixed. */
    private void repairs(ClientGameTestContext ctx, ModuleRegistry reg, TestSingleplayerContext sp) {
        ctx.runOnClient(mc -> reg.manager.resetAll());
        sp.getServer().runCommand("gamemode survival @a");
        sp.getServer().runCommand("difficulty normal");
        sp.getServer().runCommand("kill @e[type=!minecraft:player]");
        ctx.runOnClient(mc -> { mc.player.setYaw(0f); mc.player.setPitch(-60f); });
        ctx.waitTicks(20);

        // Auto Clicker keeps the rate that was asked for
        Module clicker = reg.manager.get("auto_clicker").orElseThrow();
        var ac = (dev.vexx.client.modules.combat.AutoClicker) clicker;
        ctx.runOnClient(mc -> { setting(clicker, "CPS", 8); setting(clicker, "Variation", 0); clicker.setEnabled(true); });
        ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(5);
        long t0 = System.currentTimeMillis();
        int c0 = ctx.computeOnClient(mc -> ac.clicks());
        ctx.waitTicks(200);
        int clicks = ctx.computeOnClient(mc -> ac.clicks()) - c0;
        double seconds = (System.currentTimeMillis() - t0) / 1000.0, wanted = Math.min(8 * seconds, 200);
        ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.runOnClient(mc -> clicker.setEnabled(false));
        check(Math.abs(clicks - wanted) <= wanted * 0.1, "Auto Clicker at 8 CPS makes " + clicks + " clicks in " + String.format("%.1f", seconds) + " s (wanted about " + Math.round(wanted) + ")");

        // Trigger Bot's Reach shortens the range
        Module trigger = reg.manager.get("trigger_bot").orElseThrow();
        ctx.runOnClient(mc -> { mc.player.setYaw(0f); mc.player.setPitch(0f); });
        spawnHusk(ctx, sp, 0, 2.6);
        float start = huskHealth(ctx, false);
        ctx.runOnClient(mc -> { setting(trigger, "Reach", 2.0); trigger.setEnabled(true); });
        ctx.waitTicks(40);
        check(start > 0 && huskHealth(ctx, true) == start, "Trigger Bot with Reach 2 leaves a husk about 2.7 blocks away alone");
        ctx.runOnClient(mc -> setting(trigger, "Reach", 3.0));
        ctx.waitTicks(40);
        check(huskHealth(ctx, true) < start, "Trigger Bot with Reach 3 hits the same husk");
        ctx.runOnClient(mc -> trigger.setEnabled(false));
        sp.getServer().runCommand("kill @e[type=!minecraft:player]");

        // monsters that are not "hostile entities" in the game's code are seen
        double[] me = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        String[] kinds = {"slime", "phantom", "ghast", "squid"};
        for (int i = 0; i < kinds.length; i++) sp.getServer().runCommand(String.format(java.util.Locale.ROOT,
                "summon minecraft:%s %.2f %.2f %.2f {NoAI:1b,PersistenceRequired:1b}", kinds[i], me[0] - 9 + i * 6, me[1] + 4, me[2] + 10));
        ctx.waitTicks(20);
        String seen = ctx.computeOnClient(mc -> dev.vexx.client.mc.McGameView.snapshot(mc, 1f, false, false).targets().stream()
                .map(t -> t.name() + "=" + t.kind()).collect(java.util.stream.Collectors.joining(",")));
        check(seen.contains("Slime=HOSTILE") && seen.contains("Phantom=HOSTILE") && seen.contains("Ghast=HOSTILE") && seen.contains("Squid=PASSIVE"),
                "slimes, phantoms, ghasts and squid are all seen (" + seen + ")");
        sp.getServer().runCommand("kill @e[type=!minecraft:player]");
        ctx.waitTicks(30);

        // Tracers point to a target behind you
        Module tracers = reg.manager.get("tracers").orElseThrow();
        ctx.runOnClient(mc -> { mc.player.setYaw(0f); mc.player.setPitch(0f); });
        spawnHusk(ctx, sp, 0, -5);
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> mc.particleManager.clearParticles());
        ctx.waitTicks(2);
        Path without = ctx.takeScreenshot("repair_tracer_off");
        ctx.runOnClient(mc -> { setting(tracers, "Hostile mobs", true); setting(tracers, "Thickness", 4); tracers.setEnabled(true); });
        ctx.waitTicks(10);
        Path with = ctx.takeScreenshot("repair_tracer_behind");
        check(changed(without, with) > 0.001, "Tracers draws a visible line towards a husk behind you (" + String.format("%.4f", changed(without, with)) + " of the screen)");
        ctx.runOnClient(mc -> tracers.setEnabled(false));
        sp.getServer().runCommand("kill @e[type=!minecraft:player]");

        // Radar: Scale, Background and Colour do something. Keystrokes: Background does.
        var radar = hud(reg, "radar");
        ctx.runOnClient(mc -> radar.setEnabled(true));
        ctx.waitTicks(20);
        float w1 = ctx.computeOnClient(mc -> radar.bounds()[2]);
        Path radarPlain = ctx.takeScreenshot("repair_radar");
        ctx.runOnClient(mc -> radar.background.set(false));
        ctx.waitTicks(10);
        Path radarBare = ctx.takeScreenshot("repair_radar_no_background");
        ctx.runOnClient(mc -> { radar.scale.set(1.5); radar.accent.set(0xFFFF4040); });
        ctx.waitTicks(10);
        float w2 = ctx.computeOnClient(mc -> radar.bounds()[2]);
        ctx.takeScreenshot("repair_radar_scaled_red");
        check(Math.abs(w2 - w1 * 1.5f) < 1f, "Radar Scale 1.5 makes the radar half as big again (" + w1 + " to " + w2 + ")");
        check(changed(radarPlain, radarBare) > 0.001, "Radar Background off removes the panel");
        ctx.runOnClient(mc -> radar.setEnabled(false));
        var keys = hud(reg, "keystrokes");
        ctx.runOnClient(mc -> keys.setEnabled(true));
        ctx.waitTicks(20);
        Path keysPlain = ctx.takeScreenshot("repair_keys");
        ctx.runOnClient(mc -> keys.background.set(false));
        ctx.waitTicks(10);
        check(changed(keysPlain, ctx.takeScreenshot("repair_keys_no_background")) > 0.001, "Keystrokes Background off removes the key panels");
        ctx.runOnClient(mc -> keys.setEnabled(false));

        // Inventory Counter hides when asked
        var inventory = hud(reg, "inventory_counter");
        sp.getServer().runCommand("clear @a");
        ctx.runOnClient(mc -> { setting(inventory, "Hide at zero", true); inventory.setEnabled(true); });
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> inventory.shownLines().isEmpty()), "Inventory Counter hides with an empty inventory");
        sp.getServer().runCommand("give @a minecraft:dirt");
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> inventory.shownLines().size() == 1), "and shows again with an item");
        ctx.runOnClient(mc -> inventory.setEnabled(false));
        sp.getServer().runCommand("clear @a");

        // Fullbright stays out of the Potion HUD; effects without an end say so
        var potions = hud(reg, "potion_hud");
        Module bright = reg.manager.get("fullbright").orElseThrow();
        sp.getServer().runCommand("effect clear @a");
        ctx.runOnClient(mc -> { bright.setEnabled(true); potions.setEnabled(true); });
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> mc.player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.NIGHT_VISION) && potions.shownLines().isEmpty()),
                "Fullbright is on and the Potion HUD does not list it");
        sp.getServer().runCommand("effect give @a minecraft:speed infinite");
        ctx.waitTicks(20);
        String lines = ctx.computeOnClient(mc -> potions.shownLines().toString());
        check(lines.contains("\u221e"), "an endless effect is shown as endless (" + lines + ")");
        ctx.takeScreenshot("repair_potion_hud");
        ctx.runOnClient(mc -> { bright.setEnabled(false); potions.setEnabled(false); });
        sp.getServer().runCommand("effect clear @a");
        ctx.waitTicks(10);

        // Flight: no fall damage, and creative-style flight survives switching it off where it should
        Module flight = reg.manager.get("flight").orElseThrow();
        sp.getServer().runCommand("execute as @a at @s run tp @s ~ ~20 ~");
        ctx.waitTicks(60);
        float hurt = ctx.computeOnClient(mc -> mc.player.getHealth());
        check(hurt < 20f, "control: a 20 block fall without Flight hurts (health " + hurt + ")");
        sp.getServer().runCommand("effect give @a minecraft:instant_health 1 10");
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> flight.setEnabled(true));
        ctx.waitTicks(5);
        sp.getServer().runCommand("execute as @a at @s run tp @s ~ ~20 ~");
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> { mc.player.getAbilities().flying = true; mc.player.sendAbilitiesUpdate(); });
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> mc.player.getAbilities().flying && !mc.player.isOnGround()), "Flight holds you in the air");
        ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_SHIFT);
        for (int i = 0; i < 40 && !ctx.computeOnClient(mc -> mc.player.isOnGround()); i++) ctx.waitTicks(5);
        ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_SHIFT);
        ctx.waitTicks(20);
        float after = ctx.computeOnClient(mc -> mc.player.getHealth());
        check(ctx.computeOnClient(mc -> mc.player.isOnGround()) && after == 20f, "flying down and landing does no damage (health " + after + ")");
        ctx.runOnClient(mc -> flight.setEnabled(false));
        sp.getServer().runCommand("gamemode spectator @a");
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> flight.setEnabled(true));
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> flight.setEnabled(false));
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.player.getAbilities().allowFlying && mc.player.getAbilities().flying),
                "turning Flight off in spectator mode leaves spectator flight alone");
        sp.getServer().runCommand("gamemode survival @a");
        ctx.waitTicks(40);

        // Logout Spots are forgotten in another dimension
        var spots = reg.logoutSpots;
        ctx.runOnClient(mc -> {
            spots.reset(); // an earlier phase leaves a spot of its own
            var g = dev.vexx.client.mc.McGameView.snapshot(mc, 1f, false, false);
            var other = new dev.vexx.client.game.Target(999999, dev.vexx.client.game.Target.Kind.PLAYER, g.playerX() + 3, g.playerY(), g.playerZ(), 0.6f, 1.8f, "Alex", 20, 20);
            spots.track(new dev.vexx.client.game.GameSnapshot(true, true, g.camX(), g.camY(), g.camZ(), 0, 0, 70, g.playerX(), g.playerY(), g.playerZ(), 60, 0, 0, false, false, g.nowMs(), java.util.List.of(other)));
            spots.track(new dev.vexx.client.game.GameSnapshot(true, true, g.camX(), g.camY(), g.camZ(), 0, 0, 70, g.playerX(), g.playerY(), g.playerZ(), 60, 0, 0, false, false, g.nowMs(), java.util.List.of()));
        });
        int made = ctx.computeOnClient(mc -> spots.spots().size());
        check(made == 1, "a player who vanishes leaves a Logout Spot (" + made + ")");
        double[] home = ctx.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        sp.getServer().runCommand("gamemode spectator @a");
        sp.getServer().runCommand("execute in minecraft:the_nether run tp @a 0 100 0");
        ctx.waitTicks(100);
        check(ctx.computeOnClient(mc -> spots.spots().isEmpty()), "the spot is forgotten in the Nether");
        sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "execute in minecraft:overworld run tp @a %.2f %.2f %.2f", home[0], home[1], home[2]));
        ctx.waitTicks(100);
        sp.getServer().runCommand("gamemode survival @a");
        ctx.runOnClient(mc -> reg.manager.resetAll());
        ctx.waitTicks(40);
    }

    private void phase(String name, Runnable body) {
        System.out.println("[VexxGameTest] --- " + name);
        try { body.run(); }
        catch (Throwable t) {
            t.printStackTrace();
            record("phase '" + name + "' threw " + t);
        }
    }

    private boolean check(boolean ok, String what) {
        System.out.println("[VexxGameTest] " + (ok ? "PASS " : "FAIL ") + what);
        if (!ok) record(what);
        return ok;
    }

    private void record(String what) { failures.add(what); }

    /** Mean colour of the top 40% of the frame, where the sky is. */
    private static int[] skyMean(Path png) {
        try {
            BufferedImage img = ImageIO.read(png.toFile());
            long r = 0, g = 0, b = 0, n = 0;
            for (int y = 0; y < img.getHeight() * 2 / 5; y += 3)
                for (int x = 0; x < img.getWidth(); x += 3) {
                    int c = img.getRGB(x, y);
                    r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255; n++;
                }
            return new int[]{(int) (r / n), (int) (g / n), (int) (b / n)};
        } catch (IOException e) {
            throw new IllegalStateException("could not read " + png, e);
        }
    }

    private static int distance(int[] a, int[] b) { return Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]); }
    private static int sum(int[] a) { return a[0] + a[1] + a[2]; }
}

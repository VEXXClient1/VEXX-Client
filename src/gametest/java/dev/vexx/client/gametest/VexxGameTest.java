package dev.vexx.client.gametest;

import dev.vexx.client.core.HookStatus;
import dev.vexx.client.core.Module;
import dev.vexx.client.mc.VexxClient;
import dev.vexx.client.mc.VexxScreen;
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
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            ModuleRegistry reg = VexxClient.registry();
            if (!check(reg != null, "the Vexx registry exists once the game is running")) return;
            phase("boot", () -> boot(ctx, reg));
            phase("mixins", () -> mixins(ctx));
            phase("gui", () -> gui(ctx));
            phase("sky", () -> sky(ctx, reg));
            phase("angle probe", () -> angleProbe(ctx, sp));
            phase("time", () -> time(ctx, reg));
            phase("custom models", () -> customModels(ctx, reg));
            phase("menu mouse and search", () -> menuMouse(ctx, reg));
            phase("categories and layouts", () -> categories(ctx, reg));
            phase("resolutions", () -> resolutions(ctx));
            phase("hud editor", () -> hudEditor(ctx, reg));
            phase("config", () -> config(ctx, reg));
            phase("modules", () -> modules(ctx, reg));
            phase("all modules at once", () -> allAtOnce(ctx, reg));
        }
        System.out.println("[VexxGameTest] SUMMARY " + (failures.isEmpty() ? "all checks passed" : failures.size() + " check(s) failed"));
        for (String f : failures) System.out.println("[VexxGameTest] FAILED: " + f);
        if (!failures.isEmpty()) throw new AssertionError(failures.size() + " VexxGameTest check(s) failed: " + failures);
    }

    // ---------------------------------------------------------------- phases

    private void boot(ClientGameTestContext ctx, ModuleRegistry reg) {
        check(reg.manager.all().size() == 42, "all 42 modules are registered (found " + reg.manager.all().size() + ")");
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

    private void hudEditor(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> {
            for (Module m : reg.manager.all()) if (m.categories().contains(dev.vexx.client.core.Category.HUD)) m.setEnabled(true);
            mc.setScreen(new dev.vexx.client.mc.HudEditorScreen(reg));
        });
        ctx.waitTicks(30);
        ctx.takeScreenshot("hud_editor");
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof dev.vexx.client.mc.HudEditorScreen), "the HUD editor opens");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.currentScreen == null), "Escape closes the HUD editor");
        ctx.takeScreenshot("hud_on");
        ctx.runOnClient(mc -> { for (Module m : reg.manager.all()) if (m.categories().contains(dev.vexx.client.core.Category.HUD)) m.setEnabled(false); });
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
                check(d > 20, n[i] + " and " + n[j] + " look different in-game (distance " + d + ")");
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

    /** Reads the game's own sun/moon/star angles at known times, with Time Changer off, so the real unit is on record. */
    private void angleProbe(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        ctx.runOnClient(mc -> { VexxClient.registry().timeChanger.setEnabled(false); VexxClient.registry().skies.setEnabled(false); });
        for (int t : new int[]{0, 1000, 3000, 6000, 9000, 12000, 13000, 14000, 18000, 22000, 23000}) {
            sp.getServer().runCommand("time set " + t);
            ctx.waitTicks(6);
            float[] a = ctx.computeOnClient(mc -> { var d = VexxClient.sky(); return new float[] {d.rawTick, d.rawSun, d.rawMoon, d.rawStar}; });
            System.out.println("[VexxGameTest] info: ANGLES time=" + t + " world=" + (long) a[0] + " sun=" + a[1] + " moon=" + a[2] + " star=" + a[3]);
        }
    }

    private void time(ClientGameTestContext ctx, ModuleRegistry reg) {
        ctx.runOnClient(mc -> { reg.timeChanger.time.set(6000.0); reg.timeChanger.setEnabled(true); });
        ctx.waitTicks(30);
        int[] noon = skyMean(ctx.takeScreenshot("time_noon"));
        ctx.runOnClient(mc -> reg.timeChanger.time.set(18000.0));
        ctx.waitTicks(30);
        int[] midnight = skyMean(ctx.takeScreenshot("time_midnight"));
        check(sum(noon) > sum(midnight) + 60, "Time Changer: sky at 6000 is brighter than at 18000 (" + sum(noon) + " vs " + sum(midnight) + ")");
        var sky = VexxClient.sky();
        System.out.println("[VexxGameTest] info: sun/moon angle calibrated = " + (sky != null && sky.anglesCalibrated()));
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

    // ---------------------------------------------------------------- helpers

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

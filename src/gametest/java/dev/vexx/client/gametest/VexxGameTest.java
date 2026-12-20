package dev.vexx.client.gametest;

import dev.vexx.client.core.HookStatus;
import dev.vexx.client.mc.VexxClient;
import dev.vexx.client.mc.VexxScreen;
import dev.vexx.client.modules.ModuleRegistry;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Runs the real game (headless in CI), makes a singleplayer world and checks, from screenshots of the actual render,
 * that the Vexx hooks work: the sky hook runs, every Sky Mod preset changes the sky, and Time Changer changes it too.
 * Any failed assertion fails the CI job. Screenshots are uploaded so they can be looked at afterwards.
 */
public class VexxGameTest implements FabricClientGameTest {
    private static final String[] PRESETS = {"Sunset", "Aurora", "Nebula", "Lightning"};

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            ModuleRegistry reg = VexxClient.registry();
            check(reg != null, "the Vexx client registry exists once the game is running");

            // Look up at the sky so most of the frame is sky.
            ctx.runOnClient(mc -> { mc.player.setPitch(-40f); mc.player.setYaw(0f); });
            ctx.waitTicks(20);
            check(HookStatus.GLOBAL.state(HookStatus.SKY) == HookStatus.State.OK,
                    "the sky hook ran (SkyRenderingMixin was applied and called by the game)");

            // Baseline: no Vexx sky change at all.
            ctx.runOnClient(mc -> { reg.skies.setEnabled(false); reg.timeChanger.setEnabled(false); });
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
                ctx.waitTicks(200); // the colours fade in over a few seconds
                int[] m = skyMean(ctx.takeScreenshot("sky_" + preset.toLowerCase()));
                seen.put(preset, m);
                check(distance(m, base) > 25, "sky preset " + preset + " visibly changes the in-game sky (distance " + distance(m, base) + ")");
            }
            String[] names = seen.keySet().toArray(new String[0]);
            for (int i = 0; i < names.length; i++) {
                for (int j = i + 1; j < names.length; j++) {
                    int d = distance(seen.get(names[i]), seen.get(names[j]));
                    check(d > 20, names[i] + " and " + names[j] + " look different in-game (distance " + d + ")");
                }
            }
            ctx.runOnClient(mc -> reg.skies.setEnabled(false));

            // Time Changer: noon must be much brighter than midnight in the rendered sky.
            ctx.runOnClient(mc -> { reg.timeChanger.time.set(6000.0); reg.timeChanger.setEnabled(true); });
            ctx.waitTicks(20);
            int[] noon = skyMean(ctx.takeScreenshot("time_noon"));
            ctx.runOnClient(mc -> reg.timeChanger.time.set(18000.0));
            ctx.waitTicks(20);
            int[] midnight = skyMean(ctx.takeScreenshot("time_midnight"));
            check(sum(noon) > sum(midnight) + 60, "Time Changer: the sky at 6000 is brighter than at 18000 (" + sum(noon) + " vs " + sum(midnight) + ")");
            ctx.runOnClient(mc -> reg.timeChanger.setEnabled(false));

            // The menu, in the real game.
            ctx.runOnClient(mc -> { VexxClient.gui().setOpen(true); mc.setScreen(new VexxScreen(VexxClient.gui())); });
            ctx.waitTicks(40);
            ctx.takeScreenshot("vexx_menu");
            ctx.runOnClient(mc -> mc.setScreen(null));
        }
    }

    private static void check(boolean ok, String what) {
        System.out.println("[VexxGameTest] " + (ok ? "PASS " : "FAIL ") + what);
        if (!ok) throw new AssertionError(what);
    }

    /** Mean colour of the top 40% of the frame, where the sky is. */
    private static int[] skyMean(Path png) {
        try {
            BufferedImage img = ImageIO.read(png.toFile());
            long r = 0, g = 0, b = 0, n = 0;
            for (int y = 0; y < img.getHeight() * 2 / 5; y += 3) {
                for (int x = 0; x < img.getWidth(); x += 3) {
                    int c = img.getRGB(x, y);
                    r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255; n++;
                }
            }
            return new int[]{(int) (r / n), (int) (g / n), (int) (b / n)};
        } catch (IOException e) {
            throw new IllegalStateException("could not read " + png, e);
        }
    }

    private static int distance(int[] a, int[] b) { return Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]); }
    private static int sum(int[] a) { return a[0] + a[1] + a[2]; }
}

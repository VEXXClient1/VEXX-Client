package dev.vexx.client.mixin;

// NOT COMPILED here. Names and descriptors were checked against the Yarn 1.21.11 mappings (tools/yarn_check.py, tools/mixin_check.py).

import dev.vexx.client.mc.McRenderer;
import dev.vexx.client.mc.VexxClient;
import dev.vexx.client.modules.hud.Watermark;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the Vexx loading screen over Minecraft's own while resources load. */
@Mixin(SplashOverlay.class)
public abstract class SplashOverlayMixin {
    @Shadow private float progress;

    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("TAIL"), require = 0)
    private void vexx$drawLoading(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        float dt = Math.max(0.001f, Math.min(0.1f, delta / 20f));
        VexxClient.loading().render(new McRenderer(context), context.getScaledWindowWidth(), context.getScaledWindowHeight(),
                progress, dt, "v" + dev.vexx.client.mc.VexxClient.build() + "  |  Minecraft 1.21.11");
    }
}

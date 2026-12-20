package dev.vexx.client.mixin;

// NOT COMPILED here. Names and descriptors were checked against the Yarn 1.21.11 mappings (tools/yarn_check.py, tools/mixin_check.py).

import dev.vexx.client.core.HookStatus;
import dev.vexx.client.mc.VexxClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Crosshair: hides the vanilla crosshair while the custom one is on. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    @Inject(method = "renderCrosshair(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void vexx$crosshair(DrawContext context, RenderTickCounter counter, CallbackInfo ci) {
        HookStatus.GLOBAL.hit(HookStatus.CROSSHAIR);
        if (VexxClient.hidesVanillaCrosshair()) ci.cancel();
    }
}

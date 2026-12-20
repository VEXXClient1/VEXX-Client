package dev.vexx.client.mixin;

// NOT COMPILED here. Names and descriptors were checked against the Yarn 1.21.11 mappings (tools/yarn_check.py, tools/mixin_check.py).

import dev.vexx.client.core.HookStatus;
import dev.vexx.client.mc.VexxClient;
import dev.vexx.client.modules.camera.FovController;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom and Custom FOV: adjusts the field of view the game renders with. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "getFov(Lnet/minecraft/client/render/Camera;FZ)F", at = @At("RETURN"), cancellable = true, require = 0)
    private void vexx$fov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        HookStatus.GLOBAL.hit(HookStatus.FOV);
        FovController fov = VexxClient.fov();
        if (fov != null) cir.setReturnValue(fov.apply(cir.getReturnValueF(), System.nanoTime()));
    }
}

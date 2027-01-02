package dev.vexx.client.mixin;

import dev.vexx.client.mc.VexxClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CPS Counter: hears every mouse press. It only listens and never changes what the game does with the click. */
@Mixin(Mouse.class)
public abstract class MouseMixin {
    @Inject(method = "onMouseButton(JLnet/minecraft/client/input/MouseInput;I)V", at = @At("HEAD"), require = 0)
    private void vexx$press(long window, MouseInput input, int action, CallbackInfo ci) {
        if (action == 1) VexxClient.mousePressed(input.button()); // 1 = GLFW_PRESS
    }
}

package dev.vexx.client.mixin;

import dev.vexx.client.mc.VexxClient;
import dev.vexx.client.visual.SkyDirector;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Sky Mod: the cloud colour. In 1.21.11 the cloud colour reaches the renderer as an int argument of renderClouds. */
@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
    @ModifyVariable(method = "renderClouds(Lnet/minecraft/client/render/FrameGraphBuilder;Lnet/minecraft/client/option/CloudRenderMode;Lnet/minecraft/util/math/Vec3d;JFIF)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private int vexx$cloudColour(int cloudColor) {
        SkyDirector sky = VexxClient.sky();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (sky != null) sky.cloudEntered++;
        var reg = VexxClient.registry();
        if (reg != null && reg.atmosphere.isEnabled() && reg.atmosphere.clouds.get() && reg.atmosphere.hideBlockClouds.get()
                && mc.world != null && VexxClient.isOverworld(mc.world)) {
            return cloudColor & 0x00FFFFFF; // fully clear: the detailed clouds take their place
        }
        if (sky == null || !sky.active() || mc.world == null || !VexxClient.isOverworld(mc.world)) return cloudColor;
        int out = sky.cloud(cloudColor, mc.world.getTimeOfDay(), System.nanoTime());
        sky.cloudIn = cloudColor; sky.cloudOut = out; sky.cloudCalls++;
        return out;
    }
}

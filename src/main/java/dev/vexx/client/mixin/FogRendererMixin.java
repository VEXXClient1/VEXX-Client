package dev.vexx.client.mixin;

import dev.vexx.client.mc.VexxClient;
import dev.vexx.client.visual.SkyDirector;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sky Mod: the horizon. The colour of the sky near the horizon is the fog colour, so it is changed here, but only
 * for ordinary air in the overworld. Under water, in lava, with blindness and so on the game's own fog is kept.
 * New vectors are returned instead of editing the game's, so nothing can build up from frame to frame.
 */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    /** Set at the start of each fog update: may the custom horizon be used for this frame's fog? */
    private static boolean vexx$useCustom;
    /** How much earlier the distance fog starts this frame (Atmosphere's haze), 0 to 0.6. */
    private static float vexx$haze;

    @Inject(method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
            at = @At("HEAD"), require = 0)
    private void vexx$begin(Camera camera, int viewDistance, RenderTickCounter counter, float skyDarkness, ClientWorld world, CallbackInfoReturnable<Vector4f> cir) {
        SkyDirector sky = VexxClient.sky();
        vexx$useCustom = sky != null && sky.active() && VexxClient.isOverworld(world)
                && vexx$isAir(camera);
        var reg = VexxClient.registry();
        vexx$haze = reg != null && reg.atmosphere.isEnabled() && VexxClient.isOverworld(world) && vexx$isAir(camera)
                ? reg.atmosphere.haze.getFloat() / 100f : 0f;
        if (sky != null) {
            sky.fogBeginCalls++;
            sky.fogUsedCustom = vexx$useCustom;
            Enum<?> st = camera.getSubmersionType();
            sky.fogDiag = "active=" + sky.active() + " overworld=" + VexxClient.isOverworld(world) + " submersion=" + st.name() + "/" + st.ordinal();
        }
    }

    @Inject(method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void vexx$clearColour(Camera camera, int viewDistance, RenderTickCounter counter, float skyDarkness, ClientWorld world, CallbackInfoReturnable<Vector4f> cir) {
        if (vexx$useCustom && cir.getReturnValue() != null) cir.setReturnValue(vexx$tint(cir.getReturnValue(), world));
    }

    /** The fog uniform buffer is written from this colour, which is what the sky's horizon is shaded with. */
    @ModifyVariable(method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V", at = @At("HEAD"), argsOnly = true, require = 0)
    private Vector4f vexx$bufferColour(Vector4f fogColor) {
        if (!vexx$useCustom || fogColor == null) return fogColor;
        ClientWorld world = net.minecraft.client.MinecraftClient.getInstance().world;
        return world == null ? fogColor : vexx$tint(fogColor, world);
    }

    /** The third distance in the fog buffer is where render-distance fog begins; starting it earlier softens depth. */
    @ModifyVariable(method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V", at = @At("HEAD"), argsOnly = true, ordinal = 2, require = 0)
    private float vexx$softHaze(float renderDistanceStart) {
        return vexx$haze <= 0f ? renderDistanceStart : renderDistanceStart * (1f - vexx$haze);
    }

    /** Ordinary air. In 1.21.11 the open-air case reports the submersion type NONE (found by running the game); ATMOSPHERIC is accepted too. */
    private static boolean vexx$isAir(Camera camera) {
        Enum<?> t = camera.getSubmersionType();
        String n = t.name();
        return "NONE".equals(n) || "ATMOSPHERIC".equals(n);
    }

    private static Vector4f vexx$tint(Vector4f vanilla, ClientWorld world) {
        SkyDirector sky = VexxClient.sky();
        int argb = 0xFF000000
                | (Math.round(clamp(vanilla.x) * 255f) << 16) | (Math.round(clamp(vanilla.y) * 255f) << 8) | Math.round(clamp(vanilla.z) * 255f);
        long pt = dev.vexx.client.util.Profiler.begin();
        int out = sky.horizon(argb, world.getTimeOfDay(), System.nanoTime());
        dev.vexx.client.util.Profiler.end("hook: fog colour", pt);
        sky.fogIn = argb; sky.fogOut = out; sky.fogCalls++;
        return new Vector4f(((out >> 16) & 255) / 255f, ((out >> 8) & 255) / 255f, (out & 255) / 255f, vanilla.w);
    }

    private static float clamp(float v) { return v < 0f ? 0f : Math.min(v, 1f); }
}

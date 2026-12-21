package dev.vexx.client.mixin;

import dev.vexx.client.core.HookStatus;
import dev.vexx.client.mc.VexxClient;
import dev.vexx.client.visual.SkyDirector;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sky Mod and Time Changer. In 1.21.11 the sky is drawn from a SkyRenderState that the game fills each frame from its
 * environment attributes. This runs right after the game has filled it and rewrites the values the renderer will use.
 * It reads the game's own values first, so nothing here depends on the attribute classes.
 */
@Mixin(SkyRendering.class)
public abstract class SkyRenderingMixin {
    @Inject(method = "updateRenderState(Lnet/minecraft/client/world/ClientWorld;FLnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/state/SkyRenderState;)V",
            at = @At("TAIL"), require = 0)
    private void vexx$sky(ClientWorld world, float tickProgress, Camera camera, SkyRenderState state, CallbackInfo ci) {
        long pt = dev.vexx.client.util.Profiler.begin();
        try { vexx$skyInner(world, state); } finally { dev.vexx.client.util.Profiler.end("hook: sky colours and angles", pt); }
    }

    private void vexx$skyInner(ClientWorld world, SkyRenderState state) {
        HookStatus.GLOBAL.hit(HookStatus.SKY);
        HookStatus.GLOBAL.hit(HookStatus.TIME);
        SkyDirector sky = VexxClient.sky();
        if (sky == null || !VexxClient.isOverworld(world)) return;
        if (!((Object) state instanceof SkyRenderStateAccessor)) return; // accessor did not apply: leave the game's sky alone
        SkyRenderStateAccessor s = (SkyRenderStateAccessor) (Object) state;
        long real = world.getTimeOfDay();
        long now = System.nanoTime();
        // Learn the angle unit from the game's own values before they are overwritten.
        sky.observeAngles(real, s.vexx$getSunAngle(), s.vexx$getMoonAngle(), s.vexx$getStarAngle());
        if (!sky.active()) return;
        s.vexx$setSkyColor(sky.zenith(s.vexx$getSkyColor(), real, now));
        s.vexx$setSunriseColor(sky.sunriseSunset(s.vexx$getSunriseColor(), real, now));
        s.vexx$setStarBrightness(sky.starBrightness(s.vexx$getStarBrightness(), real));
        s.vexx$setSunAngle(sky.sunAngle(s.vexx$getSunAngle(), real));
        s.vexx$setMoonAngle(sky.moonAngle(s.vexx$getMoonAngle(), real));
        s.vexx$setStarAngle(sky.starAngle(s.vexx$getStarAngle(), real));
        sky.outZenith = s.vexx$getSkyColor();
        sky.outSun = s.vexx$getSunAngle(); sky.outMoon = s.vexx$getMoonAngle(); sky.outStar = s.vexx$getStarAngle();
    }
}

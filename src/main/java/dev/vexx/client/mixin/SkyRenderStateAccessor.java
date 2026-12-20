package dev.vexx.client.mixin;

import net.minecraft.client.render.state.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read and write access to the values the game's sky renderer draws from (field names checked against Yarn 1.21.11). */
@Mixin(SkyRenderState.class)
public interface SkyRenderStateAccessor {
    @Accessor("skyColor") int vexx$getSkyColor();
    @Mutable @Accessor("skyColor") void vexx$setSkyColor(int value);

    @Accessor("sunriseAndSunsetColor") int vexx$getSunriseColor();
    @Mutable @Accessor("sunriseAndSunsetColor") void vexx$setSunriseColor(int value);

    @Accessor("starBrightness") float vexx$getStarBrightness();
    @Mutable @Accessor("starBrightness") void vexx$setStarBrightness(float value);

    @Accessor("sunAngle") float vexx$getSunAngle();
    @Mutable @Accessor("sunAngle") void vexx$setSunAngle(float value);

    @Accessor("moonAngle") float vexx$getMoonAngle();
    @Mutable @Accessor("moonAngle") void vexx$setMoonAngle(float value);

    @Accessor("starAngle") float vexx$getStarAngle();
    @Mutable @Accessor("starAngle") void vexx$setStarAngle(float value);
}

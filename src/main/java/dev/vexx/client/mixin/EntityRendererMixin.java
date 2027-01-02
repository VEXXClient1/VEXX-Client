package dev.vexx.client.mixin;

import dev.vexx.client.mc.VexxClient;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Nametags: the game's own name tag is left off exactly those creatures VEXX is labelling, so each name shows once. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/render/entity/state/EntityRenderState;F)V",
            at = @At("TAIL"), require = 0)
    private void vexx$oneName(Entity entity, EntityRenderState state, float tickDelta, CallbackInfo ci) {
        if (state.displayName != null && VexxClient.labelsEntity(entity)) state.displayName = null;
    }
}

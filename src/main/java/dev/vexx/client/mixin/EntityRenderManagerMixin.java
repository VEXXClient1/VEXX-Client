package dev.vexx.client.mixin;

import dev.vexx.client.mc.VexxClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Custom Models: while the module is on (and allowed here), other players are not drawn by the game, because Vexx draws
 * a custom character in their place. Your own body is left alone, and so is everything outside the module's range.
 */
@Mixin(EntityRenderManager.class)
public abstract class EntityRenderManagerMixin {
    @Inject(method = "shouldRender(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/render/Frustum;DDD)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void vexx$replacePlayers(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof PlayerEntity)) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (entity == mc.player || mc.player == null) return;
        if (VexxClient.replacesVanillaPlayer(entity.distanceTo(mc.player))) cir.setReturnValue(false);
    }
}

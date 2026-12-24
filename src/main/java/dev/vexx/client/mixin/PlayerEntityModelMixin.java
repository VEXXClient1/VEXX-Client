package dev.vexx.client.mixin;

import dev.vexx.client.mc.VexxClient;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emotes: after the game poses the local player's model, ease the arms and head toward the emote. */
@Mixin(PlayerEntityModel.class)
public abstract class PlayerEntityModelMixin {
    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)V", at = @At("TAIL"), require = 0)
    private void vexx$emote(PlayerEntityRenderState state, CallbackInfo ci) {
        VexxClient.applyEmote((BipedEntityModel<?>) (Object) this, state);
    }
}

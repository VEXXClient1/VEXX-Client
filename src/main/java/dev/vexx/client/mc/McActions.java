package dev.vexx.client.mc;

// NOT COMPILED here. Names and descriptors were checked against the Yarn 1.21.11 mappings (tools/yarn_check.py, tools/mixin_check.py).

import dev.vexx.client.game.PlayerActions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.util.Hand;

/** The only bridge from modules to the game: every action goes through the game's normal player methods. */
public final class McActions implements PlayerActions {
    private final MinecraftClient mc;

    public McActions(MinecraftClient mc) { this.mc = mc; }

    @Override public void attack(int entityId) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null || mc.interactionManager == null) return;
        Entity e = mc.world.getEntityById(entityId);
        if (e != null) mc.interactionManager.attackEntity(p, e);
    }

    @Override public void swing() {
        if (mc.player != null) mc.player.swingHand(Hand.MAIN_HAND);
    }

    @Override public void setRotation(float yaw, float pitch) {
        if (mc.player == null) return;
        mc.player.setYaw(yaw);
        mc.player.setPitch(Math.max(-90f, Math.min(90f, pitch)));
    }

    @Override public void setSprinting(boolean sprinting) {
        if (mc.player != null) mc.player.setSprinting(sprinting);
    }

    @Override public void setStepHeight(float blocks) {
        if (mc.player == null) return;
        var attr = mc.player.getAttributeInstance(EntityAttributes.STEP_HEIGHT);
        if (attr != null) attr.setBaseValue(Float.isNaN(blocks) ? 0.6 : blocks);
    }

    @Override public void setFlightAllowed(boolean allowed, float speed) {
        if (mc.player == null) return;
        var abilities = mc.player.getAbilities();
        abilities.allowFlying = allowed;
        abilities.setFlySpeed(speed);
        if (!allowed) abilities.flying = false;
    }
}

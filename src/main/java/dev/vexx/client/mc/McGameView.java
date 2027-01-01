package dev.vexx.client.mc;

// NOT COMPILED here. Names and descriptors were checked against the Yarn 1.21.11 mappings (tools/yarn_check.py, tools/mixin_check.py).

import dev.vexx.client.game.EffectInfo;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.ItemInfo;
import dev.vexx.client.game.Keys;
import dev.vexx.client.game.PlayerState;
import dev.vexx.client.game.SnapshotNeeds;
import dev.vexx.client.game.Target;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/** Reads the game once per frame into an immutable {@link GameSnapshot}. */
public final class McGameView {
    private static final double MAX_DISTANCE = 256.0;

    private McGameView() {}

    /** A snapshot without the chunk and block scans (the tick runner and the HUD editor never need them). */
    public static GameSnapshot snapshot(MinecraftClient mc, float tickDelta, boolean leftDown, boolean rightDown) {
        return snapshot(mc, tickDelta, leftDown, rightDown, SnapshotNeeds.NONE);
    }

    public static GameSnapshot snapshot(MinecraftClient mc, float tickDelta, boolean leftDown, boolean rightDown, SnapshotNeeds needs) {
        long now = System.currentTimeMillis();
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null) return GameSnapshot.outOfWorld(now);

        Vec3d eye = player.getCameraPosVec(tickDelta);
        Vec3d feet = player.getLerpedPos(tickDelta);
        List<Target> targets = new ArrayList<>();
        for (Entity e : mc.world.getEntities()) {
            if (e == player || !e.isAlive() || e.squaredDistanceTo(player) > MAX_DISTANCE * MAX_DISTANCE) continue;
            Target.Kind kind;
            if (e instanceof PlayerEntity) kind = Target.Kind.PLAYER;
            else if (e instanceof Monster) kind = Target.Kind.HOSTILE;
            else if (e instanceof MobEntity) kind = Target.Kind.PASSIVE; // animals, villagers, fish, bats, golems
            else if (e instanceof ItemEntity) kind = Target.Kind.ITEM;
            else continue;
            Vec3d pos = e.getLerpedPos(tickDelta);
            float hp = e instanceof LivingEntity le ? le.getHealth() : -1f;
            float max = e instanceof LivingEntity le ? le.getMaxHealth() : -1f;
            String name = e instanceof ItemEntity item ? item.getStack().getName().getString() : e.getName().getString();
            targets.add(new Target(e.getId(), kind, pos.x, pos.y, pos.z, e.getWidth(), e.getHeight(), name, hp, max, e instanceof LivingEntity body ? body.getBodyYaw() : 0f));
        }

        // Expensive scans run only when a module that uses them is on and allowed here (see SnapshotNeeds).
        if (needs.storage()) targets.addAll(storageTargets(mc, player, needs.storageRange(), now));
        if (needs.holes()) targets.addAll(HoleScanner.holes(mc, player));

        int ping = -1;
        if (mc.getNetworkHandler() != null) {
            PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(player.getUuid());
            if (entry != null) ping = entry.getLatency();
        }

        return new GameSnapshot(true, mc.isInSingleplayer(),
                eye.x, eye.y, eye.z, player.getYaw(tickDelta), player.getPitch(tickDelta), mc.options.getFov().getValue(),
                feet.x, feet.y, feet.z, mc.getCurrentFps(), ping, mc.world.getTimeOfDay(),
                leftDown, rightDown, now, targets)
                .withPlayer(playerState(mc, player, targets).withSelf(
                        net.minecraft.util.math.MathHelper.lerpAngleDegrees(tickDelta, player.lastBodyYaw, player.bodyYaw), !mc.options.getPerspective().isFirstPerson()));
    }

    // Storage blocks barely change, so they are rescanned twice a second instead of every frame.
    private static List<Target> storageCache = List.of();
    private static long storageScanMs;
    private static int storageScanRange;

    private static List<Target> storageTargets(MinecraftClient mc, ClientPlayerEntity player, int range, long now) {
        if (now - storageScanMs < 500 && range <= storageScanRange) return storageCache;
        storageScanMs = now;
        storageScanRange = range;
        List<Target> out = new ArrayList<>();
        for (BlockEntity be : loadedBlockEntities(mc, player, range)) {
            Target.Kind kind;
            String name;
            if (be instanceof ChestBlockEntity) { kind = Target.Kind.CHEST; name = "Chest"; }
            else if (be instanceof BarrelBlockEntity) { kind = Target.Kind.STORAGE; name = "Barrel"; }
            else if (be instanceof ShulkerBoxBlockEntity) { kind = Target.Kind.STORAGE; name = "Shulker box"; }
            else if (be instanceof EnderChestBlockEntity) { kind = Target.Kind.STORAGE; name = "Ender chest"; }
            else if (be instanceof HopperBlockEntity) { kind = Target.Kind.STORAGE; name = "Hopper"; }
            else continue;
            BlockPos bp = be.getPos();
            out.add(new Target(-1, kind, bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5, 1f, 1f, name, -1f, -1f));
        }
        storageCache = out;
        return out;
    }

    /** Block entities in the chunks around the player (chests and similar). */
    private static List<BlockEntity> loadedBlockEntities(MinecraftClient mc, ClientPlayerEntity player, int range) {
        List<BlockEntity> out = new ArrayList<>();
        int cx = player.getBlockPos().getX() >> 4, cz = player.getBlockPos().getZ() >> 4, r = (range >> 4) + 1;
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                var chunk = mc.world.getChunkManager().getWorldChunk(x, z);
                if (chunk != null) out.addAll(chunk.getBlockEntities().values());
            }
        }
        return out;
    }

    private static int count(ClientPlayerEntity p, net.minecraft.item.Item item) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(item)) n += inv.getStack(i).getCount();
        return n;
    }

    private static ItemInfo armour(ClientPlayerEntity p, EquipmentSlot slot, String label) {
        ItemStack st = p.getEquippedStack(slot);
        if (st.isEmpty()) return null;
        return new ItemInfo(label, st.getName().getString(), st.getMaxDamage() - st.getDamage(), st.getMaxDamage());
    }

    private static PlayerState playerState(MinecraftClient mc, ClientPlayerEntity p, List<Target> targets) {
        List<ItemInfo> armour = new ArrayList<>();
        for (var pair : new Object[][]{{EquipmentSlot.HEAD, "Helmet"}, {EquipmentSlot.CHEST, "Chest"}, {EquipmentSlot.LEGS, "Legs"}, {EquipmentSlot.FEET, "Boots"}}) {
            ItemInfo i = armour(p, (EquipmentSlot) pair[0], (String) pair[1]);
            if (i != null) armour.add(i);
        }
        List<EffectInfo> effects = new ArrayList<>();
        for (StatusEffectInstance e : p.getStatusEffects()) {
            if (!e.shouldShowIcon()) continue; // hidden effects, such as the one Fullbright adds
            effects.add(new EffectInfo(e.getEffectType().value().getName().getString(), e.getAmplifier(), e.getDuration()));
        }
        Map<String, Integer> counts = new HashMap<>();
        counts.put("totem", count(p, Items.TOTEM_OF_UNDYING));
        counts.put("crystal", count(p, Items.END_CRYSTAL));
        counts.put("obsidian", count(p, Items.OBSIDIAN));
        counts.put("anchor", count(p, Items.RESPAWN_ANCHOR));
        int used = 0;
        for (int i = 0; i < 36; i++) if (!p.getInventory().getStack(i).isEmpty()) used++;
        counts.put("inventory_used", used);

        var o = mc.options;
        Keys keys = new Keys(o.forwardKey.isPressed(), o.backKey.isPressed(), o.leftKey.isPressed(), o.rightKey.isPressed(),
                o.jumpKey.isPressed(), o.sneakKey.isPressed(), o.sprintKey.isPressed(), o.attackKey.isPressed(), o.useKey.isPressed());

        Target look = null;
        if (mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.ENTITY) {
            int id = ((EntityHitResult) mc.crosshairTarget).getEntity().getId();
            for (Target t : targets) if (t.id() == id) { look = t; break; }
        }

        String world = mc.isInSingleplayer() ? "singleplayer"
                : mc.getCurrentServerEntry() != null ? mc.getCurrentServerEntry().address : "unknown";
        boolean permitted = VexxClient.permits() != null && VexxClient.permits().contains(world);
        return new PlayerState(armour, effects, counts, keys, look, p.isSneaking(), p.isCreative(),
                p.getHungerManager().getFoodLevel(), p.getHealth(), p.getMaxHealth(),
                p.getAttackCooldownProgress(0.5f), world, permitted);
    }
}

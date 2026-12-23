package dev.vexx.client.game;

import java.util.List;
import java.util.Map;

/**
 * Everything about the local player the modules need. counts holds item totals by key
 * ("totem", "crystal", "obsidian", "anchor") plus "inventory_used" (filled main-inventory slots).
 */
public record PlayerState(List<ItemInfo> armour, List<EffectInfo> effects, Map<String, Integer> counts, Keys keys,
                          Target crosshairTarget, boolean sneaking, boolean creative, int food,
                          float health, float maxHealth, float attackCooldown, String worldId, boolean permitted,
                          float bodyYaw, boolean thirdPerson) {

    /** The usual constructor: the body yaw and perspective default to "unknown" (0, first person). */
    public PlayerState(List<ItemInfo> armour, List<EffectInfo> effects, Map<String, Integer> counts, Keys keys,
                       Target crosshairTarget, boolean sneaking, boolean creative, int food,
                       float health, float maxHealth, float attackCooldown, String worldId, boolean permitted) {
        this(armour, effects, counts, keys, crosshairTarget, sneaking, creative, food, health, maxHealth, attackCooldown, worldId, permitted, 0f, false);
    }

    /** Where the player's body is turned, and whether the camera is outside the head (third person). */
    public PlayerState withSelf(float bodyYaw, boolean thirdPerson) {
        return new PlayerState(armour, effects, counts, keys, crosshairTarget, sneaking, creative, food, health, maxHealth, attackCooldown, worldId, permitted, bodyYaw, thirdPerson);
    }

    public static final PlayerState EMPTY = new PlayerState(List.of(), List.of(), Map.of(), Keys.NONE, null,
            false, false, 20, 20f, 20f, 1f, "", false, 0f, false);

    public int count(String key) { return counts.getOrDefault(key, 0); }
}

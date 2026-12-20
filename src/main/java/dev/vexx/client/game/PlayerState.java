package dev.vexx.client.game;

import java.util.List;
import java.util.Map;

/**
 * Everything about the local player the modules need. counts holds item totals by key
 * ("totem", "crystal", "obsidian", "anchor") plus "inventory_used" (filled main-inventory slots).
 */
public record PlayerState(List<ItemInfo> armour, List<EffectInfo> effects, Map<String, Integer> counts, Keys keys,
                          Target crosshairTarget, boolean sneaking, boolean creative, int food,
                          float health, float maxHealth, float attackCooldown, String worldId, boolean permitted) {

    public static final PlayerState EMPTY = new PlayerState(List.of(), List.of(), Map.of(), Keys.NONE, null,
            false, false, 20, 20f, 20f, 1f, "", false);

    public int count(String key) { return counts.getOrDefault(key, 0); }
}

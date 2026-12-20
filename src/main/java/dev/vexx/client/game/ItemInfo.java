package dev.vexx.client.game;

/** An equipped item. durability is what is left, maxDurability is 0 for items that do not wear out. */
public record ItemInfo(String slot, String name, int durability, int maxDurability) {
    public int percent() { return maxDurability <= 0 ? 100 : Math.round(durability * 100f / maxDurability); }
}

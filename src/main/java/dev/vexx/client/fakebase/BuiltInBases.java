package dev.vexx.client.fakebase;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The layouts that come with the client, so there is something to look at before you save your own. */
public final class BuiltInBases {
    private BuiltInBases() {}

    public static List<BaseLayout> all() { return List.of(house(), tower(), bunker()); }

    private static final class Build {
        private final Map<Long, BaseLayout.Block> cells = new LinkedHashMap<>();
        void put(int x, int y, int z, String state) {
            long key = ((long) x << 32) ^ ((long) y << 16) ^ z;
            if (state == null) cells.remove(key);
            else cells.put(key, new BaseLayout.Block(x, y, z, "minecraft:" + state));
        }
        /** The four walls of a box, corners in another material. */
        void walls(int w, int d, int y, String wall, String corner) {
            for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
                boolean ex = x == 0 || x == w - 1, ez = z == 0 || z == d - 1;
                if (ex || ez) put(x, y, z, ex && ez ? corner : wall);
            }
        }
        void floor(int w, int d, int y, String state) {
            for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) put(x, y, z, state);
        }
        BaseLayout done(String name) { return new BaseLayout(name, new ArrayList<>(cells.values())); }
    }

    static BaseLayout house() {
        Build b = new Build();
        b.floor(9, 7, 0, "spruce_planks");
        for (int y = 1; y <= 3; y++) b.walls(9, 7, y, "oak_planks", "oak_log");
        b.put(4, 1, 0, null); b.put(4, 2, 0, null); // doorway, front
        for (int x : new int[]{2, 6}) { b.put(x, 2, 0, "glass"); b.put(x, 2, 6, "glass"); }
        b.put(0, 2, 3, "glass"); b.put(8, 2, 3, "glass");
        for (int x = 0; x < 9; x++) for (int step = 0; step < 4; step++) {
            b.put(x, 4 + step, step, step == 3 ? "dark_oak_planks" : "dark_oak_stairs[facing=south]");
            b.put(x, 4 + step, 6 - step, step == 3 ? "dark_oak_planks" : "dark_oak_stairs[facing=north]");
        }
        b.put(1, 1, 5, "chest"); b.put(2, 1, 5, "crafting_table"); b.put(7, 1, 5, "furnace");
        return b.done("Starter house");
    }

    static BaseLayout tower() {
        Build b = new Build();
        b.floor(7, 7, 0, "cobblestone");
        for (int y = 1; y <= 9; y++) b.walls(7, 7, y, "stone_bricks", "cobblestone");
        b.put(3, 1, 0, null); b.put(3, 2, 0, null);
        for (int y : new int[]{4, 7}) { b.put(3, y, 0, "glass"); b.put(3, y, 6, "glass"); b.put(0, y, 3, "glass"); b.put(6, y, 3, "glass"); }
        b.floor(7, 7, 5, "oak_planks");
        b.floor(7, 7, 10, "stone_bricks");
        for (int i = 0; i < 7; i += 2) { b.put(i, 11, 0, "stone_brick_wall"); b.put(i, 11, 6, "stone_brick_wall"); b.put(0, 11, i, "stone_brick_wall"); b.put(6, 11, i, "stone_brick_wall"); }
        return b.done("Watchtower");
    }

    static BaseLayout bunker() {
        Build b = new Build();
        b.floor(11, 9, 0, "polished_deepslate");
        for (int y = 1; y <= 3; y++) b.walls(11, 9, y, "deepslate_bricks", "obsidian");
        b.put(5, 1, 0, "iron_door[half=lower]"); b.put(5, 2, 0, "iron_door[half=upper]");
        b.floor(11, 9, 4, "deepslate_tiles");
        for (int x = 2; x <= 8; x += 2) { b.put(x, 1, 7, "barrel"); b.put(x, 1, 1, x == 2 ? "enchanting_table" : "barrel"); }
        b.put(1, 1, 4, "anvil"); b.put(9, 1, 4, "ender_chest");
        return b.done("Bunker");
    }
}

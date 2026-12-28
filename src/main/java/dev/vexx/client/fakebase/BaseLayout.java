package dev.vexx.client.fakebase;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A saved structure: block states at whole-number positions, starting at 0,0,0. Plain data, never placed in a world. */
public final class BaseLayout {
    public static final int MAX_SIDE = 128, MAX_BLOCKS = 100_000;

    public record Block(int x, int y, int z, String state) {}

    public final String name;
    public final List<Block> blocks;
    public final int sizeX, sizeY, sizeZ;

    /** Positions are shifted so that the smallest one on each axis is zero. */
    public BaseLayout(String name, List<Block> in) {
        if (in.isEmpty()) throw new IllegalArgumentException("A layout needs at least one block");
        if (in.size() > MAX_BLOCKS) throw new IllegalArgumentException("Too many blocks (" + in.size() + ", at most " + MAX_BLOCKS + ")");
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        for (Block b : in) {
            x0 = Math.min(x0, b.x); y0 = Math.min(y0, b.y); z0 = Math.min(z0, b.z);
            x1 = Math.max(x1, b.x); y1 = Math.max(y1, b.y); z1 = Math.max(z1, b.z);
        }
        if ((long) x1 - x0 >= MAX_SIDE || (long) y1 - y0 >= MAX_SIDE || (long) z1 - z0 >= MAX_SIDE)
            throw new IllegalArgumentException("Larger than " + MAX_SIDE + " blocks on a side");
        this.name = name;
        List<Block> moved = new ArrayList<>(in.size());
        for (Block b : in) moved.add(new Block(b.x - x0, b.y - y0, b.z - z0, b.state));
        this.blocks = List.copyOf(moved);
        this.sizeX = x1 - x0 + 1;
        this.sizeY = y1 - y0 + 1;
        this.sizeZ = z1 - z0 + 1;
    }

    /**
     * A coarse copy for small pictures: blocks are grouped into cubes until no more than {@code most} remain.
     * Returns this layout if it is already small enough.
     */
    public BaseLayout thumbnail(int most) {
        if (blocks.size() <= most) return this;
        for (int f = 2; ; f++) {
            Map<Long, Map<String, Integer>> groups = new LinkedHashMap<>();
            for (Block b : blocks) {
                long key = ((long) (b.x / f) << 40) | ((long) (b.y / f) << 20) | (b.z / f);
                groups.computeIfAbsent(key, k -> new java.util.HashMap<>(4)).merge(b.state, 1, Integer::sum);
            }
            if (groups.size() > most) continue;
            List<Block> coarse = new ArrayList<>(groups.size());
            groups.forEach((key, states) -> {
                String common = states.entrySet().stream().max(Map.Entry.<String, Integer>comparingByValue()
                        .thenComparing(Map.Entry.comparingByKey())).orElseThrow().getKey();
                coarse.add(new Block((int) (key >> 40), (int) ((key >> 20) & 0xFFFFF), (int) (key & 0xFFFFF), common));
            });
            return new BaseLayout(name, coarse);
        }
    }

    public String toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("name", name);
        Map<String, Integer> palette = new LinkedHashMap<>();
        JsonArray cells = new JsonArray();
        for (Block b : blocks) {
            int p = palette.computeIfAbsent(b.state, k -> palette.size());
            cells.add(b.x); cells.add(b.y); cells.add(b.z); cells.add(p);
        }
        JsonArray names = new JsonArray();
        palette.keySet().forEach(names::add);
        o.add("palette", names);
        o.add("blocks", cells);
        return new Gson().toJson(o);
    }

    /** Throws on anything that is not a well-formed layout. */
    public static BaseLayout fromJson(String text) {
        JsonObject o = new Gson().fromJson(text, JsonObject.class);
        JsonArray palette = o.getAsJsonArray("palette"), cells = o.getAsJsonArray("blocks");
        if (cells.size() % 4 != 0 || cells.size() / 4 > MAX_BLOCKS) throw new IllegalArgumentException("bad block list");
        List<Block> blocks = new ArrayList<>(cells.size() / 4);
        for (int i = 0; i < cells.size(); i += 4) {
            blocks.add(new Block(cells.get(i).getAsInt(), cells.get(i + 1).getAsInt(), cells.get(i + 2).getAsInt(),
                    palette.get(cells.get(i + 3).getAsInt()).getAsString()));
        }
        return new BaseLayout(o.get("name").getAsString(), blocks);
    }
}

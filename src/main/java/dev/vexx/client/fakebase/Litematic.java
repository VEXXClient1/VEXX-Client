package dev.vexx.client.fakebase;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;

/**
 * Reads the block states of a Litematica schematic (.litematic: gzipped NBT). Only the regions' sizes, palettes and
 * packed block states are kept; entities and container contents are skipped.
 */
public final class Litematic {
    private Litematic() {}

    private static final int MAX_ARRAY = 4_000_000, MAX_VOLUME = 8_000_000, MAX_DEPTH = 64;
    private static final long MAX_BYTES = 64_000_000;

    public static BaseLayout read(String name, byte[] file) throws IOException {
        Map<?, ?> root;
        try (DataInputStream in = new DataInputStream(new Capped(new BufferedInputStream(new GZIPInputStream(new ByteArrayInputStream(file)))))) {
            if (in.readByte() != 10) throw new IOException("not an NBT compound");
            in.readUTF();
            root = (Map<?, ?>) value(in, (byte) 10, 0);
        }
        if (!(root.get("Regions") instanceof Map<?, ?> regions)) throw new IOException("no regions");
        Map<Long, BaseLayout.Block> cells = new HashMap<>();
        for (Object r : regions.values()) region((Map<?, ?>) r, cells);
        return new BaseLayout(name, new ArrayList<>(cells.values()));
    }

    private static void region(Map<?, ?> region, Map<Long, BaseLayout.Block> cells) throws IOException {
        if (!(region.get("Size") instanceof Map<?, ?> size) || !(region.get("Position") instanceof Map<?, ?> pos)
                || !(region.get("BlockStatePalette") instanceof List<?> palette) || !(region.get("BlockStates") instanceof long[] data))
            throw new IOException("incomplete region");
        int sx = number(size, "x"), sy = number(size, "y"), sz = number(size, "z");
        // a negative size means the region grows downwards from its position
        int x0 = number(pos, "x") + (sx < 0 ? sx + 1 : 0), y0 = number(pos, "y") + (sy < 0 ? sy + 1 : 0), z0 = number(pos, "z") + (sz < 0 ? sz + 1 : 0);
        sx = Math.abs(sx); sy = Math.abs(sy); sz = Math.abs(sz);
        long volume = (long) sx * sy * sz;
        if (volume > MAX_VOLUME) throw new IOException("region too large");
        String[] states = new String[palette.size()];
        for (int i = 0; i < states.length; i++) states[i] = state((Map<?, ?>) palette.get(i));
        int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, states.length - 1)));
        if ((volume * bits + 63) / 64 > data.length) throw new IOException("block data too short");
        long mask = (1L << bits) - 1;
        for (int i = 0; i < volume; i++) {
            long at = (long) i * bits;
            int word = (int) (at >>> 6), shift = (int) (at & 63);
            long v = data[word] >>> shift;
            if (shift + bits > 64) v |= data[word + 1] << (64 - shift);
            int id = (int) (v & mask);
            if (id >= states.length) throw new IOException("bad palette index");
            if (states[id] == null) continue;
            int x = x0 + i % sx, z = z0 + i / sx % sz, y = y0 + i / (sx * sz);
            long key = ((x & 0x1FFFFFL) << 42) | ((y & 0x1FFFFFL) << 21) | (z & 0x1FFFFFL);
            cells.put(key, new BaseLayout.Block(x, y, z, states[id]));
            if (cells.size() > BaseLayout.MAX_BLOCKS) throw new IOException("more than " + BaseLayout.MAX_BLOCKS + " blocks");
        }
    }

    private static int number(Map<?, ?> m, String key) throws IOException {
        if (m.get(key) instanceof Number n) return n.intValue();
        throw new IOException("missing " + key);
    }

    /** "minecraft:name[a=b,c=d]", or null for air. */
    private static String state(Map<?, ?> entry) throws IOException {
        if (!(entry.get("Name") instanceof String name)) throw new IOException("palette entry without a name");
        if (name.equals("minecraft:air") || name.equals("minecraft:cave_air") || name.equals("minecraft:void_air")
                || name.equals("minecraft:structure_void")) return null;
        if (name.equals("minecraft:chain")) name = "minecraft:iron_chain"; // renamed in 1.21.9
        if (!(entry.get("Properties") instanceof Map<?, ?> p) || p.isEmpty()) return name;
        TreeMap<String, String> sorted = new TreeMap<>();
        p.forEach((k, v) -> sorted.put(String.valueOf(k), String.valueOf(v)));
        StringBuilder out = new StringBuilder(name).append('[');
        sorted.forEach((k, v) -> out.append(k).append('=').append(v).append(','));
        out.setCharAt(out.length() - 1, ']');
        return out.toString();
    }

    private static Object value(DataInputStream in, byte type, int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException("nested too deeply");
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: in.skipNBytes(length(in)); return null;
            case 8: return in.readUTF();
            case 9: {
                byte of = in.readByte();
                int n = length(in);
                if (of == 0 && n > 0) throw new IOException("list of nothing");
                List<Object> list = new ArrayList<>();
                for (int i = 0; i < n; i++) list.add(value(in, of, depth + 1));
                return list;
            }
            case 10: {
                Map<String, Object> map = new HashMap<>();
                for (byte t = in.readByte(); t != 0; t = in.readByte()) {
                    String key = in.readUTF();
                    map.put(key, value(in, t, depth + 1));
                }
                return map;
            }
            case 11: in.skipNBytes(length(in) * 4L); return null;
            case 12: {
                long[] a = new long[length(in)];
                for (int i = 0; i < a.length; i++) a[i] = in.readLong();
                return a;
            }
            default: throw new IOException("unknown NBT type " + type);
        }
    }

    private static int length(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > MAX_ARRAY) throw new IOException("bad length " + n);
        return n;
    }

    /** Stops a small file from unpacking into something enormous. */
    private static final class Capped extends java.io.FilterInputStream {
        private long left = MAX_BYTES;

        Capped(java.io.InputStream in) { super(in); }

        @Override public int read() throws IOException { count(1); return super.read(); }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            count(Math.max(0, n));
            return n;
        }
        private void count(int n) throws IOException {
            if ((left -= n) < 0) throw new IOException("file unpacks to too much data");
        }
    }
}

package dev.vexx.client.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.List;

/** A single configurable value on a module. Subclasses clamp and validate on every write. */
public abstract class Setting<T> {
    public final String name;
    public final String description;
    protected T value;
    protected final T defaultValue;

    protected Setting(String name, String description, T defaultValue) {
        this.name = name;
        this.description = description;
        this.value = defaultValue;
        this.defaultValue = defaultValue;
    }

    public T get() {
        return value;
    }

    public abstract void set(T newValue);

    public void reset() {
        set(defaultValue);
    }

    public abstract JsonElement toJson();

    /** Reads a saved value. Throws on malformed input; the config loader catches it and keeps the current value. */
    public abstract void fromJson(JsonElement element);

    public static final class Bool extends Setting<Boolean> {
        public Bool(String name, String description, boolean def) {
            super(name, description, def);
        }

        @Override public void set(Boolean v) { this.value = v; }
        @Override public JsonElement toJson() { return new JsonPrimitive(value); }
        @Override public void fromJson(JsonElement e) { set(e.getAsJsonPrimitive().getAsBoolean()); }
    }

    public static final class Num extends Setting<Double> {
        public final double min, max, step;

        public Num(String name, String description, double def, double min, double max, double step) {
            super(name, description, clamp(def, min, max));
            if (min > max || step <= 0) throw new IllegalArgumentException("bad range for " + name);
            this.min = min;
            this.max = max;
            this.step = step;
        }

        private static double clamp(double v, double lo, double hi) {
            return Math.max(lo, Math.min(hi, v));
        }

        @Override public void set(Double v) {
            if (v == null || v.isNaN() || v.isInfinite()) return;
            double snapped = min + Math.round((v - min) / step) * step;
            this.value = clamp(snapped, min, max);
        }

        public float getFloat() { return value.floatValue(); }
        public int getInt() { return (int) Math.round(value); }

        @Override public JsonElement toJson() { return new JsonPrimitive(value); }
        @Override public void fromJson(JsonElement e) { set(e.getAsJsonPrimitive().getAsDouble()); }
    }

    public static final class Mode extends Setting<String> {
        public final List<String> options;

        public Mode(String name, String description, String def, String... options) {
            super(name, description, def);
            this.options = List.of(options);
            if (!this.options.contains(def)) throw new IllegalArgumentException("default not in options: " + name);
        }

        @Override public void set(String v) {
            if (v != null && options.contains(v)) this.value = v;
        }

        public void cycle() {
            set(options.get((options.indexOf(value) + 1) % options.size()));
        }

        @Override public JsonElement toJson() { return new JsonPrimitive(value); }
        @Override public void fromJson(JsonElement e) { set(e.getAsJsonPrimitive().getAsString()); }
    }

    /** ARGB colour packed in an int. */
    public static final class Color extends Setting<Integer> {
        public Color(String name, String description, int argb) {
            super(name, description, argb);
        }

        @Override public void set(Integer v) { if (v != null) this.value = v; }
        @Override public JsonElement toJson() { return new JsonPrimitive(String.format("#%08X", value)); }

        @Override public void fromJson(JsonElement e) {
            String s = e.getAsJsonPrimitive().getAsString();
            if (s.startsWith("#")) s = s.substring(1);
            set((int) Long.parseLong(s, 16));
        }
    }
}

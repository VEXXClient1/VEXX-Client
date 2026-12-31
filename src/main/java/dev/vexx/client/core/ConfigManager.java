package dev.vexx.client.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Saves and loads module state as JSON. Writes are atomic (temp file then move), and a corrupt file never
 * crashes the game: it is set aside as .bad and defaults are used.
 */
public final class ConfigManager {
    private static final System.Logger LOG = System.getLogger("VexxClient");
    private static final int FORMAT_VERSION = 2;
    private static final Pattern PROFILE_NAME = Pattern.compile("[A-Za-z0-9_\\- ]{1,32}");
    private static final String EXPORT_PREFIX = "VEXX1:";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path dir;
    private final ModuleManager modules;
    private final Map<String, List<Setting<?>>> extras = new LinkedHashMap<>();

    public ConfigManager(Path dir, ModuleManager modules) {
        this.dir = dir;
        this.modules = modules;
    }

    /** Saves a named group of non-module settings (for example the GUI's theme and scale) with the config. */
    public void registerSettings(String section, List<Setting<?>> settings) {
        extras.put(section, settings);
    }

    public Path mainFile() { return dir.resolve("config.json"); }

    private Path profileFile(String name) {
        if (!PROFILE_NAME.matcher(name).matches()) throw new IllegalArgumentException("Invalid profile name");
        return dir.resolve("profiles").resolve(name + ".json");
    }

    // ----- snapshot <-> JSON -----

    public JsonObject snapshot() {
        JsonObject root = new JsonObject();
        root.addProperty("version", FORMAT_VERSION);
        JsonObject mods = new JsonObject();
        for (Module m : modules.all()) {
            JsonObject o = new JsonObject();
            o.addProperty("enabled", m.isEnabled());
            o.addProperty("key", m.keybind());
            JsonObject s = new JsonObject();
            for (Setting<?> setting : m.settings()) s.add(setting.name, setting.toJson());
            o.add("settings", s);
            mods.add(m.id, o);
        }
        root.add("modules", mods);
        JsonObject ex = new JsonObject();
        for (Map.Entry<String, List<Setting<?>>> e : extras.entrySet()) {
            JsonObject o = new JsonObject();
            for (Setting<?> setting : e.getValue()) o.add(setting.name, setting.toJson());
            ex.add(e.getKey(), o);
        }
        root.add("extras", ex);
        return root;
    }

    /** Applies a snapshot. Unknown modules/settings are skipped and bad values keep their current value. */
    public void apply(JsonObject root) {
        if (!root.has("modules") || !root.get("modules").isJsonObject()) throw new JsonParseException("missing modules");
        JsonObject mods = root.getAsJsonObject("modules");
        upgrade(root);
        applyExtras(root);
        for (String id : mods.keySet()) {
            Module m = modules.get(id).orElse(null);
            if (m == null) continue;
            try {
                JsonObject o = mods.getAsJsonObject(id);
                if (o.has("key")) m.setKeybind(o.get("key").getAsInt());
                if (o.has("settings")) {
                    JsonObject s = o.getAsJsonObject("settings");
                    for (Setting<?> setting : m.settings()) {
                        JsonElement e = s.get(setting.name);
                        if (e == null) continue;
                        try {
                            setting.fromJson(e);
                        } catch (RuntimeException ex) {
                            LOG.log(System.Logger.Level.WARNING, "Ignoring bad value for " + id + "." + setting.name);
                        }
                    }
                }
                if (o.has("enabled")) m.setEnabled(o.get("enabled").getAsBoolean());
            } catch (RuntimeException ex) {
                LOG.log(System.Logger.Level.WARNING, "Skipping malformed entry for module " + id);
            }
        }
    }

    /**
     * Brings an older file up to date without touching anything the player chose.
     * Version 2: Fake Base previews are solid by default; an untouched old default (45 or 75) moves to 100.
     */
    private static void upgrade(JsonObject root) {
        if (root.has("version") && root.get("version").getAsInt() >= 2) return;
        try {
            JsonObject s = root.getAsJsonObject("modules").getAsJsonObject("fake_base").getAsJsonObject("settings");
            double opacity = s.get("Opacity").getAsDouble();
            if (opacity == 45 || opacity == 75) s.addProperty("Opacity", 100.0);
        } catch (RuntimeException ex) {
            // no Fake Base entry to upgrade
        }
    }

    private void applyExtras(JsonObject root) {
        if (!root.has("extras") || !root.get("extras").isJsonObject()) return;
        JsonObject ex = root.getAsJsonObject("extras");
        for (Map.Entry<String, List<Setting<?>>> e : extras.entrySet()) {
            if (!ex.has(e.getKey()) || !ex.get(e.getKey()).isJsonObject()) continue;
            JsonObject o = ex.getAsJsonObject(e.getKey());
            for (Setting<?> setting : e.getValue()) {
                JsonElement el = o.get(setting.name);
                if (el == null) continue;
                try {
                    setting.fromJson(el);
                } catch (RuntimeException ex2) {
                    LOG.log(System.Logger.Level.WARNING, "Ignoring bad value for " + e.getKey() + "." + setting.name);
                }
            }
        }
    }

    // ----- main config -----

    public void save() { writeAtomic(mainFile(), GSON.toJson(snapshot())); }

    /** Loads the main config. Returns false if there was nothing usable (defaults stay in place). */
    public boolean load() {
        Path f = mainFile();
        if (!Files.exists(f)) return false;
        try {
            apply(GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), JsonObject.class));
            return true;
        } catch (IOException | RuntimeException ex) {
            LOG.log(System.Logger.Level.ERROR, "Config unreadable, using defaults", ex);
            try {
                Files.move(f, dir.resolve("config.json.bad"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // nothing more we can do
            }
            return false;
        }
    }

    // ----- named profiles -----

    public void saveProfile(String name) { writeAtomic(profileFile(name), GSON.toJson(snapshot())); }

    public void loadProfile(String name) throws IOException {
        apply(GSON.fromJson(Files.readString(profileFile(name), StandardCharsets.UTF_8), JsonObject.class));
    }

    public List<String> listProfiles() {
        Path p = dir.resolve("profiles");
        List<String> out = new ArrayList<>();
        if (!Files.isDirectory(p)) return out;
        try (Stream<Path> s = Files.list(p)) {
            s.map(x -> x.getFileName().toString()).filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5)).sorted().forEach(out::add);
        } catch (IOException ex) {
            LOG.log(System.Logger.Level.WARNING, "Could not list profiles", ex);
        }
        return out;
    }

    // ----- import / export (a single copy-pasteable line) -----

    public String exportString() {
        return EXPORT_PREFIX + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(GSON.toJson(snapshot()).getBytes(StandardCharsets.UTF_8));
    }

    /** Returns true if the string was a valid Vexx config and was applied. */
    public boolean importString(String text) {
        try {
            String t = text.trim();
            if (!t.startsWith(EXPORT_PREFIX)) return false;
            byte[] raw = Base64.getUrlDecoder().decode(t.substring(EXPORT_PREFIX.length()));
            apply(GSON.fromJson(new String(raw, StandardCharsets.UTF_8), JsonObject.class));
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public void resetAll() {
        modules.resetAll();
        for (List<Setting<?>> group : extras.values()) for (Setting<?> st : group) st.reset();
        save();
    }

    private void writeAtomic(Path target, String content) {
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.writeString(tmp, content, StandardCharsets.UTF_8);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            LOG.log(System.Logger.Level.ERROR, "Could not write " + target, ex);
        }
    }
}

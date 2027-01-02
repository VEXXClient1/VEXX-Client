package dev.vexx.client.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Owns every registered module. Registration happens once at start-up, so the lists handed out here are built
 * once and reused: the GUI and the per-tick runners call these many times per frame and must not allocate.
 */
public final class ModuleManager {
    private final Map<String, Module> byId = new LinkedHashMap<>();
    private final Map<Category, List<Module>> byCategory = new EnumMap<>(Category.class);
    private List<Module> allView = List.of();

    // Last search is remembered: the GUI asks for the same query every frame while the person is typing.
    private String lastQuery;
    private List<Module> lastResult = List.of();

    public void register(Module module) {
        if (byId.putIfAbsent(module.id, module) != null) {
            throw new IllegalStateException("Duplicate module id: " + module.id);
        }
        allView = Collections.unmodifiableList(new ArrayList<>(byId.values()));
        for (Category c : module.categories()) {
            byCategory.computeIfAbsent(c, k -> new ArrayList<>()).add(module);
        }
        lastQuery = null;
    }

    /** Every module in registration order. The same immutable list is returned until a module is registered. */
    public List<Module> all() { return allView; }

    public Optional<Module> get(String id) {
        return Optional.ofNullable(byId.get(id));
    }

    /** Modules listed in a category (a module can be listed in more than one). Immutable and cached. */
    public List<Module> inCategory(Category category) {
        List<Module> l = byCategory.get(category);
        return l == null ? List.of() : Collections.unmodifiableList(l);
    }

    /** Case-insensitive search over module names and descriptions. Blank query returns everything. */
    public List<Module> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return allView;
        if (q.equals(lastQuery)) return lastResult;
        List<Module> out = new ArrayList<>();
        for (Module m : allView) {
            if (m.name.toLowerCase(Locale.ROOT).contains(q) || m.description.toLowerCase(Locale.ROOT).contains(q)) out.add(m);
        }
        lastQuery = q;
        lastResult = Collections.unmodifiableList(out);
        return lastResult;
    }

    public void resetAll() {
        for (Module m : allView) {
            m.setEnabled(false);
            m.setKeybind(-1);
            m.setAltKeybind(-1);
            for (Setting<?> s : m.settings()) s.reset();
        }
    }
}

package dev.vexx.client.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Servers the player has explicitly marked as OK for restricted modules (their own server, a friend's, a test
 * server). Stored one address per line. Singleplayer never needs an entry.
 */
public final class PermitList {
    private static final System.Logger LOG = System.getLogger("VexxClient");
    private final Path file;
    private final Set<String> entries = new TreeSet<>();

    public PermitList(Path file) { this.file = file; }

    private static String norm(String id) { return id == null ? "" : id.trim().toLowerCase(Locale.ROOT); }

    public boolean contains(String id) { return !norm(id).isEmpty() && entries.contains(norm(id)); }

    /** @return true if the server is now permitted. */
    public boolean toggle(String id) {
        String n = norm(id);
        if (n.isEmpty() || n.length() > 255) return false;
        boolean now = entries.add(n);
        if (!now) entries.remove(n);
        save();
        return now;
    }

    public List<String> all() { return Collections.unmodifiableList(new ArrayList<>(entries)); }

    public void load() {
        entries.clear();
        try {
            if (!Files.exists(file)) return;
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String n = norm(line);
                if (!n.isEmpty() && n.length() <= 255) entries.add(n);
            }
        } catch (IOException | RuntimeException ex) {
            LOG.log(System.Logger.Level.WARNING, "Could not read permit list, starting empty", ex);
            entries.clear();
        }
    }

    private void save() {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(tmp, entries, StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            LOG.log(System.Logger.Level.ERROR, "Could not save permit list", ex);
        }
    }
}

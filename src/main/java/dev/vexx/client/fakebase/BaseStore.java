package dev.vexx.client.fakebase;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** The built-in layouts plus the ones saved as JSON files in one folder. */
public final class BaseStore {
    private final Map<String, BaseLayout> layouts = new LinkedHashMap<>();
    private Path dir;

    public BaseStore() {
        for (BaseLayout b : BuiltInBases.all()) layouts.put(b.name, b);
    }

    /** Sets the folder and reads every layout in it. Broken files are skipped, never deleted. */
    public void open(Path folder) {
        dir = folder;
        if (!Files.isDirectory(folder)) return;
        try (Stream<Path> files = Files.list(folder)) {
            for (Path f : files.filter(p -> p.getFileName().toString().endsWith(".base.json")).sorted().toList()) {
                try {
                    if (Files.size(f) > 4_000_000) continue;
                    BaseLayout b = BaseLayout.fromJson(Files.readString(f, StandardCharsets.UTF_8));
                    layouts.put(b.name, b);
                } catch (IOException | RuntimeException ex) {
                    System.getLogger("VexxClient").log(System.Logger.Level.WARNING, "Skipped base layout " + f.getFileName() + ": " + ex);
                }
            }
        } catch (IOException ex) {
            System.getLogger("VexxClient").log(System.Logger.Level.WARNING, "Could not read base layouts: " + ex);
        }
    }

    public Path folder() { return dir; }
    public List<String> names() { return new ArrayList<>(layouts.keySet()); }
    public BaseLayout get(String name) { return layouts.get(name); }

    /** The first unused "My base N". */
    public String freeName() {
        int n = 1;
        while (layouts.containsKey("My base " + n)) n++;
        return "My base " + n;
    }

    public void save(BaseLayout b) throws IOException {
        if (dir != null) {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(b.name.replaceAll("[^A-Za-z0-9 _-]", "_") + ".base.json"), b.toJson(), StandardCharsets.UTF_8);
        }
        layouts.put(b.name, b);
    }
}

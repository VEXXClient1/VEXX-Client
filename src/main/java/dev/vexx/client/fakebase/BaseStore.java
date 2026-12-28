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
        openBundled();
        if (!Files.isDirectory(folder)) return;
        try (Stream<Path> files = Files.list(folder)) {
            for (Path f : files.filter(p -> isLayout(p.getFileName().toString())).sorted().toList()) {
                try {
                    if (Files.size(f) > MAX_FILE) continue;
                    String file = f.getFileName().toString();
                    BaseLayout b = file.endsWith(".litematic")
                            ? Litematic.read(file.substring(0, file.length() - ".litematic".length()).replace('_', ' '), Files.readAllBytes(f))
                            : BaseLayout.fromJson(Files.readString(f, StandardCharsets.UTF_8));
                    layouts.put(b.name, b);
                } catch (IOException | RuntimeException ex) {
                    System.getLogger("VexxClient").log(System.Logger.Level.WARNING, "Skipped base layout " + f.getFileName() + ": " + ex);
                }
            }
        } catch (IOException ex) {
            System.getLogger("VexxClient").log(System.Logger.Level.WARNING, "Could not read base layouts: " + ex);
        }
    }

    private static final long MAX_FILE = 8_000_000;

    private static boolean isLayout(String file) { return file.endsWith(".base.json") || file.endsWith(".litematic"); }

    /** Schematics packed into a personal JAR: index.txt holds one "file|Shown name" per line. Normally there are none. */
    private void openBundled() {
        String at = "/assets/vexxclient/bases/";
        try (java.io.InputStream index = BaseStore.class.getResourceAsStream(at + "index.txt")) {
            if (index == null) return;
            for (String line : new String(index.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                int bar = line.indexOf('|');
                if (bar < 0) continue;
                try (java.io.InputStream in = BaseStore.class.getResourceAsStream(at + line.substring(0, bar).trim())) {
                    if (in == null) continue;
                    BaseLayout b = Litematic.read(line.substring(bar + 1).trim(), in.readAllBytes());
                    layouts.put(b.name, b);
                } catch (IOException | RuntimeException ex) {
                    System.getLogger("VexxClient").log(System.Logger.Level.WARNING, "Skipped packed layout " + line + ": " + ex);
                }
            }
        } catch (IOException ex) {
            System.getLogger("VexxClient").log(System.Logger.Level.WARNING, "Could not read packed layouts: " + ex);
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

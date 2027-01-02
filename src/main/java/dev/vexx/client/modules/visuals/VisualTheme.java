package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.gui.Previewable;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.Scene3D;
import dev.vexx.client.visual.Tones;
import dev.vexx.client.visual.WorldCosmetic;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * One choice that colours wings, cape, trail, aura, rings and hit effects together and picks a matching atmosphere look.
 * It changes colours only: it never switches any of them on or off.
 */
@SuppressWarnings("this-escape")
public final class VisualTheme extends Module implements Previewable {
    public static final String[] THEMES = {"Silver", "Obsidian", "Frost", "Graphite", "Champagne"};
    private static final String[] SKIES = {"Natural", "Nebula", "Aurora", "Overcast", "Sunset"};

    private final Setting.Mode theme = add(new Setting.Mode("Theme", "The colour family for every cosmetic. Right-click to preview.", "Silver", THEMES));

    private String applied;
    private final Wings wings;
    private final CustomCape cape;
    private final ParticleAura aura;
    private final Consumer<String> others;

    /** {@code others} receives the chosen theme name for everything not used in the preview. */
    public VisualTheme(Wings wings, CustomCape cape, ParticleAura aura, Consumer<String> others) {
        super("visual_theme", "Visual Theme", "One colour family for wings, cape, trail, aura, hit effects and sky. Right-click to preview.",
                Restriction.NONE, Category.VISUALS);
        this.wings = wings;
        this.cape = cape;
        this.aura = aura;
        this.others = others;
    }

    public static String skyFor(String name) {
        for (int i = 0; i < THEMES.length; i++) if (THEMES[i].equals(name)) return SKIES[i];
        return SKIES[0];
    }

    /** Applies a theme to every cosmetic. */
    public void apply(String name) {
        theme.set(name);
        String t = theme.get();
        applied = t;
        wings.setTheme(t);
        cape.setTheme(t);
        aura.setTheme(t);
        others.accept(t);
    }

    @Override public boolean hasSwitch() { return false; }

    /**
     * Applies the theme when it was changed in the settings list. The first call only notes the saved theme, so
     * starting the game never overwrites colours picked for a single cosmetic.
     */
    public void sync() {
        if (applied == null) applied = theme.get();
        else if (!applied.equals(theme.get())) apply(theme.get());
    }

    /** After a config or profile is loaded: its colours stand as saved, so the saved theme is only noted. */
    public void noteLoaded() { applied = theme.get(); }

    @Override public String previewTitle() { return "Visual theme"; }

    @Override public List<Previewable.Item> previewItems() {
        List<Previewable.Item> items = new ArrayList<>();
        for (String n : THEMES) items.add(new Previewable.Item(n, n, "Colours everything " + n + ", with the " + skyFor(n) + " atmosphere look."));
        return items;
    }

    @Override public String previewSelected() { return theme.get(); }

    @Override public void previewChoose(String id) { apply(id); }

    @Override
    public void drawPreview(Renderer r, Previewable.Item item, float x, float y, float w, float h, float seconds) {
        Tones t = Tones.of(item.id(), 0, 0);
        Scene3D cam = Scene3D.camera(Scene3D.swing(seconds), 0.2, 1.3, 3.3);
        List<WorldCosmetic.Face> around = new ArrayList<>();
        aura.build(around, "Halo", t, 0, 0, 0, seconds, cam.eye());
        List<WorldCosmetic.Face> worn = new ArrayList<>();
        Wings.preview(worn, t, seconds);
        cam.draw(r, x, y, w, h, worn, around);
    }
}

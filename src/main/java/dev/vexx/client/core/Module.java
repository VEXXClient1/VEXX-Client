package dev.vexx.client.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Base class for every VEXX Client module. Each module is its own subclass. */
public abstract class Module {
    private static final System.Logger LOG = System.getLogger("VexxClient");

    /** Where a module is allowed to act. Anything that automates gameplay must not be NONE. */
    public enum Restriction {
        /** Safe everywhere: purely visual or informational. */
        NONE,
        /** Only active in singleplayer worlds. */
        SINGLEPLAYER_ONLY,
        /** Active in singleplayer, or where the player explicitly marked the world as permitted. */
        PERMITTED_ONLY
    }

    public final String id;
    public final String name;
    public final String description;
    public final Restriction restriction;
    private final Set<Category> categories = EnumSet.noneOf(Category.class);
    private final List<Setting<?>> settings = new ArrayList<>();
    private boolean enabled;
    private int keybind = -1; // GLFW key code, -1 = unbound

    protected Module(String id, String name, String description, Restriction restriction,
                     Category primary, Category... alsoListedIn) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.restriction = restriction;
        this.categories.add(primary);
        Collections.addAll(this.categories, alsoListedIn);
    }

    protected final <S extends Setting<?>> S add(S setting) {
        settings.add(setting);
        return setting;
    }

    public Set<Category> categories() { return Collections.unmodifiableSet(categories); }
    public List<Setting<?>> settings() { return Collections.unmodifiableList(settings); }
    public boolean isEnabled() { return enabled; }
    public int keybind() { return keybind; }
    public void setKeybind(int key) { this.keybind = key; }

    // A second key, only for modules that name one (see altKeyLabel).
    private int altKeybind = -1;

    /** The name of this module's second keybind, or null when it has none. */
    public String altKeyLabel() { return null; }

    public int altKeybind() { return altKeybind; }
    public void setAltKeybind(int key) { this.altKeybind = key; }

    /** What the module's keybind does. */
    public void keyPressed() { toggle(); }

    /** What the second keybind does. */
    public void altKeyPressed() { }

    /** False for a module that is a choice rather than something that is on or off; the menu then shows no switch. */
    public boolean hasSwitch() { return true; }

    public void toggle() { setEnabled(!enabled); }

    public void setEnabled(boolean on) {
        if (on == enabled) return;
        enabled = on;
        try {
            if (on) onEnable(); else onDisable();
        } catch (RuntimeException ex) {
            LOG.log(System.Logger.Level.ERROR, "Module " + id + " failed during " + (on ? "enable" : "disable"), ex);
            enabled = false;
        }
    }

    /** Whether this module may act right now. Enabled alone is not enough for restricted modules. */
    public boolean isActive(PlayEnvironment env) {
        if (!enabled) return false;
        return switch (restriction) {
            case NONE -> true;
            case SINGLEPLAYER_ONLY -> env.isSingleplayer();
            case PERMITTED_ONLY -> env.isSingleplayer() || env.isExplicitlyPermitted();
        };
    }

    protected void onEnable() {}
    protected void onDisable() {}
}

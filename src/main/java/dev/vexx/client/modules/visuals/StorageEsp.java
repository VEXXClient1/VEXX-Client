package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Target;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.modules.ScanUser;
import dev.vexx.client.visual.EspStyle;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.Projector;

/** Boxes around storage blocks (chests, barrels, shulker boxes, ender chests, hoppers), visible through walls. */
@SuppressWarnings("this-escape")
public class StorageEsp extends Module implements Overlay, ScanUser {
    private final EspStyle style;
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest distance to draw, in blocks.", 48, 8, 128, 4));
    private final boolean chestsOnly;

    protected StorageEsp(String id, String name, String description, boolean chestsOnly, int color) {
        super(id, name, description, Restriction.PERMITTED_ONLY, Category.VISUALS);
        this.chestsOnly = chestsOnly;
        this.style = new EspStyle(color);
        for (Setting<?> s : style.all()) add(s);
    }

    public StorageEsp() {
        this("storage_esp", "Storage ESP", "Shows chests, barrels and shulker boxes through walls. Singleplayer and permitted servers only.", false, 0xFFFFB347);
    }

    @Override public int storageRange() { return range.getInt(); }

    @Override public boolean needsHoles() { return false; }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        PlayerEsp.EspBoxes.draw(r, g, p, style, range.get(), false,
                t -> t.kind() == Target.Kind.CHEST || (!chestsOnly && t.kind() == Target.Kind.STORAGE));
    }
}

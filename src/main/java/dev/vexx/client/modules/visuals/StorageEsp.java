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

/**
 * Boxes around storage blocks (chests, barrels, shulker boxes, ender chests, hoppers), visible through walls.
 * It also does what the separate Chest ESP did: chests only, or chests drawn in their own colour over the rest.
 */
@SuppressWarnings("this-escape")
public final class StorageEsp extends Module implements Overlay, ScanUser {
    public static final String ALL = "All storage", CHESTS = "Chests only", SEPARATE = "All, chests separate";

    public final Setting.Mode show = add(new Setting.Mode("Show", "Which blocks to box.", ALL, ALL, CHESTS, SEPARATE));
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest distance to draw, in blocks.", 48, 8, 128, 4));
    private final EspStyle style = new EspStyle(0xFFFFB347);
    private final Setting.Num chestRange;
    private final EspStyle chests = new EspStyle("Chest", 0xFFE0A030);

    public StorageEsp() {
        super("storage_esp", "Storage ESP", "Shows chests, barrels and shulker boxes through walls, or chests only. Singleplayer and permitted servers only.",
                Restriction.PERMITTED_ONLY, Category.VISUALS);
        for (Setting<?> s : style.all()) add(s);
        chestRange = add(new Setting.Num("Chest range", "Furthest chest to draw, in blocks.", 48, 8, 128, 4));
        for (Setting<?> s : chests.all()) add(s);
        range.showWhen(this::drawsStorage);
        for (Setting<?> s : style.all()) s.showWhen(this::drawsStorage);
        chestRange.showWhen(this::drawsChestLayer);
        for (Setting<?> s : chests.all()) s.showWhen(this::drawsChestLayer);
    }

    private boolean drawsStorage() { return !show.get().equals(CHESTS); }

    private boolean drawsChestLayer() { return !show.get().equals(ALL); }

    @Override public String altKeyLabel() { return "Chests key"; }

    // With a chests key set, the two keys switch the two layers on their own, as the two old modules did.
    @Override public void keyPressed() {
        if (altKeybind() < 0) toggle();
        else layers(!(isEnabled() && drawsStorage()), isEnabled() && drawsChestLayer());
    }

    @Override public void altKeyPressed() {
        layers(isEnabled() && drawsStorage(), !(isEnabled() && drawsChestLayer()));
    }

    private void layers(boolean storage, boolean chest) {
        if (!storage && !chest) {
            setEnabled(false);
            return;
        }
        show.set(storage && chest ? SEPARATE : storage ? ALL : CHESTS);
        setEnabled(true);
    }

    @Override public int storageRange() {
        int r = 0;
        if (drawsStorage()) r = range.getInt();
        if (drawsChestLayer()) r = Math.max(r, chestRange.getInt());
        return r;
    }

    @Override public boolean needsHoles() { return false; }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        if (drawsStorage()) {
            boolean withChests = show.get().equals(ALL);
            PlayerEsp.EspBoxes.draw(r, g, p, style, range.get(), false,
                    t -> t.kind() == Target.Kind.STORAGE || withChests && t.kind() == Target.Kind.CHEST);
        }
        if (drawsChestLayer()) {
            PlayerEsp.EspBoxes.draw(r, g, p, chests, chestRange.get(), false, t -> t.kind() == Target.Kind.CHEST);
        }
    }
}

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

/** Marks one-block-wide holes (air with solid walls on four sides and a solid floor), through walls. */
@SuppressWarnings("this-escape")
public final class HoleEsp extends Module implements Overlay, ScanUser {
    private final EspStyle style = new EspStyle(0xFFC8C8D0);
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest hole to draw, in blocks.", 16, 4, 32, 1));

    public HoleEsp() {
        super("hole_esp", "Hole ESP", "Highlights one-block holes around you. Singleplayer and permitted servers only.",
                Restriction.PERMITTED_ONLY, Category.CRYSTALS_ANCHORS);
        for (Setting<?> s : style.all()) add(s);
    }

    @Override public int storageRange() { return 0; }

    @Override public boolean needsHoles() { return true; }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        PlayerEsp.EspBoxes.draw(r, g, p, style, range.get(), false, t -> t.kind() == Target.Kind.HOLE);
    }
}

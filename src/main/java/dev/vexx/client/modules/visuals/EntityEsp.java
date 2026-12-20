package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.EspStyle;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.OverlayUtil;
import dev.vexx.client.visual.Projector;

/** Draws a box around mobs and dropped items, visible through walls. */
public final class EntityEsp extends Module implements Overlay {
    private final EspStyle style = new EspStyle(0xFFFF5C7A);
    private final Setting.Bool hostile = add(new Setting.Bool("Hostile mobs", "Include monsters.", true));
    private final Setting.Bool passive = add(new Setting.Bool("Passive mobs", "Include animals and villagers.", false));
    private final Setting.Bool items = add(new Setting.Bool("Items", "Include dropped items.", false));
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest distance to draw, in blocks.", 64, 8, 256, 4));
    private final Setting.Bool healthBar = add(new Setting.Bool("Health bar", "Show a health bar beside each box.", false));

    public EntityEsp() {
        super("entity_esp", "Entity ESP", "Draws a box around mobs and items, visible through walls. Singleplayer and permitted servers only.", Restriction.PERMITTED_ONLY, Category.VISUALS);
        for (Setting<?> s : style.all()) add(s);
    }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        boolean h = hostile.get(), pa = passive.get(), it = items.get();
        PlayerEsp.EspBoxes.draw(r, g, p, style, range.get(), healthBar.get(),
                t -> OverlayUtil.kindEnabled(t.kind(), false, h, pa, it));
    }
}

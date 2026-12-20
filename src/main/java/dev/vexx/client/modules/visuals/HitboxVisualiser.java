package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Target;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.visual.EspStyle;
import dev.vexx.client.visual.Overlay;
import dev.vexx.client.visual.Projector;

/** Outlines the hitbox of every player and mob, so you can judge reach and spacing. */
public final class HitboxVisualiser extends Module implements Overlay {
    private final EspStyle style = new EspStyle(0xFFFFFFFF);
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest distance to draw, in blocks.", 24, 4, 128, 2));

    public HitboxVisualiser() {
        super("hitbox_visualiser", "Hitbox Visualiser", "Outlines the hitboxes of players and mobs, through walls. Singleplayer and permitted servers only.", Restriction.PERMITTED_ONLY, Category.COMBAT);
        style.style.set("Outline");
        for (Setting<?> s : style.all()) add(s);
    }

    @Override
    public void renderOverlay(Renderer r, GameSnapshot g, Projector p, int sw, int sh) {
        PlayerEsp.EspBoxes.draw(r, g, p, style, range.get(), false,
                t -> t.kind() == Target.Kind.PLAYER || t.kind() == Target.Kind.HOSTILE || t.kind() == Target.Kind.PASSIVE);
    }
}

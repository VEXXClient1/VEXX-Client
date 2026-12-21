package dev.vexx.client.modules.hud;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.ItemInfo;
import dev.vexx.client.hud.HudModule;
import java.util.ArrayList;
import java.util.List;

/** Lists your armour and how worn each piece is. */
@SuppressWarnings("this-escape")
public final class ArmourHud extends HudModule {
    private final Setting.Mode format = add(new Setting.Mode("Show", "How durability is shown.", "Percent", "Percent", "Points"));

    public ArmourHud() {
        super("armour_hud", "Armour HUD", "Shows the durability of the armour you are wearing.", 99, 28, Category.DONUT_SMP);
    }

    @Override protected List<Line> lines(GameSnapshot g) {
        List<Line> out = new ArrayList<>();
        for (ItemInfo i : g.player().armour()) {
            String v = format.get().equals("Points") && i.maxDurability() > 0 ? i.durability() + "/" + i.maxDurability() : i.percent() + "%";
            out.add(new Line(i.slot(), v));
        }
        return out;
    }
}

package dev.vexx.client.modules.hud;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.Target;
import dev.vexx.client.hud.HudModule;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Lists the closest players and how far away they are. */
@SuppressWarnings("this-escape")
public final class NearbyPlayers extends HudModule {
    private final Setting.Num count = add(new Setting.Num("Players shown", "Most players to list.", 5, 1, 10, 1));
    private final Setting.Num range = add(new Setting.Num("Range", "Furthest player to list, in blocks.", 128, 16, 256, 8));

    public NearbyPlayers() {
        super("nearby_players", "Nearby Player Display", "Lists nearby players and their distance.", 80, 40, Category.DONUT_SMP);
    }

    @Override protected List<Line> previewLines() { return List.of(new Line("Steve", "12m"), new Line("Alex", "30m")); }

    @Override protected List<Line> lines(GameSnapshot g) {
        List<Target> players = new ArrayList<>();
        for (Target t : g.targets()) if (t.kind() == Target.Kind.PLAYER && g.distanceTo(t) <= range.get()) players.add(t);
        players.sort(Comparator.comparingDouble(g::distanceTo));
        List<Line> out = new ArrayList<>();
        for (int i = 0; i < Math.min(players.size(), count.getInt()); i++) {
            out.add(new Line(players.get(i).name(), Math.round(g.distanceTo(players.get(i))) + "m"));
        }
        return out;
    }
}

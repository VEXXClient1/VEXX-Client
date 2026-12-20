package dev.vexx.client.modules.combat;

import dev.vexx.client.core.Setting;
import dev.vexx.client.game.Target;
import java.util.List;

/** The "which targets" toggles shared by the combat modules. */
public final class KindFilter {
    public final Setting.Bool players;
    public final Setting.Bool hostile;
    public final Setting.Bool passive;

    public KindFilter(boolean players, boolean hostile, boolean passive) {
        this.players = new Setting.Bool("Players", "Include other players.", players);
        this.hostile = new Setting.Bool("Hostile mobs", "Include monsters.", hostile);
        this.passive = new Setting.Bool("Passive mobs", "Include animals and villagers.", passive);
    }

    public List<Setting<?>> all() { return List.of(players, hostile, passive); }

    public boolean matches(Target t) {
        return switch (t.kind()) {
            case PLAYER -> players.get();
            case HOSTILE -> hostile.get();
            case PASSIVE -> passive.get();
            default -> false;
        };
    }
}

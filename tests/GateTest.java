import dev.vexx.client.core.Module;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.game.PlayerState;
import dev.vexx.client.game.SnapshotNeeds;
import dev.vexx.client.game.Target;
import dev.vexx.client.gui.Renderer;
import dev.vexx.client.modules.ModuleRegistry;
import java.util.List;

/** The through-wall rule, tested through the real frame pipeline, plus the "scan only when needed" rule. */
public class GateTest {
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }

    static final class Count implements Renderer {
        int calls;
        @Override public void fillRoundRect(float x, float y, float w, float h, float r, int c) { calls++; }
        @Override public void strokeRoundRect(float x, float y, float w, float h, float r, float t, int c) { calls++; }
        @Override public void drawLine(float x1, float y1, float x2, float y2, float t, int c) { calls++; }
        @Override public void fillGradientH(float x, float y, float w, float h, int l, int r) { calls++; }
        @Override public void fillGradientV(float x, float y, float w, float h, int t, int b) { calls++; }
        @Override public void drawText(String t, float x, float y, int c, float s) { calls++; }
        @Override public float textWidth(String t, float s) { return t.length() * 6f * s; }
        @Override public float lineHeight(float s) { return 10f * s; }
        @Override public void drawImage(String id, float x, float y, float w, float h, float a) { calls++; }
        @Override public void pushClip(float x, float y, float w, float h) { }
        @Override public void popClip() { }
    }

    /** A player 10 blocks in front of the camera, a mob beside them, and a chest. */
    static GameSnapshot world(boolean singleplayer, boolean permitted) {
        List<Target> t = List.of(
                new Target(1, Target.Kind.PLAYER, 0, 64, 10, 0.6f, 1.8f, "Steve", 20f, 20f, 0f),
                new Target(2, Target.Kind.HOSTILE, 3, 64, 8, 0.6f, 1.9f, "Zombie", 20f, 20f, 0f),
                new Target(3, Target.Kind.CHEST, 2, 64, 6, 1f, 1f, "Chest", -1f, -1f));
        PlayerState p = new PlayerState(List.of(), List.of(), java.util.Map.of(), dev.vexx.client.game.Keys.NONE, null,
                false, false, 20, 20f, 20f, 1f, singleplayer ? "singleplayer" : "play.example.net", permitted);
        return new GameSnapshot(true, singleplayer, 0, 65.6, 0, 0f, 0f, 70f, 0, 64, 0, 120, 30, 6000, false, false, 1000L, t).withPlayer(p);
    }

    static final String[] THROUGH_WALL = {"player_esp", "entity_esp", "tracers", "radar", "nametags", "hitbox_visualiser",
            "logout_spots", "custom_models", "storage_esp", "chest_esp", "hole_esp"};

    static int drawn(String id, GameSnapshot g) {
        ModuleRegistry reg = new ModuleRegistry();
        reg.manager.all().forEach(m -> m.setEnabled(false));
        Module m = reg.manager.get(id).orElseThrow();
        m.setEnabled(true);
        Count c = new Count();
        reg.frame.render(c, g, 1280, 720);
        return c.calls;
    }

    public static void main(String[] args) {
        for (String id : THROUGH_WALL) {
            ModuleRegistry reg = new ModuleRegistry();
            Module m = reg.manager.get(id).orElseThrow();
            check(id + " is restricted to singleplayer or permitted worlds", m.restriction == Module.Restriction.PERMITTED_ONLY);
        }

        // In a multiplayer world that is NOT permitted, none of them draw a single thing.
        GameSnapshot locked = world(false, false);
        int leaked = 0;
        StringBuilder who = new StringBuilder();
        for (String id : THROUGH_WALL) { int n = drawn(id, locked); if (n > 0) { leaked += n; who.append(id).append(' '); } }
        check("on a server that is not permitted, no through-wall module draws anything" + (leaked > 0 ? " (LEAK: " + who + ")" : ""), leaked == 0);

        // The same world once permitted: the ones with something to show do draw (hole/logout need other data, so are checked separately).
        GameSnapshot ok = world(false, true), solo = world(true, false);
        for (String id : new String[]{"player_esp", "entity_esp", "tracers", "radar", "nametags", "hitbox_visualiser", "custom_models", "chest_esp", "storage_esp"}) {
            check(id + " draws on a permitted server", drawn(id, ok) > 0);
            check(id + " draws in singleplayer", drawn(id, solo) > 0);
        }

        // Switching the permit off again stops them on the very next frame.
        ModuleRegistry reg = new ModuleRegistry();
        reg.manager.get("player_esp").orElseThrow().setEnabled(true);
        Count c1 = new Count(), c2 = new Count();
        reg.frame.render(c1, ok, 1280, 720);
        reg.frame.render(c2, locked, 1280, 720);
        check("removing the permit stops Player ESP on the next frame (" + c1.calls + " draws, then " + c2.calls + ")", c1.calls > 0 && c2.calls == 0);

        // Things that are NOT through-wall stay available everywhere.
        for (String id : new String[]{"custom_crosshair", "fps_counter", "keystrokes", "coordinates"}) {
            check(id + " still works on any server", drawn(id, locked) > 0);
        }

        // ---- scans: nothing is scanned unless an allowed module needs it ----
        ModuleRegistry r2 = new ModuleRegistry();
        check("all modules off: no storage or hole scan", r2.needs(locked) == SnapshotNeeds.NONE);
        r2.manager.get("player_esp").orElseThrow().setEnabled(true);
        check("Player ESP on: still no scan (it uses entities, not blocks)", r2.needs(ok) == SnapshotNeeds.NONE);
        r2.manager.get("storage_esp").orElseThrow().setEnabled(true);
        check("Storage ESP on but server not permitted: no scan", r2.needs(locked) == SnapshotNeeds.NONE);
        check("Storage ESP on and permitted: storage scan with its range", r2.needs(ok).storage() && r2.needs(ok).storageRange() > 0 && !r2.needs(ok).holes());
        r2.manager.get("hole_esp").orElseThrow().setEnabled(true);
        check("Hole ESP on and permitted: hole scan too", r2.needs(ok).holes());
        check("Hole ESP in singleplayer: scans", r2.needs(solo).holes());
        r2.manager.get("storage_esp").orElseThrow().setEnabled(false);
        r2.manager.get("hole_esp").orElseThrow().setEnabled(false);
        check("turning them off stops the scans again", r2.needs(solo) == SnapshotNeeds.NONE);

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails != 0) System.exit(1);
    }
}

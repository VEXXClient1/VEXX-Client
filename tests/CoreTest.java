import dev.vexx.client.core.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

public class CoreTest {
    static class Sprint extends dev.vexx.client.core.Module {
        final Setting.Num speed = add(new Setting.Num("Speed", "d", 1.0, 0.5, 3.0, 0.1));
        final Setting.Mode mode = add(new Setting.Mode("Mode", "d", "Legit", "Legit", "Always"));
        final Setting.Color col = add(new Setting.Color("Colour", "d", 0xFF8B3DFF));
        final Setting.Bool flag = add(new Setting.Bool("Flag", "d", false));
        Sprint() { super("sprint", "Sprint", "d", Restriction.NONE, Category.MOVEMENT, Category.HUD); }
    }
    static class Clicker extends dev.vexx.client.core.Module {
        Clicker() { super("autoclicker", "Auto Clicker", "d", Restriction.SINGLEPLAYER_ONLY, Category.COMBAT); }
    }
    static class Boom extends dev.vexx.client.core.Module {
        Boom() { super("boom", "Boom", "d", Restriction.NONE, Category.HUD); }
        @Override protected void onEnable() { throw new IllegalStateException("boom"); }
    }
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }
    static PlayEnvironment env(boolean sp, boolean perm) {
        return new PlayEnvironment() { public boolean isSingleplayer() { return sp; } public boolean isExplicitlyPermitted() { return perm; } };
    }
    static ModuleManager fresh() { ModuleManager m = new ModuleManager(); m.register(new Sprint()); m.register(new Clicker()); m.register(new Boom()); return m; }

    public static void main(String[] a) throws Exception {
        Path dir = Files.createTempDirectory(Path.of(a[0]), "cfg");
        ModuleManager m1 = fresh();
        Sprint s = (Sprint) m1.get("sprint").get();
        s.setEnabled(true); s.setKeybind(340); s.speed.set(2.34); s.mode.set("Always"); s.col.set(0xCC112233); s.flag.set(true);
        check("number snaps to step", Math.abs(s.speed.get() - 2.3) < 1e-9);
        s.speed.set(99.0); check("number clamps to max", s.speed.get() == 3.0);
        s.mode.set("Nonsense"); check("invalid mode ignored", s.mode.get().equals("Always"));
        s.speed.set(2.3);

        ConfigManager c1 = new ConfigManager(dir, m1); c1.save();
        ModuleManager m2 = fresh(); ConfigManager c2 = new ConfigManager(dir, m2);
        check("load returns true", c2.load());
        Sprint s2 = (Sprint) m2.get("sprint").get();
        check("roundtrip enabled+key", s2.isEnabled() && s2.keybind() == 340);
        check("roundtrip settings", Math.abs(s2.speed.get() - 2.3) < 1e-9 && s2.mode.get().equals("Always") && s2.col.get() == 0xCC112233 && s2.flag.get());

        String exp = c1.exportString();
        ModuleManager m3 = fresh(); ConfigManager c3 = new ConfigManager(dir, m3);
        check("import valid string", c3.importString(exp) && ((Sprint) m3.get("sprint").get()).keybind() == 340);
        check("import rejects junk", !c3.importString("hello") && !c3.importString("VEXX1:!!!notbase64"));

        c1.saveProfile("pvp setup"); 
        ModuleManager m4 = fresh(); ConfigManager c4 = new ConfigManager(dir, m4); c4.loadProfile("pvp setup");
        check("profile roundtrip + list", ((Sprint) m4.get("sprint").get()).isEnabled() && c4.listProfiles().contains("pvp setup"));
        boolean threw = false; try { c4.saveProfile("../evil"); } catch (IllegalArgumentException e) { threw = true; }
        check("profile name traversal rejected", threw);

        Files.writeString(dir.resolve("config.json"), "{ not json", StandardCharsets.UTF_8);
        ModuleManager m5 = fresh(); ConfigManager c5 = new ConfigManager(dir, m5);
        check("corrupt config -> defaults, .bad kept", !c5.load() && Files.exists(dir.resolve("config.json.bad")) && !((Sprint) m5.get("sprint").get()).isEnabled());

        Files.writeString(dir.resolve("config.json"), "{\"modules\":{\"sprint\":{\"enabled\":true,\"settings\":{\"Speed\":\"abc\",\"Flag\":true}},\"ghost\":{}}}", StandardCharsets.UTF_8);
        ModuleManager m6 = fresh(); new ConfigManager(dir, m6).load();
        Sprint s6 = (Sprint) m6.get("sprint").get();
        check("bad value keeps default, rest applies", s6.speed.get() == 1.0 && s6.flag.get() && s6.isEnabled());

        dev.vexx.client.core.Module clk = m1.get("autoclicker").get(); clk.setEnabled(true);
        check("singleplayer-only: blocked on server", !clk.isActive(env(false, false)));
        check("singleplayer-only: blocked even if 'permitted'", !clk.isActive(env(false, true)));
        check("singleplayer-only: active in singleplayer", clk.isActive(env(true, false)));

        dev.vexx.client.core.Module boom = m1.get("boom").get(); boom.setEnabled(true);
        check("throwing onEnable leaves module disabled", !boom.isEnabled());

        check("search by name/desc", m1.search("click").size() == 1 && m1.search("").size() == 3);
        check("multi-category listing", m1.inCategory(Category.HUD).contains(s) && m1.inCategory(Category.MOVEMENT).contains(s));
        boolean dup = false; try { m1.register(new Sprint()); } catch (IllegalStateException e) { dup = true; }
        check("duplicate id rejected", dup);

        EventBus bus = new EventBus(); int[] n = {0};
        Runnable off = bus.register(String.class, x -> n[0]++);
        bus.register(String.class, x -> { throw new RuntimeException("bad listener"); });
        bus.register(String.class, x -> n[0]++);
        bus.post("e"); check("bus: failing listener doesn't block others", n[0] == 2);
        off.run(); bus.post("e"); check("bus: unregister works", n[0] == 3);

        c1.resetAll(); check("resetAll restores defaults", !s.isEnabled() && s.keybind() == -1 && s.speed.get() == 1.0);
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}

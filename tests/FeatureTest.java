import dev.vexx.client.core.Module;
import dev.vexx.client.core.*;
import dev.vexx.client.game.*;
import dev.vexx.client.gui.*;
import dev.vexx.client.modules.*;
import dev.vexx.client.modules.combat.AimMath;
import dev.vexx.client.modules.visuals.LogoutSpots;
import dev.vexx.client.modules.visuals.Radar;
import dev.vexx.client.visual.Projector;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;

/** Tests for the combat, movement, overlay, camera and HUD modules added in stage 4. */
public class FeatureTest {
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }
    static final int SW = 1000, SH = 640;
    static String logo;

    /** Records everything a module asks the game to do. */
    static final class Rec implements PlayerActions {
        final List<String> log = new ArrayList<>();
        float yaw = Float.NaN, pitch = Float.NaN, step = 0.6f, flySpeed = -1;
        boolean sprint, flight;
        int attacks, swings;
        @Override public void attack(int id) { attacks++; log.add("attack " + id); }
        @Override public void swing() { swings++; }
        @Override public void setRotation(float y, float p) { yaw = y; pitch = p; }
        @Override public void setSprinting(boolean s) { sprint = s; }
        @Override public void setStepHeight(float b) { step = b; log.add("step " + b); }
        @Override public void setFlightAllowed(boolean a, float s) { flight = a; flySpeed = s; log.add("flight " + a + " " + s); }
    }

    static Target tgt(int id, Target.Kind k, double x, double z, String name) { return new Target(id, k, x, 64, z, 0.6f, 1.8f, name, 20f, 20f); }
    static GameSnapshot snap(boolean sp, long ms, double camX, float yaw, Target... ts) {
        return new GameSnapshot(true, sp, camX, 65.62, 0, yaw, 0f, 70f, camX, 64, 0, 144, 23, 6000, false, false, ms, List.of(ts));
    }
    static GameSnapshot snap(boolean sp, Target... ts) { return snap(sp, 1000, 0, 0f, ts); }
    static PlayerState ps(Keys keys, Target look, float cooldown, boolean permitted, boolean sneak, boolean creative, int food) {
        return new PlayerState(List.of(), List.of(), Map.of(), keys, look, sneak, creative, food, 20f, 20f, cooldown, "test", permitted);
    }
    static Keys attackKeys() { return new Keys(false, false, false, false, false, false, false, true, false); }
    static Keys forwardKeys() { return new Keys(true, false, false, false, false, false, false, false, false); }
    @SuppressWarnings("unchecked")
    static void set(Module m, String name, double v) {
        for (Setting<?> s : m.settings()) if (s.name.equals(name)) { ((Setting<Double>) s).set(v); return; }
        throw new NoSuchElementException(name);
    }
    @SuppressWarnings("unchecked")
    static void setBool(Module m, String name, boolean v) {
        for (Setting<?> s : m.settings()) if (s.name.equals(name)) { ((Setting<Boolean>) s).set(v); return; }
        throw new NoSuchElementException(name);
    }
    static Module mod(ModuleRegistry r, String id) { return r.manager.get(id).get(); }
    static void enable(ModuleRegistry r, String id) { mod(r, id).setEnabled(true); }
    static int diff(BufferedImage a, BufferedImage b) {
        int n = 0; for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) if (a.getRGB(x, y) != b.getRGB(x, y)) n++; return n;
    }
    static Preview2D fresh() throws Exception { Preview2D p = new Preview2D(SW, SH, logo); p.backdrop(); return p; }
    static BufferedImage frame(ModuleRegistry r, GameSnapshot g) throws Exception {
        Preview2D p = fresh(); r.frame.render(p, g, SW, SH); return p.img;
    }
    static boolean redish(int rgb) { return ((rgb >> 16) & 255) > 180 && ((rgb >> 8) & 255) < 140 && (rgb & 255) < 140; }
    static boolean hasText(Preview2D p, String s) { return p.texts.stream().anyMatch(t -> t.s().equals(s)); }

    static void repairs() {
        var reg = new dev.vexx.client.modules.ModuleRegistry();
        var p = new dev.vexx.client.visual.Projector(0, 0, 0, 0, 0, 70, 1000, 640); // looking towards +Z
        check("Repair: a point ahead has no edge marker", p.edgeTowards(0, 0, 10) == null);
        float[] right = p.edgeTowards(-5, 0, -1), below = p.edgeTowards(0, 0, -10);
        check("Repair: behind and to the right points at the right edge", right != null && Math.abs(right[0] - 1000) < 0.5f);
        check("Repair: directly behind points at the bottom", below != null && Math.abs(below[1] - 640) < 0.5f && Math.abs(below[0] - 500) < 0.5f);
        var theme = reg.visualTheme;
        var chosen = (dev.vexx.client.core.Setting.Mode) theme.settings().get(0);
        var wingColour = (java.util.function.Supplier<String>) () -> reg.manager.get("wings").orElseThrow().settings().stream()
                .filter(s -> s instanceof dev.vexx.client.core.Setting.Mode m && m.options.contains("Frost"))
                .map(s -> ((dev.vexx.client.core.Setting.Mode) s).get()).findFirst().orElse("?");
        String before = wingColour.get();
        theme.sync();
        check("Repair: starting up does not overwrite cosmetic colours", wingColour.get().equals(before));
        chosen.set("Frost");
        theme.sync();
        check("Repair: changing the theme in the settings colours the wings", wingColour.get().equals("Frost"));
        check("Repair: Visual Theme is a choice, not a switch", !theme.hasSwitch() && reg.logoutSpots.hasSwitch());
    }

    public static void main(String[] args) throws Exception {
        logo = args[0];

        repairs();

        // ================= angle maths =================
        {
            float[] z = AimMath.anglesTo(0, 0, 0, 0, 0, 5);
            check("aim: target straight ahead (+Z) is yaw 0, pitch 0", Math.abs(z[0]) < 0.01 && Math.abs(z[1]) < 0.01);
            float[] x = AimMath.anglesTo(0, 0, 0, -5, 0, 0);
            check("aim: target at -X is yaw 90", Math.abs(x[0] - 90) < 0.01);
            float[] up = AimMath.anglesTo(0, 0, 0, 0, 5, 5);
            check("aim: a target above gives a negative pitch (look up)", up[1] < -44 && up[1] > -46);
            check("aim: yaw wraps into -180..180", Math.abs(AimMath.wrap(370) - 10) < 0.001 && Math.abs(AimMath.wrap(-190) - 170) < 0.001);
            check("aim: approach takes the short way round the circle", Math.abs(AimMath.approach(350, 10, 5) - 355) < 0.001);
            check("aim: approach never overshoots", Math.abs(AimMath.approach(0, 3, 20) - 3) < 0.001);
        }

        // ================= Aim Assist =================
        {
            ModuleRegistry r = new ModuleRegistry();
            Module m = mod(r, "aim_assist");
            Target near = tgt(1, Target.Kind.HOSTILE, -0.5, 3, "Zombie"); // slightly to the -X side: needs positive yaw
            Rec a = new Rec();
            ((Tickable) m).tick(snap(true, near).withPlayer(ps(Keys.NONE, null, 1f, false, false, false, 20)), a);
            check("aim assist: does nothing unless attack is held (default setting)", Float.isNaN(a.yaw));
            ((Tickable) m).tick(snap(true, near).withPlayer(ps(attackKeys(), null, 1f, false, false, false, 20)), a);
            check("aim assist: turns toward the target, by no more than the speed limit", a.yaw > 0 && a.yaw <= 5.001f);
            Rec far = new Rec();
            ((Tickable) m).tick(snap(true, tgt(2, Target.Kind.HOSTILE, -3, 0.2, "Behind-left")).withPlayer(ps(attackKeys(), null, 1f, false, false, false, 20)), far);
            check("aim assist: ignores targets outside the view cone", Float.isNaN(far.yaw));
            Rec items = new Rec();
            ((Tickable) m).tick(snap(true, tgt(3, Target.Kind.ITEM, 0, 3, "Dirt")).withPlayer(ps(attackKeys(), null, 1f, false, false, false, 20)), items);
            check("aim assist: ignores dropped items and chests", Float.isNaN(items.yaw));
        }

        // ================= Trigger Bot =================
        {
            ModuleRegistry r = new ModuleRegistry();
            Module m = mod(r, "trigger_bot");
            Target t = tgt(7, Target.Kind.PLAYER, 0, 2.5, "Steve");
            Rec a = new Rec();
            ((Tickable) m).tick(snap(true, 1000, 0, 0f, t).withPlayer(ps(Keys.NONE, t, 1f, false, false, false, 20)), a);
            check("trigger bot: attacks the target under the crosshair", a.attacks == 1 && a.swings == 1 && a.log.get(0).equals("attack 7"));
            ((Tickable) m).tick(snap(true, 1020, 0, 0f, t).withPlayer(ps(Keys.NONE, t, 1f, false, false, false, 20)), a);
            check("trigger bot: respects the minimum delay", a.attacks == 1);
            ((Tickable) m).tick(snap(true, 1200, 0, 0f, t).withPlayer(ps(Keys.NONE, t, 0.4f, false, false, false, 20)), a);
            check("trigger bot: waits for the weapon to charge", a.attacks == 1);
            ((Tickable) m).tick(snap(true, 1300, 0, 0f, t).withPlayer(ps(Keys.NONE, t, 1f, false, false, false, 20)), a);
            check("trigger bot: attacks again once charged and the delay has passed", a.attacks == 2);
            Rec none = new Rec();
            ((Tickable) m).tick(snap(true, 5000, 0, 0f, t).withPlayer(ps(Keys.NONE, null, 1f, false, false, false, 20)), none);
            check("trigger bot: no target under the crosshair means no attack", none.attacks == 0);
            Rec reach = new Rec();
            Target faraway = tgt(8, Target.Kind.PLAYER, 0, 5, "Far");
            ((Tickable) m).tick(snap(true, 9000, 0, 0f, faraway).withPlayer(ps(Keys.NONE, faraway, 1f, false, false, false, 20)), reach);
            check("trigger bot: will not attack beyond its reach setting", reach.attacks == 0);
        }

        // ================= Auto Clicker =================
        {
            ModuleRegistry r = new ModuleRegistry();
            Module m = mod(r, "auto_clicker");
            set(m, "CPS", 10); set(m, "Variation", 0);
            Target t = tgt(4, Target.Kind.HOSTILE, 0, 2, "Zombie");
            Rec a = new Rec();
            PlayerState held = ps(attackKeys(), t, 1f, false, false, false, 20);
            ((Tickable) m).tick(snap(true, 1000, 0, 0f, t).withPlayer(held), a);
            ((Tickable) m).tick(snap(true, 1050, 0, 0f, t).withPlayer(held), a);
            check("auto clicker: first click is immediate, the next waits for the interval", a.swings == 1 && a.attacks == 1);
            ((Tickable) m).tick(snap(true, 1100, 0, 0f, t).withPlayer(held), a);
            check("auto clicker: 10 CPS clicks every 100 ms", a.swings == 2);
            Rec idle = new Rec();
            ((Tickable) m).tick(snap(true, 2000, 0, 0f, t).withPlayer(ps(Keys.NONE, t, 1f, false, false, false, 20)), idle);
            check("auto clicker: silent while attack is not held", idle.swings == 0);
        }

        // ================= Kill Aura =================
        {
            ModuleRegistry r = new ModuleRegistry();
            Module m = mod(r, "kill_aura");
            Target z = tgt(11, Target.Kind.HOSTILE, 0, 2, "Zombie");
            Rec a = new Rec();
            ((Tickable) m).tick(snap(true, z).withPlayer(ps(Keys.NONE, null, 1f, false, false, false, 20)), a);
            check("kill aura: hits the nearest hostile mob in range and faces it", a.attacks == 1 && a.log.get(0).equals("attack 11") && Math.abs(a.yaw) < 0.01);
            Rec pl = new Rec();
            ((Tickable) m).tick(snap(true, tgt(12, Target.Kind.PLAYER, 0, 2, "Steve")).withPlayer(ps(Keys.NONE, null, 1f, false, false, false, 20)), pl);
            check("kill aura: players are off by default", pl.attacks == 0);
            Rec out = new Rec();
            ((Tickable) m).tick(snap(true, tgt(13, Target.Kind.HOSTILE, 0, 10, "Far")).withPlayer(ps(Keys.NONE, null, 1f, false, false, false, 20)), out);
            check("kill aura: ignores targets out of range", out.attacks == 0);
            Rec cold = new Rec();
            ((Tickable) m).tick(snap(true, z).withPlayer(ps(Keys.NONE, null, 0.3f, false, false, false, 20)), cold);
            check("kill aura: turns but does not swing while the weapon is recharging", cold.attacks == 0 && !Float.isNaN(cold.yaw));
        }

        // ================= Restrictions (singleplayer / permitted servers only) =================
        {
            ModuleRegistry r = new ModuleRegistry();
            enable(r, "kill_aura"); enable(r, "trigger_bot"); enable(r, "step"); enable(r, "flight"); enable(r, "sprint");
            Target z = tgt(21, Target.Kind.HOSTILE, 0, 2, "Zombie");
            PlayerState plain = ps(forwardKeys(), z, 1f, false, false, false, 20);
            Rec server = new Rec();
            r.ticks.run(snap(false, z).withPlayer(plain), server);
            check("restriction: on a normal server combat, step and flight do nothing", server.attacks == 0 && Float.isNaN(server.yaw) && server.log.isEmpty());
            check("restriction: sprint is unrestricted and still works on a server", server.sprint);
            Rec permitted = new Rec();
            r.ticks.run(snap(false, z).withPlayer(ps(forwardKeys(), z, 1f, true, false, false, 20)), permitted);
            check("restriction: on a permitted server combat and step run", permitted.attacks >= 1 && permitted.log.contains("step 1.0"));
            check("restriction: flight stays off on a permitted server (singleplayer only)", permitted.log.stream().noneMatch(s -> s.startsWith("flight")));
            Rec solo = new Rec();
            r.ticks.run(snap(true, z).withPlayer(plain), solo);
            check("restriction: in singleplayer flight runs too", solo.log.stream().anyMatch(s -> s.startsWith("flight true")));
            Rec left = new Rec();
            r.ticks.run(snap(false, z).withPlayer(plain), left);
            check("restriction: leaving singleplayer undoes flight and step", left.log.contains("step NaN") && left.log.stream().anyMatch(s -> s.startsWith("flight false")));
            Rec title = new Rec();
            r.ticks.run(GameSnapshot.outOfWorld(1), title);
            check("restriction: nothing runs outside a world", title.log.isEmpty() && title.attacks == 0);
        }

        // ================= Tick runner safety =================
        {
            ModuleRegistry r = new ModuleRegistry();
            class Broken extends Module implements Tickable {
                int undone;
                Broken() { super("broken", "Broken", "Always throws.", Restriction.NONE, Category.MOVEMENT); }
                @Override public void tick(GameSnapshot g, PlayerActions a) { throw new IllegalStateException("boom"); }
                @Override public void deactivated(GameSnapshot g, PlayerActions a) { undone++; }
            }
            Broken b = new Broken();
            r.manager.register(b);
            b.setEnabled(true);
            Rec a = new Rec();
            r.ticks.run(snap(true), a);
            check("tick runner: a module that throws is switched off and cleaned up", !b.isEnabled() && b.undone == 1);
            enable(r, "sprint");
            r.ticks.run(snap(true).withPlayer(ps(forwardKeys(), null, 1f, false, false, false, 20)), a);
            check("tick runner: other modules keep running after one fails", a.sprint);
        }

        // ================= Sprint, Step, Flight =================
        {
            ModuleRegistry r = new ModuleRegistry();
            Tickable sp = (Tickable) mod(r, "sprint");
            Rec a = new Rec();
            sp.tick(snap(true).withPlayer(ps(forwardKeys(), null, 1f, false, true, false, 20)), a);
            check("sprint: not while sneaking", !a.sprint);
            sp.tick(snap(true).withPlayer(ps(forwardKeys(), null, 1f, false, false, false, 3)), a);
            check("sprint: not when too hungry to sprint", !a.sprint);
            sp.tick(snap(true).withPlayer(ps(Keys.NONE, null, 1f, false, false, false, 20)), a);
            check("sprint: not when standing still", !a.sprint);
            sp.tick(snap(true).withPlayer(ps(forwardKeys(), null, 1f, false, false, false, 20)), a);
            check("sprint: sprints when walking forward", a.sprint);
            Tickable fl = (Tickable) mod(r, "flight");
            Rec f = new Rec();
            fl.tick(snap(true), f);
            check("flight: allows flying at the configured speed", f.flight && Math.abs(f.flySpeed - 0.1f) < 0.0001f);
            fl.deactivated(snap(true).withPlayer(ps(Keys.NONE, null, 1f, false, false, true, 20)), f);
            check("flight: turning it off keeps flight in creative", f.flight && Math.abs(f.flySpeed - 0.05f) < 0.0001f);
            fl.deactivated(snap(true).withPlayer(ps(Keys.NONE, null, 1f, false, false, false, 20)), f);
            check("flight: turning it off removes flight in survival", !f.flight);
        }

        // ================= Permit list =================
        {
            Path dir = Files.createTempDirectory("vexx-permit");
            Path file = dir.resolve("sub").resolve("permitted.txt");
            PermitList p = new PermitList(file);
            check("permit list: starts empty", !p.contains("play.example.com") && p.all().isEmpty());
            check("permit list: toggling on permits it", p.toggle("  Play.Example.COM ") && p.contains("play.example.com"));
            PermitList again = new PermitList(file); again.load();
            check("permit list: survives a restart (and creates its folder)", again.contains("PLAY.example.com"));
            check("permit list: toggling again removes it", !p.toggle("play.example.com") && !p.contains("play.example.com"));
            PermitList empty = new PermitList(file); empty.load();
            check("permit list: removal is saved", !empty.contains("play.example.com"));
            check("permit list: blank and over-long names are refused", !p.toggle("   ") && !p.toggle("a".repeat(300)) && p.all().isEmpty());
            Files.writeString(file, "good.server\n\n   \n" + "x".repeat(400) + "\n");
            PermitList messy = new PermitList(file); messy.load();
            check("permit list: loading skips blank and over-long lines", messy.all().equals(List.of("good.server")));
        }

        // ================= Permit button in the GUI =================
        {
            ModuleRegistry r = new ModuleRegistry();
            ClickGui gui = new ClickGui(r.manager); gui.layout.set(ClickGui.PANELS);
            gui.setOpen(true);
            Preview2D pv = fresh();
            for (int i = 0; i < 40; i++) { pv = fresh(); gui.render(pv, SW, SH, 10, 10, 0.05f); }
            check("permit button: hidden when there is no server to permit", pv.texts.stream().noneMatch(t -> t.s().equals("Permit this server")));
            gui.permitLabel = () -> "Permit this server";
            pv = fresh(); gui.render(pv, SW, SH, 10, 10, 0.016f);
            boolean[] called = {false}; gui.onTogglePermit = () -> called[0] = true;
            var hdr = pv.texts.stream().filter(t -> t.s().equals("Theme")).findFirst().get();
            gui.mouseClicked(hdr.x() + 5, hdr.y() + 5, 0);
            pv = fresh(); gui.render(pv, SW, SH, 10, 10, 0.016f);
            var btn = pv.find("Permit this server");
            gui.mouseClicked(btn.x() + 5, btn.y() + 5, 0);
            check("permit button: shown when a label is supplied, and clicking it calls the hook", called[0]);
        }

        // ================= Smooth motion =================
        {
            ModuleRegistry r = new ModuleRegistry();
            ClickGui gui = new ClickGui(r.manager);
            gui.setOpen(true);
            Preview2D a = new Preview2D(1280, 380, logo); a.backdrop(); gui.render(a, 1280, 380, 5, 5, 0.03f);
            Preview2D b = new Preview2D(1280, 380, logo); b.backdrop(); gui.render(b, 1280, 380, 5, 5, 0.03f);
            float yFirst = 0, yLast = 0;
            for (var t : b.texts) { if (t.s().equals(Category.values()[0].displayName)) yFirst = t.y(); if (t.s().equals(Category.values()[Category.values().length - 1].displayName)) yLast = t.y(); }
            check("smooth: on opening the columns slide in one after another (the last one is lower than the first)", yLast > yFirst + 3);
            for (int i = 0; i < 60; i++) { Preview2D c = new Preview2D(1280, 380, logo); c.backdrop(); gui.render(c, 1280, 380, 5, 5, 0.03f); }
            Preview2D d = new Preview2D(1280, 380, logo); d.backdrop(); gui.render(d, 1280, 380, 5, 5, 0.03f);
            float f2 = 0, l2 = 0;
            for (var t : d.texts) { if (t.s().equals(Category.values()[0].displayName)) f2 = t.y(); if (t.s().equals(Category.values()[Category.values().length - 1].displayName)) l2 = t.y(); }
            check("smooth: once open every column lines up", Math.abs(f2 - l2) < 0.01f);
            // the wheel glides: the first frame after a scroll is part-way, later frames arrive
            Category big = Category.values()[0]; for (Category c : Category.values()) if (r.manager.inCategory(c).size() > r.manager.inCategory(big).size()) big = c;
            float colX = 0; for (var t : d.texts) if (t.s().equals(big.displayName)) colX = t.x();
            Preview2D e0 = new Preview2D(1280, 380, logo); e0.backdrop(); gui.render(e0, 1280, 380, colX + 20, 300, 0.016f);
            float before = 0; String probe = null;
            for (var t : e0.texts) if (t.y() > 240 && t.y() < 300 && Math.abs(t.x() - (colX + 2)) < 1) { probe = t.s(); before = t.y(); break; } // a row that is still on screen after the scroll (rows scrolled out of view are no longer drawn)
            gui.mouseScrolled(colX + 20, 300, -2);
            Preview2D e1 = new Preview2D(1280, 380, logo); e1.backdrop(); gui.render(e1, 1280, 380, colX + 20, 300, 0.016f);
            float first = before; for (var t : e1.texts) if (t.s().equals(probe) && Math.abs(t.x() - (colX + 2)) < 1) first = t.y();
            for (int i = 0; i < 80; i++) { Preview2D e = new Preview2D(1280, 380, logo); e.backdrop(); gui.render(e, 1280, 380, colX + 20, 300, 0.016f); }
            Preview2D e2 = new Preview2D(1280, 380, logo); e2.backdrop(); gui.render(e2, 1280, 380, colX + 20, 300, 0.016f);
            float last = before; for (var t : e2.texts) if (t.s().equals(probe) && Math.abs(t.x() - (colX + 2)) < 1) last = t.y();
            check("smooth: scrolling glides (first frame is part of the way, later frames arrive)", before - last > 5 && (before - first) < (before - last) * 0.6 && (before - first) > 0.01);
        }

        // ================= Column menu =================
        {
            ModuleRegistry r = new ModuleRegistry();
            ClickGui gui = new ClickGui(r.manager);
            check("columns: is the default layout", gui.layout.get().equals(ClickGui.COLUMNS));
            gui.setOpen(true);
            Preview2D pv = null;
            for (int i = 0; i < 40; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
            boolean allCats = true;
            for (Category c : Category.values()) allCats &= hasText(pv, c.displayName);
            check("columns: every category has its own column", allCats && hasText(pv, "Kill Aura") && hasText(pv, "Radar") && hasText(pv, "Keystrokes"));
            check("columns: shows how many modules are on in total", hasText(pv, "0 / " + r.manager.all().size() + " on"));
            var row = pv.find("Radar");
            gui.mouseClicked(1000, row.y() + 5, 0); gui.mouseReleased(); // far right of the row = the switch? click the name first
            Module radar = mod(r, "radar");
            gui.mouseClicked(row.x() + 150, row.y() + 5, 0); gui.mouseReleased();
            check("columns: clicking a module's switch turns it on", radar.isEnabled());
            for (int i = 0; i < 10; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
            var name = pv.find("Radar");
            gui.mouseClicked(name.x() + 5, name.y() + 5, 0); gui.mouseReleased();
            for (int i = 0; i < 10; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
            check("columns: clicking the name opens its settings inline", hasText(pv, "Keybind"));
            gui.mouseClicked(pv.find("Layout: Columns").x() + 5, pv.find("Layout: Columns").y() + 5, 0); gui.mouseReleased();
            for (int i = 0; i < 10; i++) { pv = new Preview2D(1280, 720, logo); pv.backdrop(); gui.render(pv, 1280, 720, 5, 5, 0.05f); }
            check("swap: the Layout button switches to the panel menu", gui.layout.get().equals(ClickGui.PANELS) && hasText(pv, "VEXX CLIENT"));
            gui.mouseClicked(pv.find("Columns").x() + 5, pv.find("Columns").y() + 5, 0); gui.mouseReleased();
            check("swap: and back to columns again", gui.layout.get().equals(ClickGui.COLUMNS));
            Setting<?> lay = null; for (Setting<?> st : gui.guiSettings()) if (st == gui.layout) lay = st;
            check("swap: the chosen layout is saved with the menu settings", lay != null);
        }

        // ================= Themes =================
        {
            List<String> names = Arrays.asList(Theme.names());
            check("themes: Vexx, Graphite, Eclipse, Amethyst and Custom are all selectable", names.containsAll(List.of("Vexx", "Graphite", "Eclipse", "Amethyst", "Custom")));
            Theme t = Theme.VEXX;
            int ar = t.accent() >> 16 & 255, ag = t.accent() >> 8 & 255, ab = t.accent() & 255;
            int br = t.background() >> 16 & 255, bg = t.background() >> 8 & 255, bb = t.background() & 255;
            check("themes: the default Vexx theme is black and grey (no colour cast)", Math.abs(ar - ag) < 12 && Math.abs(ag - ab) < 12 && br < 16 && Math.abs(br - bg) < 4 && Math.abs(bg - bb) < 4);
            check("themes: switching by name works and unknown names fall back to Vexx", Theme.byName("Eclipse") == Theme.ECLIPSE && Theme.byName("nonsense") == Theme.VEXX);
        }

        // ================= Overlays =================
        {
            BufferedImage base = frame(new ModuleRegistry(), snap(true));
            Target chest = tgt(31, Target.Kind.CHEST, 0, 5, "Chest");
            Target barrel = tgt(32, Target.Kind.STORAGE, 1, 5, "Barrel");
            Target steve = tgt(33, Target.Kind.PLAYER, 0, 5, "Steve");

            ModuleRegistry r = new ModuleRegistry(); enable(r, "storage_esp");
            check("storage ESP: draws chests and barrels in singleplayer", diff(base, frame(r, snap(true, chest, barrel))) > 100);
            check("storage ESP: ignores players", diff(base, frame(r, snap(true, steve))) == 0);
            check("storage ESP: silent on a server that is not permitted", diff(base, frame(r, snap(false, chest))) == 0);
            check("storage ESP: runs on a permitted server", diff(base, frame(r, snap(false, chest).withPlayer(ps(Keys.NONE, null, 1f, true, false, false, 20)))) > 100);

            ModuleRegistry rc = new ModuleRegistry(); enable(rc, "storage_esp");
            ((dev.vexx.client.core.Setting.Mode) mod(rc, "storage_esp").settings().get(0)).set("Chests only");
            check("storage ESP, chests only: draws chests but not barrels", diff(base, frame(rc, snap(true, chest))) > 100 && diff(base, frame(rc, snap(true, barrel))) == 0);

            ModuleRegistry rh = new ModuleRegistry(); enable(rh, "hitbox_visualiser");
            check("hitbox visualiser: outlines players and mobs, not chests", diff(base, frame(rh, snap(true, steve))) > 100 && diff(base, frame(rh, snap(true, chest))) == 0);

            ModuleRegistry ra = new ModuleRegistry(); enable(ra, "attack_indicator");
            GameSnapshot half = snap(true).withPlayer(ps(Keys.NONE, null, 0.5f, false, false, false, 20));
            check("attack indicator: shows while the weapon recharges", diff(base, frame(ra, half)) > 50);
            check("attack indicator: hides when fully charged", diff(base, frame(ra, snap(true).withPlayer(ps(Keys.NONE, null, 1f, false, false, false, 20)))) == 0);

            ModuleRegistry rr = new ModuleRegistry(); enable(rr, "radar");
            Target ahead = tgt(41, Target.Kind.HOSTILE, 0, 10, "Ahead");
            Target left = tgt(42, Target.Kind.HOSTILE, -10, 0, "Left");
            var rad = (dev.vexx.client.hud.HudModule) mod(rr, "radar");
            rad.posX.set((SW - 100 - 10) / (double) (SW - 100) * 100.0); rad.posY.set(10.0 / (SH - 100) * 100.0); // the old top-right corner
            Preview2D rp = fresh(); rr.hud.render(rp, snap(true, ahead, left), SW, SH, false);
            BufferedImage img = rp.img;
            check("radar: a mob straight ahead is drawn above the centre", redish(img.getRGB(940, 50)));
            check("radar: a mob on the -X side (right when facing +Z) is drawn right of the centre", redish(img.getRGB(949, 60)));
            check("radar: the centre of the radar is empty of mob dots", !redish(img.getRGB(940, 60)));
            double[] rel = Radar.relative(snap(true, 1000, 0, 90f), tgt(1, Target.Kind.PLAYER, -10, 0, "x"));
            check("radar: turning to face -X puts a target at -X straight ahead", Math.abs(rel[0]) < 0.001 && rel[1] < -9.99);
            double[] back = Radar.relative(snap(true), tgt(2, Target.Kind.PLAYER, 0, -10, "x"));
            check("radar: a target behind appears below the centre", back[1] > 9.99);
            ModuleRegistry rf = new ModuleRegistry(); enable(rf, "radar");
            check("radar: is a movable HUD element with position settings", mod(rf, "radar") instanceof dev.vexx.client.hud.HudModule h
                    && h.settings().stream().anyMatch(s -> s.name.equals("Position X")) && h.settings().stream().anyMatch(s -> s.name.equals("Position Y")));
        }

        // ================= Logout spots =================
        {
            ModuleRegistry r = new ModuleRegistry();
            LogoutSpots ls = (LogoutSpots) mod(r, "logout_spots");
            Target steve = tgt(51, Target.Kind.PLAYER, 10, 0, "Steve");
            ls.track(snap(true, 1000, 0, 0f, steve));
            check("logout spots: nothing recorded while the player is still in view", ls.spots().isEmpty());
            ls.track(snap(true, 2000, 0, 0f));
            check("logout spots: a nearby player who vanishes is recorded where they were", ls.spots().size() == 1 && ls.spots().get(0).name().equals("Steve") && ls.spots().get(0).x() == 10);
            ls.track(snap(true, 3000, 0, 0f, tgt(99, Target.Kind.PLAYER, 12, 3, "Steve")));
            check("logout spots: the spot is removed when the same player is seen again", ls.spots().isEmpty());

            LogoutSpots far = (LogoutSpots) mod(new ModuleRegistry(), "logout_spots");
            far.track(snap(true, 1000, 0, 0f, tgt(1, Target.Kind.PLAYER, 80, 0, "Distant")));
            far.track(snap(true, 2000, 0, 0f));
            check("logout spots: players who vanish far away are not recorded", far.spots().isEmpty());

            LogoutSpots tp = (LogoutSpots) mod(new ModuleRegistry(), "logout_spots");
            tp.track(snap(true, 1000, 0, 0f, tgt(1, Target.Kind.PLAYER, 10, 0, "Alex")));
            tp.track(snap(true, 2000, 500, 0f));
            check("logout spots: you teleporting away is not mistaken for everyone logging out", tp.spots().isEmpty());

            LogoutSpots ex = (LogoutSpots) mod(new ModuleRegistry(), "logout_spots");
            set(ex, "Keep for", 1);
            ex.track(snap(true, 1000, 0, 0f, tgt(1, Target.Kind.PLAYER, 10, 0, "Alex")));
            ex.track(snap(true, 2000, 0, 0f));
            ex.track(snap(true, 30_000, 0, 0f));
            boolean keptYoung = ex.spots().size() == 1;
            ex.track(snap(true, 70_000, 0, 0f));
            check("logout spots: spots expire after the keep time", keptYoung && ex.spots().isEmpty());

            ModuleRegistry rd = new ModuleRegistry(); enable(rd, "logout_spots");
            BufferedImage base = frame(new ModuleRegistry(), snap(true));
            frame(rd, snap(true, 1000, 0, 0f, tgt(1, Target.Kind.PLAYER, 0, 8, "Alex")));
            BufferedImage withSpot = frame(rd, snap(true, 2000, 0, 0f));
            check("logout spots: the marker and the label are drawn", diff(base, withSpot) > 100);
        }

        // ================= Zoom and FOV =================
        {
            ModuleRegistry r = new ModuleRegistry();
            long t = 0, step = 16_000_000L;
            check("fov: untouched, the vanilla value passes straight through", Math.abs(r.fov.apply(70f, t) - 70f) < 0.001);
            enable(r, "custom_fov"); set(mod(r, "custom_fov"), "FOV", 110);
            t += step;
            check("custom FOV: replaces the vanilla value", Math.abs(r.fov.apply(70f, t) - 110f) < 0.001);
            mod(r, "custom_fov").setEnabled(false);
            enable(r, "zoom");
            float last = 70f, first = 0;
            for (int i = 0; i < 300; i++) { t += step; last = r.fov.apply(70f, t); if (i == 0) first = last; }
            check("zoom: eases in rather than snapping", first > 40f && first < 70f);
            check("zoom: settles at vanilla FOV divided by the zoom amount", Math.abs(last - 17.5f) < 0.2f);
            mod(r, "zoom").setEnabled(false);
            for (int i = 0; i < 300; i++) { t += step; last = r.fov.apply(70f, t); }
            check("zoom: switching it off returns to normal", Math.abs(last - 70f) < 0.1f);
            t += 60_000_000_000L; // a long pause (alt-tab)
            enable(r, "zoom");
            float afterPause = r.fov.apply(70f, t);
            check("zoom: a long pause does not jump the view", afterPause > 60f);
        }

        // ================= HUD modules =================
        {
            ModuleRegistry r = new ModuleRegistry();
            for (String id : new String[]{"armour_hud", "potion_hud", "totem_counter", "crystal_counter", "inventory_counter", "nearby_players", "target_hud", "keystrokes", "speed_display"}) enable(r, id);
            Target steve = new Target(61, Target.Kind.PLAYER, 0, 64, 4, 0.6f, 1.8f, "Steve", 12f, 20f);
            PlayerState p = new PlayerState(
                    List.of(new ItemInfo("Helmet", "Netherite Helmet", 300, 407), new ItemInfo("Chest", "Elytra", 100, 432)),
                    List.of(new EffectInfo("Speed", 1, 1250), new EffectInfo("Strength", 0, 400)),
                    Map.of("totem", 3, "crystal", 64, "inventory_used", 12), Keys.NONE, steve, false, false, 20, 20f, 20f, 1f, "t", false);
            GameSnapshot g = snap(true, 1000, 0, 0f, steve,
                    new Target(62, Target.Kind.PLAYER, 20, 64, 0, 0.6f, 1.8f, "Alex", 20f, 20f),
                    new Target(63, Target.Kind.PLAYER, 5, 64, 0, 0.6f, 1.8f, "Bob", 20f, 20f)).withPlayer(p);
            Preview2D pv = fresh(); r.hud.render(pv, g, SW, SH, false);
            check("armour HUD: shows each piece as a percentage", hasText(pv, "74%") && hasText(pv, "23%"));
            check("potion HUD: roman-numeral level above I and the time left", hasText(pv, "1:02") && hasText(pv, "0:20") && pv.texts.stream().anyMatch(t -> t.s().equals("Speed II")) && pv.texts.stream().anyMatch(t -> t.s().equals("Strength")));
            check("totem and crystal counters show how many you carry", hasText(pv, "3") && hasText(pv, "64"));
            check("inventory counter shows used slots out of 36", hasText(pv, "12/36"));
            check("target HUD: name, health and distance of the crosshair target", hasText(pv, "Steve") && hasText(pv, "12/20") && pv.texts.stream().anyMatch(t -> t.s().startsWith("4.") || t.s().startsWith("3.")));
            int bob = pv.texts.stream().filter(t -> t.s().equals("Bob")).mapToInt(t -> (int) t.y()).findFirst().orElse(-1);
            int alex = pv.texts.stream().filter(t -> t.s().equals("Alex")).mapToInt(t -> (int) t.y()).findFirst().orElse(-1);
            check("nearby players: listed nearest first with distances", bob >= 0 && alex > bob && hasText(pv, "5m") && hasText(pv, "20m"));

            mod(r, "armour_hud").settings().stream().filter(s -> s.name.equals("Show")).findFirst().ifPresent(s -> ((Setting.Mode) s).set("Points"));
            pv = fresh(); r.hud.render(pv, g, SW, SH, false);
            check("armour HUD: points mode shows durability left out of the maximum", hasText(pv, "300/407"));

            // target HUD memory: still shown shortly after looking away, gone after that
            GameSnapshot away1 = snap(true, 2500, 0, 0f).withPlayer(ps(Keys.NONE, null, 1f, false, false, false, 20));
            pv = fresh(); r.hud.render(pv, away1, SW, SH, false);
            check("target HUD: still shows the target for a moment after looking away", hasText(pv, "Steve"));
            GameSnapshot away2 = snap(true, 5000, 0, 0f).withPlayer(ps(Keys.NONE, null, 1f, false, false, false, 20));
            pv = fresh(); r.hud.render(pv, away2, SW, SH, false);
            check("target HUD: disappears after that", !hasText(pv, "Steve"));
            pv = fresh(); r.hud.render(pv, away2, SW, SH, true);
            check("target HUD: still appears in the HUD editor so it can be moved", hasText(pv, "Steve"));

            // keystrokes
            GameSnapshot idle = snap(true).withPlayer(ps(Keys.NONE, null, 1f, false, false, false, 20));
            GameSnapshot w = snap(true).withPlayer(ps(forwardKeys(), null, 1f, false, false, false, 20));
            ModuleRegistry rk = new ModuleRegistry(); enable(rk, "keystrokes");
            BufferedImage a = frame(rk, idle), b = frame(rk, w);
            Preview2D kp = fresh(); rk.hud.render(kp, idle, SW, SH, false);
            check("keystrokes: draws the keys, and pressing W changes how it looks", hasText(kp, "W") && hasText(kp, "SPACE") && hasText(kp, "LMB") && diff(a, b) > 30);
            float[] kb = ((dev.vexx.client.hud.HudModule) mod(rk, "keystrokes")).bounds();
            check("keystrokes: sits fully on screen", kb[0] >= 0 && kb[1] >= 0 && kb[0] + kb[2] <= SW && kb[1] + kb[3] <= SH && kb[2] > 20);

            // speed display
            ModuleRegistry rs = new ModuleRegistry(); enable(rs, "speed_display");
            GameSnapshot s1 = new GameSnapshot(true, true, 0, 65, 0, 0, 0, 70, 0, 64, 0, 60, 0, 0, false, false, 1000, List.of());
            GameSnapshot s2 = new GameSnapshot(true, true, 0, 65, 0, 0, 0, 70, 1, 64, 0, 60, 0, 0, false, false, 1100, List.of());
            pv = fresh(); rs.hud.render(pv, s1, SW, SH, false);
            pv = fresh(); rs.hud.render(pv, s2, SW, SH, false);
            check("speed display: moving 1 block in 100 ms eases toward 10 blocks per second", hasText(pv, "2.5 b/s"));
            GameSnapshot jump = new GameSnapshot(true, true, 0, 65, 0, 0, 0, 70, 500, 64, 0, 60, 0, 0, false, false, 1200, List.of());
            pv = fresh(); rs.hud.render(pv, jump, SW, SH, false);
            check("speed display: a teleport does not show a silly speed", hasText(pv, "0.0 b/s"));
        }

        // ================= Hole ESP, crosshair, time, counters =================
        {
            BufferedImage base = frame(new ModuleRegistry(), snap(true));
            Target hole = new Target(-1, Target.Kind.HOLE, 0, 64, 4, 1f, 0.1f, "Hole", -1f, -1f);
            ModuleRegistry r = new ModuleRegistry(); enable(r, "hole_esp");
            check("hole ESP: draws holes in singleplayer", diff(base, frame(r, snap(true, hole))) > 50);
            check("hole ESP: silent on a server that is not permitted", diff(base, frame(r, snap(false, hole))) == 0);
            ModuleRegistry r2 = new ModuleRegistry(); enable(r2, "player_esp");
            check("hole markers are not drawn by the player ESP", diff(base, frame(r2, snap(true, hole))) == 0);

            ModuleRegistry rc = new ModuleRegistry(); enable(rc, "custom_crosshair");
            BufferedImage img = frame(rc, snap(true));
            check("crosshair: drawn around the screen centre, centre gap left empty", diff(base, img) > 20 && img.getRGB(500, 320) == base.getRGB(500, 320));
            GameSnapshot aim = snap(true).withPlayer(ps(Keys.NONE, tgt(1, Target.Kind.HOSTILE, 0, 3, "Z"), 1f, false, false, false, 20));
            BufferedImage hit = frame(rc, aim);
            int px = hit.getRGB(500, 320 - 3 - 3);
            check("crosshair: turns red while aiming at a target", redish(px));
            ((Setting.Mode) mod(rc, "custom_crosshair").settings().stream().filter(s -> s.name.equals("Style")).findFirst().get()).set("Dot");
            check("crosshair: dot style fills the centre", frame(rc, snap(true)).getRGB(500, 320) != base.getRGB(500, 320));

            dev.vexx.client.modules.visuals.TimeChanger tc = (dev.vexx.client.modules.visuals.TimeChanger) mod(new ModuleRegistry(), "time_changer");
            check("time changer: off passes the real time through", tc.apply(1234) == 1234);
            tc.setEnabled(true); set(tc, "Time", 18000);
            check("time changer: on shows the chosen time", tc.apply(1234) == 18000);

            ModuleRegistry rk = new ModuleRegistry(); enable(rk, "obsidian_counter"); enable(rk, "anchor_counter");
            PlayerState pst = new PlayerState(List.of(), List.of(), Map.of("obsidian", 128, "anchor", 7), Keys.NONE, null, false, false, 20, 20f, 20f, 1f, "t", false);
            Preview2D pv = fresh(); rk.hud.render(pv, snap(true).withPlayer(pst), SW, SH, false);
            check("obsidian and anchor counters show the counts", hasText(pv, "128") && hasText(pv, "7"));
        }

        // ================= Registry overview =================
        {
            ModuleRegistry r = new ModuleRegistry();
            Set<String> ids = new HashSet<>();
            for (Module m : r.manager.all()) ids.add(m.id);
            check("registry: every new module is registered", ids.containsAll(List.of("aim_assist", "trigger_bot", "auto_clicker", "kill_aura", "sprint", "step", "flight",
                    "storage_esp", "hitbox_visualiser", "attack_indicator", "radar", "logout_spots", "zoom", "custom_fov",
                    "armour_hud", "potion_hud", "keystrokes", "target_hud", "totem_counter", "crystal_counter", "inventory_counter", "nearby_players", "speed_display")));
            boolean allRestricted = true;
            for (String id : List.of("aim_assist", "trigger_bot", "auto_clicker", "kill_aura", "step"))
                if (mod(r, id).restriction != Module.Restriction.PERMITTED_ONLY) allRestricted = false;
            check("registry: every automation module is limited to singleplayer or permitted servers", allRestricted && mod(r, "flight").restriction == Module.Restriction.SINGLEPLAYER_ONLY);
            for (Category c : Category.values()) {
                System.out.println("  " + c + ": " + r.manager.inCategory(c).size() + " modules");
            }
            boolean none = true;
            for (Category c : Category.values()) if (r.manager.inCategory(c).isEmpty()) none = false;
            check("registry: no category is empty", none);
        }

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        if (fails != 0) System.exit(1);
    }
}

package dev.vexx.client.modules;

import dev.vexx.client.core.HookDependent;
import dev.vexx.client.core.HookStatus;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.ModuleManager;
import dev.vexx.client.core.PlayEnvironment;
import dev.vexx.client.game.SnapshotNeeds;
import dev.vexx.client.hud.HudManager;
import dev.vexx.client.modules.camera.CustomFov;
import dev.vexx.client.modules.camera.FovController;
import dev.vexx.client.modules.camera.Zoom;
import dev.vexx.client.modules.combat.AimAssist;
import dev.vexx.client.modules.combat.AutoClicker;
import dev.vexx.client.modules.combat.KillAura;
import dev.vexx.client.modules.combat.TriggerBot;
import dev.vexx.client.modules.hud.ArmourHud;
import dev.vexx.client.modules.hud.CrystalCounter;
import dev.vexx.client.modules.hud.InventoryCounter;
import dev.vexx.client.modules.hud.Keystrokes;
import dev.vexx.client.modules.hud.NearbyPlayers;
import dev.vexx.client.modules.hud.PotionHud;
import dev.vexx.client.modules.hud.TargetHud;
import dev.vexx.client.modules.hud.TotemCounter;
import dev.vexx.client.modules.movement.Flight;
import dev.vexx.client.modules.movement.SpeedDisplay;
import dev.vexx.client.modules.movement.Sprint;
import dev.vexx.client.modules.movement.Step;
import dev.vexx.client.modules.visuals.AttackIndicator;
import dev.vexx.client.modules.visuals.HitboxVisualiser;
import dev.vexx.client.modules.visuals.LogoutSpots;
import dev.vexx.client.modules.visuals.Radar;
import dev.vexx.client.modules.visuals.StorageEsp;
import dev.vexx.client.modules.hud.AnchorCounter;
import dev.vexx.client.modules.hud.ObsidianCounter;
import dev.vexx.client.modules.visuals.CustomCrosshair;
import dev.vexx.client.modules.visuals.CustomModels;
import dev.vexx.client.modules.visuals.ParticleAura;
import dev.vexx.client.modules.visuals.ParticleTrail;
import dev.vexx.client.modules.visuals.WeatherEffects;
import dev.vexx.client.modules.visuals.ColourGrading;
import dev.vexx.client.modules.visuals.Wings;
import dev.vexx.client.modules.visuals.CustomCape;
import dev.vexx.client.modules.visuals.Afterimages;
import dev.vexx.client.modules.visuals.AuraRings;
import dev.vexx.client.modules.visuals.VisualTheme;
import dev.vexx.client.modules.visuals.Emotes;
import dev.vexx.client.modules.visuals.HitEffects;
import dev.vexx.client.modules.visuals.SkyAtmosphere;
import dev.vexx.client.modules.visuals.HoleEsp;
import dev.vexx.client.modules.visuals.TimeChanger;
import dev.vexx.client.modules.hud.Coordinates;
import dev.vexx.client.modules.hud.CpsDisplay;
import dev.vexx.client.modules.hud.DirectionHud;
import dev.vexx.client.modules.hud.FpsCounter;
import dev.vexx.client.modules.hud.PingDisplay;
import dev.vexx.client.modules.hud.Watermark;
import dev.vexx.client.modules.visuals.CustomSkies;
import dev.vexx.client.modules.visuals.EntityEsp;
import dev.vexx.client.modules.visuals.Fullbright;
import dev.vexx.client.modules.visuals.Nametags;
import dev.vexx.client.modules.visuals.PlayerEsp;
import dev.vexx.client.modules.visuals.Tracers;

/** Creates every implemented module. Only modules that actually work are registered here. */
public final class ModuleRegistry {
    public final ModuleManager manager = new ModuleManager();
    public final HudManager hud = new HudManager(manager);
    public final FrameRenderer frame = new FrameRenderer(manager, hud);
    public final Fullbright fullbright = new Fullbright();
    public final CustomSkies skies = new CustomSkies();
    public final TickRunner ticks = new TickRunner(manager);
    public final FovController fov;
    public final TimeChanger timeChanger = new TimeChanger();
    public final CustomModels customModels = new CustomModels();
    public VisualTheme visualTheme;
    public final Nametags nametags = new Nametags();
    public final CpsDisplay cps = new CpsDisplay();
    public final AttackIndicator attackIndicator = new AttackIndicator();
    public final LogoutSpots logoutSpots = new LogoutSpots();
    public final Radar radar = new Radar();
    public final CustomCrosshair crosshair = new CustomCrosshair();
    public final SkyAtmosphere atmosphere = new SkyAtmosphere();
    public final HitEffects hitEffects = new HitEffects();
    public final Emotes emotes = new Emotes();

    /**
     * What world data the active modules need right now. Called every frame, so it is a plain loop with no
     * allocation unless something is actually scanning.
     */
    public SnapshotNeeds needs(PlayEnvironment env) {
        int storage = 0;
        boolean holes = false;
        for (Module m : manager.all()) {
            if (!(m instanceof ScanUser u) || !m.isActive(env)) continue;
            storage = Math.max(storage, u.storageRange());
            holes |= u.needsHoles();
        }
        return storage == 0 && !holes ? SnapshotNeeds.NONE : new SnapshotNeeds(storage, holes);
    }

    /**
     * Tells the hook tracker which hooks something is waiting on right now. Call once per frame. Out of a world
     * nothing is waiting, so the wait restarts when the player joins one.
     */
    public void updateHooks(HookStatus hooks, boolean inWorld) {
        for (Module m : manager.all()) {
            if (!(m instanceof HookDependent d)) continue;
            if (inWorld && m.isEnabled()) hooks.expect(d.hook());
            else hooks.clearExpectation(d.hook());
        }
    }

    public final dev.vexx.client.modules.visuals.FakeBase fakeBase = new dev.vexx.client.modules.visuals.FakeBase();

    public ModuleRegistry() {
        Zoom zoom = new Zoom();
        CustomFov customFov = new CustomFov();
        fov = new FovController(customFov, zoom);
        manager.register(new AimAssist());
        manager.register(new TriggerBot());
        manager.register(new AutoClicker());
        manager.register(new KillAura());
        manager.register(new HitboxVisualiser());
        manager.register(attackIndicator);
        manager.register(new Sprint());
        manager.register(new Step());
        manager.register(new Flight());
        manager.register(new StorageEsp());
                manager.register(radar);
        manager.register(logoutSpots);
        manager.register(new HoleEsp());
        manager.register(crosshair);
        crosshair.yieldChargeBarTo(attackIndicator::isEnabled);
        attackIndicator.keepBelow(() -> crosshair.isEnabled() ? crosshair.reach() : 0);
        manager.register(customModels);
        ParticleAura particleAura = new ParticleAura();
        ParticleTrail particleTrail = new ParticleTrail();
        manager.register(particleAura);
        manager.register(particleTrail);
        manager.register(new WeatherEffects());
        manager.register(new ColourGrading());
        Wings wings = new Wings();
        CustomCape cape = new CustomCape();
        manager.register(wings);
        manager.register(cape);
        manager.register(new Afterimages());
        manager.register(atmosphere);
        AuraRings auraRings = new AuraRings();
        manager.register(auraRings);
        manager.register(hitEffects);
        manager.register(visualTheme = new VisualTheme(wings, cape, particleAura, name -> {
            particleTrail.setTheme(name);
            auraRings.theme.set(name);
            hitEffects.theme.set(name);
            atmosphere.look.set(VisualTheme.skyFor(name));
        }));
        manager.register(emotes);
        fakeBase.occupied = () -> manager.all().stream()
                .filter(m -> m.isEnabled() && m instanceof dev.vexx.client.hud.HudModule)
                .map(m -> ((dev.vexx.client.hud.HudModule) m).bounds()).toList();
        manager.register(fakeBase);
        manager.register(timeChanger);
        manager.register(new ObsidianCounter());
        manager.register(new AnchorCounter());
        manager.register(zoom);
        manager.register(customFov);
        manager.register(new SpeedDisplay());
        manager.register(new ArmourHud());
        manager.register(new PotionHud());
        manager.register(new Keystrokes());
        manager.register(new TargetHud());
        manager.register(new TotemCounter());
        manager.register(new CrystalCounter());
        manager.register(new InventoryCounter());
        manager.register(new NearbyPlayers());
        manager.register(fullbright);
        manager.register(skies);
        manager.register(new PlayerEsp());
        manager.register(new EntityEsp());
        manager.register(new Tracers());
        manager.register(nametags);
        manager.register(new Watermark());
        manager.register(new FpsCounter());
        manager.register(cps);
        manager.register(new PingDisplay());
        manager.register(new Coordinates());
        manager.register(new DirectionHud());
    }
}

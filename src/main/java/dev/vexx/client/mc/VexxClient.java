package dev.vexx.client.mc;

// NOT COMPILED here. Names and descriptors were checked against the Yarn 1.21.11 mappings (tools/yarn_check.py, tools/mixin_check.py).

import dev.vexx.client.core.ConfigManager;
import dev.vexx.client.util.Profiler;
import dev.vexx.client.core.HookStatus;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.PermitList;
import dev.vexx.client.core.PlayEnvironment;
import dev.vexx.client.modules.camera.FovController;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.gui.ClickGui;
import dev.vexx.client.gui.LoadingScreen;
import dev.vexx.client.modules.ModuleRegistry;
import dev.vexx.client.modules.hud.Watermark;
import dev.vexx.client.modules.visuals.CustomSkies;
import dev.vexx.client.visual.SkyDirector;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import org.lwjgl.glfw.GLFW;

/** Fabric entrypoint: wires the tested Vexx core into the running game. */
public final class VexxClient implements ClientModInitializer {
    private static final System.Logger LOG = System.getLogger("VexxClient");
    private static ModuleRegistry registry;
    private static ClickGui gui;
    private static ConfigManager config;
    private static PermitList permits;
    private static SkyDirector sky;
    private static final LoadingScreen LOADING = new LoadingScreen();
    private static long lastHudNanos = System.nanoTime();

    private boolean openKeyWasDown;
    private final Map<String, Boolean> moduleKeyWasDown = new HashMap<>();

    @Override
    public void onInitializeClient() {
        registry = new ModuleRegistry();
        sky = new SkyDirector(registry.skies, registry.timeChanger);
        gui = new ClickGui(registry.manager);
        config = new ConfigManager(FabricLoader.getInstance().getConfigDir().resolve("vexxclient"), registry.manager);
        config.registerSettings("gui", gui.guiSettings());
        config.afterApply(registry.visualTheme::noteLoaded);
        config.load();
        McBaseWorld baseWorld = new McBaseWorld();
        registry.fakeBase.connect(baseWorld, baseWorld, FabricLoader.getInstance().getConfigDir().resolve("vexxclient").resolve("bases"));
        permits = new PermitList(FabricLoader.getInstance().getConfigDir().resolve("vexxclient").resolve("permitted_servers.txt"));
        permits.load();
        gui.permitLabel = VexxClient::permitLabel;
        gui.onTogglePermit = () -> {
            String id = currentServer(MinecraftClient.getInstance());
            if (id != null) permits.toggle(id);
        };
        gui.onOpenHudEditor = () -> MinecraftClient.getInstance().setScreen(new HudEditorScreen(registry));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        // Hit Effects only watches your own attacks; PASS leaves the attack exactly as it was.
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient() && player == MinecraftClient.getInstance().player && entity instanceof net.minecraft.entity.LivingEntity) {
                registry.hitEffects.hit(entity.getX(), entity.getY() + entity.getHeight() * 0.6, entity.getZ());
            }
            return net.minecraft.util.ActionResult.PASS;
        });
        HudRenderCallback.EVENT.register(this::onHud);
        // Colour grading goes first in the HUD stack, so the hotbar and hearts are drawn on top of it.
        registry.frame.underHudSeparately = true;
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addFirst(net.minecraft.util.Identifier.of("vexxclient", "colour_grade"),
                (context, tickCounter) -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (mc.options.hudHidden || mc.world == null) return;
                    registry.frame.renderUnderHud(new McRenderer(context), context.getScaledWindowWidth(), context.getScaledWindowHeight());
                });
        net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.BEFORE_TRANSLUCENT.register(c -> WorldCosmeticRenderer.render(c, registry));
        ClientLifecycleEvents.CLIENT_STOPPING.register(c -> saveConfig());
        LOG.log(System.Logger.Level.INFO, "VEXX Client " + build() + " loaded with " + registry.manager.all().size() + " modules");
    }

    // ---- accessors for mixins ----
    public static SkyDirector sky() { return sky; }
    /** Used by the in-game tests (src/gametest). */
    public static ModuleRegistry registry() { return registry; }
    public static ClickGui gui() { return gui; }
    public static FovController fov() { return registry == null ? null : registry.fov; }
    public static boolean hidesVanillaCrosshair() { return registry != null && registry.crosshair.isEnabled(); }

    /** From MouseMixin. Only presses in the world count, not clicks in menus. */
    public static void mousePressed(int button) {
        if (registry != null && MinecraftClient.getInstance().currentScreen == null) registry.cps.press(button, System.currentTimeMillis());
    }

    /** How many vanilla name tags were left off because VEXX labels that creature. For the in-game tests. */
    public static volatile int vanillaNamesHidden;

    /** True when Nametags is drawing its own label for this creature right now. */
    public static boolean labelsEntity(net.minecraft.entity.Entity entity) {
        if (registry == null) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || entity == mc.player || mc.options.hudHidden) return false; // our labels are part of the HUD layer
        if (!(entity instanceof net.minecraft.entity.LivingEntity) || !entity.isAlive() || !registry.nametags.isActive(environment(mc))) return false;
        boolean player = entity instanceof net.minecraft.entity.player.PlayerEntity;
        boolean mob = entity instanceof net.minecraft.entity.mob.MobEntity;
        double distance = mc.player.getCameraPosVec(1f).distanceTo(entity.getBoundingBox().getCenter());
        if (!registry.nametags.labels(player, mob, distance)) return false;
        vanillaNamesHidden++;
        return true;
    }

    /** The environment Vexx modules are gated on, read from the live game. */
    private static PlayEnvironment environment(MinecraftClient mc) {
        String server = currentServer(mc);
        return new Env(mc.isInSingleplayer(), server != null && permits != null && permits.contains(server));
    }

    /** True when Custom Models is on and allowed here, and a player this far away is drawn by it instead of the game. */
    public static boolean replacesVanillaPlayer(double distance) {
        if (registry == null) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.options.hudHidden) return false; // the custom characters are part of the HUD layer
        return registry.customModels.isActive(environment(mc)) && registry.customModels.replaces(distance);
    }
    /** How many times the account cape was suppressed, for the in-game tests. */
    public static volatile int ownCapeHidden;

    /** True for your own player while Custom Cape is on. */
    public static boolean replacesOwnCape(Object entity) {
        if (registry == null || entity != MinecraftClient.getInstance().player) return false;
        boolean on = registry.manager.get("custom_cape").map(Module::isEnabled).orElse(false);
        if (on) ownCapeHidden++;
        return on;
    }

    /** True for the overworld; Sky Mod and Time Changer leave the Nether, the End and custom dimensions alone. */
    public static boolean isOverworld(net.minecraft.world.World world) {
        return world != null && "overworld".equals(world.getRegistryKey().getValue().getPath());
    }

    public static PermitList permits() { return permits; }

    /** Address of the multiplayer server we are on, or null in singleplayer / on the title screen. */
    private static String currentServer(MinecraftClient mc) {
        if (mc.world == null || mc.isInSingleplayer() || mc.getCurrentServerEntry() == null) return null;
        return mc.getCurrentServerEntry().address;
    }

    private static String permitLabel() {
        String id = currentServer(MinecraftClient.getInstance());
        if (id == null) return null;
        return permits.contains(id) ? "Remove permission for this server" : "Permit this server";
    }

    /** Frames in which an emote pose was applied to the player model. For the in-game tests. */
    public static volatile int emoteFrames;

    /** Called from PlayerEntityModelMixin after the game has posed a player model. */
    public static void applyEmote(net.minecraft.client.render.entity.model.BipedEntityModel<?> model,
                                  net.minecraft.client.render.entity.state.PlayerEntityRenderState state) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (registry == null || mc.player == null || state.id != mc.player.getId()) return;
        long now = System.currentTimeMillis();
        // the player's own motion, not the eased limb swing, so the arms drop as soon as you set off or jump
        boolean moving = Math.hypot(mc.player.getX() - mc.player.lastX, mc.player.getZ() - mc.player.lastZ) > 0.02
                || Math.abs(mc.player.getY() - mc.player.lastY) > 0.02;
        float w = registry.emotes.weight(now, moving);
        if (w <= 0f) return;
        var p = registry.emotes.pose(now);
        model.rightArm.pitch += (p.rightPitch() - model.rightArm.pitch) * w;
        model.rightArm.yaw += (p.rightYaw() - model.rightArm.yaw) * w;
        model.rightArm.roll += (p.rightRoll() - model.rightArm.roll) * w;
        model.leftArm.pitch += (p.leftPitch() - model.leftArm.pitch) * w;
        model.leftArm.yaw += (p.leftYaw() - model.leftArm.yaw) * w;
        model.leftArm.roll += (p.leftRoll() - model.leftArm.roll) * w;
        model.head.pitch += p.headPitch() * w;
        model.head.roll += p.headRoll() * w;
        emoteFrames++;
    }

    public static LoadingScreen loading() { return LOADING; }
    /** Opens the Vexx menu. The Right Shift poll and the in-game tests both go through here. */
    public static void openMenu(MinecraftClient mc) {
        if (gui == null) return;
        gui.setOpen(true);
        mc.setScreen(new VexxScreen(gui));
    }

    public static ConfigManager config() { return config; }

    public static void saveConfig() { if (config != null) config.save(); }

    private record Env(boolean singleplayer, boolean permitted) implements PlayEnvironment {
        @Override public boolean isSingleplayer() { return singleplayer; }
        @Override public boolean isExplicitlyPermitted() { return permitted; }
    }

    private static boolean down(long window, int key) { return GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS; }

    private static final int[] BASE_KEYS = {GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT,
            GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN, GLFW.GLFW_KEY_HOME};
    private final boolean[] baseKeyWasDown = new boolean[BASE_KEYS.length];

    /** Fake Base's optional movement keys: one step per press, only while playing. */
    private void baseKeys(MinecraftClient mc, boolean playing) {
        var base = registry.fakeBase;
        boolean use = playing && base.isEnabled() && base.keys.get();
        for (int i = 0; i < BASE_KEYS.length; i++) {
            boolean now = use && net.minecraft.client.util.InputUtil.isKeyPressed(mc.getWindow(), BASE_KEYS[i]);
            if (now && !baseKeyWasDown[i]) {
                switch (i) {
                    case 0 -> base.move(1, 0);
                    case 1 -> base.move(-1, 0);
                    case 2 -> base.move(0, -1);
                    case 3 -> base.move(0, 1);
                    case 4 -> base.raise(1);
                    case 5 -> base.raise(-1);
                    default -> base.turn(1);
                }
            }
            baseKeyWasDown[i] = now;
        }
    }

    private void onTick(MinecraftClient mc) {
        long tp = Profiler.begin(), ta = tp != 0L ? Profiler.beginAlloc() : 0L;
        try { onTickInner(mc); } finally { Profiler.end("client tick (all of Vexx)", tp, ta); }
    }

    private void onTickInner(MinecraftClient mc) {
        // Swap the plain vanilla title screen for the VEXX one (the VEXX screen extends it, so it is not swapped again).
        if (mc.currentScreen != null && mc.currentScreen.getClass() == net.minecraft.client.gui.screen.TitleScreen.class) mc.setScreen(new VexxTitleScreen());
        long window = mc.getWindow().getHandle();

        boolean open = down(window, ClickGui.OPEN_KEY);
        if (open && !openKeyWasDown && mc.currentScreen == null) openMenu(mc);
        openKeyWasDown = open;
        // If something else took the screen away (death screen, a disconnect, another mod), the menu must not stay open behind it.
        if (gui.isOpen() && mc.currentScreen == null) gui.setOpen(false);

        if (mc.currentScreen == null) {
            for (Module m : registry.manager.all()) {
                if (m.keybind() >= 0) {
                    boolean now = down(window, m.keybind());
                    if (now && !moduleKeyWasDown.getOrDefault(m.id, false)) m.keyPressed();
                    moduleKeyWasDown.put(m.id, now);
                }
                if (m.altKeybind() >= 0) {
                    boolean now = down(window, m.altKeybind());
                    if (now && !moduleKeyWasDown.getOrDefault(m.id + "#2", false)) m.altKeyPressed();
                    moduleKeyWasDown.put(m.id + "#2", now);
                }
            }
        }
        baseKeys(mc, mc.currentScreen == null && mc.player != null);
        registry.visualTheme.sync();
        if (mc.world != spotsWorld) {
            spotsWorld = mc.world;
            registry.logoutSpots.reset();
        }

        if (mc.player != null && mc.world != null) {
            GameSnapshot g = McGameView.snapshot(mc, 1f, false, false);
            registry.ticks.run(g, new McActions(mc));
        } else {
            registry.ticks.run(GameSnapshot.outOfWorld(System.currentTimeMillis()), new McActions(mc));
        }

        if (mc.player != null && mc.world != null) spawnParticles(mc);

        ClientPlayerEntity player = mc.player;
        if (player != null) {
            switch (registry.fullbright.update(player.hasStatusEffect(StatusEffects.NIGHT_VISION))) {
                case ADD -> player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 1_000_000, 0, false, false, false));
                case REMOVE -> player.removeStatusEffect(StatusEffects.NIGHT_VISION);
                case NONE -> { }
            }
        }
    }

    private Object spotsWorld;
    private final java.util.List<dev.vexx.client.visual.ParticleRequest> particleBuffer = new java.util.ArrayList<>();
    /** Lifetime counters for the tests: particles asked for by modules and particles handed to the game. */
    public static volatile int particlesRequested, particlesSpawned;

    /** Cosmetic modules ask for particles; this turns the requests into real Minecraft particles (client side only). */
    private void spawnParticles(MinecraftClient mc) {
        boolean any = false;
        GameSnapshot g = null;
        for (Module m : registry.manager.all()) {
            if (!(m instanceof dev.vexx.client.visual.ParticleSource src) || !m.isEnabled()) continue;
            if (g == null) g = McGameView.snapshot(mc, 1f, false, false);
            if (!m.isActive(g)) continue;
            src.emit(g, particleBuffer);
            any = true;
        }
        if (!any) return;
        particlesRequested += particleBuffer.size();
        boolean playerUnderSky = mc.world.isSkyVisible(mc.player.getBlockPos().up());
        for (var q : particleBuffer) {
            if (q.needsSky() && (!playerUnderSky || !mc.world.isSkyVisible(net.minecraft.util.math.BlockPos.ofFloored(q.x(), q.y(), q.z())))) continue;
            net.minecraft.particle.ParticleEffect effect = switch (q.kind()) {
                case DUST -> new net.minecraft.particle.DustParticleEffect(q.color() & 0xFFFFFF, q.scale());
                case END_ROD -> net.minecraft.particle.ParticleTypes.END_ROD;
                case SNOWFLAKE -> net.minecraft.particle.ParticleTypes.SNOWFLAKE;
                case WATER -> net.minecraft.particle.ParticleTypes.FALLING_WATER;
                case ENCHANT -> net.minecraft.particle.ParticleTypes.ENCHANT;
            };
            mc.particleManager.addParticle(effect, q.x(), q.y(), q.z(), q.vx(), q.vy(), q.vz());
            particlesSpawned++;
        }
        particleBuffer.clear();
    }

    private void onHud(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden) return;
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastHudNanos) / 1_000_000_000f);
        lastHudNanos = now;

        registry.updateHooks(HookStatus.GLOBAL, mc.world != null);
        McRenderer r = new McRenderer(context);
        int w = context.getScaledWindowWidth(), h = context.getScaledWindowHeight();
        boolean freeMouse = mc.currentScreen == null;
        long window = mc.getWindow().getHandle();
        boolean left = freeMouse && GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean right = freeMouse && GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;

        if (!(mc.currentScreen instanceof HudEditorScreen)) {
            // Work out what world data is actually needed before scanning for it.
            String server = currentServer(mc);
            boolean permitted = server != null && permits != null && permits.contains(server);
            PlayEnvironment env = new Env(mc.isInSingleplayer(), permitted);
            long sp = Profiler.begin(), sa = sp != 0L ? Profiler.beginAlloc() : 0L;
            GameSnapshot g = McGameView.snapshot(mc, tickCounter.getTickProgress(true), left, right, registry.needs(env));
            Profiler.end("hud frame: world snapshot", sp, sa);
            long fp = Profiler.begin(), fa = fp != 0L ? Profiler.beginAlloc() : 0L;
            // the charge bar the vanilla crosshair would have drawn, if the player has it set to show there
            registry.crosshair.chargeBarWanted(mc.options.getAttackIndicator().getValue() == net.minecraft.client.option.AttackIndicator.CROSSHAIR
                    && mc.options.getPerspective().isFirstPerson());
            registry.frame.render(r, g, w, h);
            Profiler.end("hud frame: overlays + HUD", fp, fa);
        }
        // Let the menu finish its closing animation after its screen has gone.
        if (!(mc.currentScreen instanceof VexxScreen) && gui.isVisible()) {
            long gp = Profiler.begin(), ga = gp != 0L ? Profiler.beginAlloc() : 0L;
            gui.render(r, w, h, -10000, -10000, dt);
            Profiler.end("menu frame (closing animation)", gp, ga);
        }
    }

    /** Version and commit of this JAR, for the log and the loading screen. */
    public static String build() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("vexxclient")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse(Watermark.VERSION);
    }
}

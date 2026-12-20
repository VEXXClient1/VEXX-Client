# VEXX Client

Fabric client mod for Minecraft 1.21.11. Work in progress: see `STATUS.md` for exactly what is built and tested.

## Layout

```
src/main/java/dev/vexx/client/
  core/    Module, Setting, Category, ModuleManager, EventBus, ConfigManager, PlayEnvironment   (no Minecraft imports)
  gui/     ClickGui, Theme, Renderer (drawing interface)                                       (no Minecraft imports)
  visual/  SkyPreset, EspStyle, Projector, Overlay                                             (no Minecraft imports)
  game/    GameSnapshot, Target (one frame of game data)                                       (no Minecraft imports)
  hud/     HudModule, HudManager, CpsCounter                                                   (no Minecraft imports)
  modules/ ModuleRegistry, FrameRenderer, visuals/*, hud/*                                     (no Minecraft imports)
  util/    ColorUtil, Smooth                                                                   (no Minecraft imports)
  mc/      VexxClient (entrypoint), McRenderer, McGameView, VexxScreen, HudEditorScreen    (UNCOMPILED)
  mixin/   ClientWorldMixin, SplashOverlayMixin                                                (UNCOMPILED)
tests/     CoreTest, GuiTest, ModuleTest, FeatureTest, ModelTest, PerfTest, SkyTest, GateTest, Preview2D (Java2D renderer used for tests and docs/*.png)
```

The engine-independent packages are compiled and tested without Minecraft. The Minecraft-facing layer (`mc/`, `mixin/`)
is written but has never been compiled; read `docs/MINECRAFT_API_NOTES.md` before the first build.

## Test (no Minecraft needed)

    ./tests/run.sh        # needs a JDK 21 and a Gson jar (set GSON=/path/to/gson.jar)

## Build the mod

Verify the versions in `gradle.properties` against https://fabricmc.net/develop, then:

    gradle build          # needs network access to maven.fabricmc.net and Mojang
    # JAR: build/libs/vexx-client-1.0.0.jar

## Rules the client follows

- Modules that draw through walls, and modules that automate gameplay, declare `SINGLEPLAYER_ONLY` or `PERMITTED_ONLY` and are inactive elsewhere
  (`Module.isActive`). No anti-cheat bypasses, no stealth features.
- Config saves atomically; a corrupt config is set aside as `config.json.bad` and defaults load.

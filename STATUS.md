# VEXX Client: status (latest)

## Verified on GitHub Actions (run 50754260144, last green)
- BUILT: Loom 1.15.5 / Java 21 / Yarn 1.21.11+build.6 / Loader 0.20.1 / Fabric API 0.141.7+1.21.11. JAR = artifact `vexx-client-jar`.
- REAL GAME (Fabric client gametest, real Minecraft 1.21.11 under xvfb with CPU OpenGL): all checks pass, including
  - 42 modules registered; all 8 mixin handlers present; sky/fov/time/crosshair hooks ran
  - menu: opens/closes with real Right Shift / Escape, 20 rapid cycles, real mouse click toggles a module (and back), mouse wheel, typing in search finds Flight
  - every category in the panel layout; both layouts at 854x480, 1280x720, 1920x1080, 2560x1440 (screenshots reviewed)
  - 4 sky presets differ from vanilla and from each other; Lightning flashes; Time Changer (noon vs midnight)
  - Custom Models: a second player added to the world is replaced by the VEXX model (screenshot reviewed)
  - HUD editor opens/closes; all HUD elements on
  - config save/load round trip; each of 42 modules on/off with no exception; all modules on with menu open, no crash
- The game log has no VEXX or mixin warnings or errors. Remaining log errors are the CI machine (no sound card, narrator, anisotropic option set by the test).
- Unit tests (engine-independent code): tests/run.sh passes.

## NOT verified
- Real GPU frame rates (CI is software rendering; fps there is capped and meaningless). No before/after in-game performance numbers exist.
- Whether each module's gameplay effect works (Combat helpers etc. were only enabled/disabled with no exception, not exercised against mobs or players).
- Multiplayer / DonutSMP behaviour, sound.
- Time Changer sun/moon position (angle calibration reports false); sky colour part works.
- Fog/horizon and cloud hooks apply but were not measured.
- Radar's default position can overlap the top-right counters when everything is enabled together.
- Menu slide/animation smoothness is judged by code and still frames only.

# Older notes (written before the first successful build; versions below are superseded by the section above)

# VEXX Client: build status

Legend
- TESTED: compiled and run in this environment (plain Java, no Minecraft). 458 automated checks in 10 suites (`tests/run.sh`).
- NAME-CHECKED: every Minecraft class, method, descriptor and field the code names was compared against the real Yarn 1.21.11 mapping files
  (`tools/yarn_check.py`, `tools/mixin_check.py`). This proves the names exist with those exact signatures. It does NOT prove the code compiles or behaves.
- UNCOMPILED: written, but never built, because Minecraft and Fabric cannot be downloaded in the session this was written in.
- TODO: not started.

**There is still no JAR, and the project has still never been built.** `maven.fabricmc.net` and `meta.fabricmc.net` are refused by this session's
network settings. What changed this round: `github.com` IS reachable, which gave me the real Yarn mappings, Fabric's official 1.21.11 template and Fabric API's
sources. So the names are now verified and the build setup is Fabric's own, but only a real build can prove it compiles.
`BUILD.md` says how to get it built (GitHub Actions, no command line needed).

Versions (`gradle.properties`) are copied from Fabric's official template for 1.21.11: Loom 1.20-SNAPSHOT (plugin `net.fabricmc.fabric-loom-remap`), Loader 0.20.1,
Fabric API 0.141.7+1.21.11, Gradle 9.9.4 (the official wrapper is now in the project). Yarn is `1.21.11+build.+` (the last Yarn release is build 6).
If the snapshot Loom is unavailable, the workflow's fallback job retries with Loom 1.14 / Loader 0.18.1 / Fabric API 0.139.5.

## Engine-independent logic (TESTED)

| Area | Status |
|---|---|
| Core: modules, settings, categories, events, config (atomic save, corrupt-file recovery, profiles, import/export, reset) | TESTED |
| Singleplayer / permitted-world gate for restricted modules | TESTED |
| Click GUI: layout, search, toggles, sliders, dropdowns, colour picker, keybinds, hover text, scale, animations | TESTED |
| Theme switching: Vexx (black and grey, default), Graphite, Eclipse, Amethyst and Custom colours, saved in the config | TESTED |
| Column menu (a column per category, inline settings, search, bottom bar) and swapping to the panel menu, saved in config | TESTED |
| "Edit HUD layout" button and typing-state hook | TESTED |
| Rounded-rectangle geometry for the in-game renderer (compared against Java2D) | TESTED |
| World-to-screen projection | TESTED |
| Branding: name VEXX Client, mod id `vexxclient`, new metallic V logo (mod icon, loading screen, menu header, HUD watermark) | DONE |
| Loading screen (V logo, title, animated silver bar, version, fade-out) | TESTED (rendered preview) |
| HUD system: movable elements, drag editor (clamped on screen), saved positions | TESTED |
| Error handling: a module that throws while drawing is disabled and logged, the rest keep running | TESTED |

## Modules implemented (43)

"Logic" = tested here with fake game data. "In-game wiring" = the Minecraft side, never compiled.
Restricted = only runs in singleplayer or on a server you have explicitly permitted (button in the menu).

| Module | Category | Restriction | Logic | In-game wiring |
|---|---|---|---|---|
| Aim Assist, Trigger Bot, Auto Clicker, Kill Aura | Combat | singleplayer / permitted | TESTED | UNCOMPILED (`McActions`) |
| Hitbox Visualiser | Combat | singleplayer / permitted | TESTED | UNCOMPILED |
| Attack Indicators | Combat | none | TESTED | UNCOMPILED |
| Totem Counter, Target HUD | Combat / HUD | none | TESTED | UNCOMPILED |
| Crystal Counter | Crystals and Anchors / HUD | none | TESTED | UNCOMPILED |
| Sprint | Movement | none | TESTED | UNCOMPILED |
| Step | Movement | singleplayer / permitted | TESTED | UNCOMPILED |
| Flight | Movement | singleplayer only | TESTED | UNCOMPILED |
| Movement Speed Display | Movement / HUD | none | TESTED | UNCOMPILED |
| Fullbright | Visuals | none | TESTED | UNCOMPILED |
| Sky Mod (was Custom Skies; module id unchanged so old configs load) | Visuals | none | TESTED (colours, animation, lightning safety, settings, config) | NAME-CHECKED, UNCOMPILED (`SkyRenderingMixin`, `FogRendererMixin`, `WorldRendererMixin`; zenith, horizon, clouds, sunrise glow) |
| Player ESP, Entity ESP, Tracers, Nametags, Radar | Visuals | singleplayer / permitted | TESTED (pixel checks, gate) | UNCOMPILED |
| Storage ESP, Chest ESP | Visuals | singleplayer / permitted | TESTED | UNCOMPILED (block-entity scan) |
| Logout Spots | Donut SMP / Visuals | singleplayer / permitted | TESTED | UNCOMPILED |
| Hole ESP | Crystals and Anchors | singleplayer / permitted | TESTED | UNCOMPILED (`HoleScanner`) |
| Obsidian Counter, Anchor Counter | Crystals and Anchors / HUD | none | TESTED | UNCOMPILED |
| Custom Crosshair | Visuals | none | TESTED | UNCOMPILED (`InGameHudMixin` hides vanilla) |
| Time Changer | Visuals | none | TESTED (`TimeTest`: colours, stars, angle calibration) | NAME-CHECKED, UNCOMPILED (same sky hook; sun and moon angles are self-calibrating and UNVERIFIED) |
| Custom Models (12 characters, right-click for a gallery with pictures) | Visuals | singleplayer / permitted | TESTED (3D drawing, gallery, walking) | NAME-CHECKED, UNCOMPILED (`EntityRenderManagerMixin` skips the game's own model for other players while on) |
| Zoom, Custom FOV | Animations and Camera | none | TESTED | UNCOMPILED (`GameRendererMixin`, guessed signature) |
| Armour HUD, Potion HUD, Keystrokes, Inventory Counter, Nearby Player Display | HUD / Donut SMP | none | TESTED | UNCOMPILED |
| Watermark, FPS, CPS, Ping, Coordinates, Direction | HUD | none | TESTED | UNCOMPILED |

Every module that draws players, mobs or boxes through walls (the eight above, plus Storage ESP, Chest ESP and Hole ESP) is limited to
singleplayer or a server you permitted. This is tested through the real frame pipeline: on a non-permitted server they draw nothing, and
removing a permit stops them on the next frame. Purely informational HUD elements and the crosshair work everywhere.

There is no anti-cheat bypass, hiding or server exploitation anywhere. One thing to know: Auto Clicker has a "Variation" setting that
randomises click timing. It is only reachable in singleplayer or permitted worlds, and it is unchanged from before this update. Restricted modules are switched off by the
module gate on any server you have not permitted, and the gate is tested.

## Sky Mod (Sunset, Aurora, Nebula, Lightning)

TESTED (`SkyTest`, 34 checks, plus a rendered contact sheet in `docs/skies_contact_sheet.png`):
- Four scene presets that hold one look and drift slowly, plus the five classic time-of-day presets. All nine are in a right-click gallery.
- The scene presets are clearly different from each other (closest pair: average colour distance 54 of 441), and none uses a bright neon colour.
- Lightning is deterministic, strikes are at least 2.4 s apart, the test allows at most 3 flashes in any one second and the most it ever saw in a simulated 30 minutes was 2, and it can be switched off
  entirely ("Lightning flashes"). Aurora, Nebula and Sunset never flash (biggest change between two 60 FPS frames: 2 of 765).
- Settings: Intensity, Transition speed, Animation speed, Saturation, Brightness, Lightning flashes, Flash strength. All save and load; a config saved before this update still loads.
- Transitions are the same speed at 30, 60, 144 and 240 FPS.

How it reaches the screen in 1.21.11 (NAME-CHECKED, not run): the game fills a `SkyRenderState` each frame from its environment attributes. `SkyRenderingMixin`
rewrites the sky colour, sunrise/sunset glow, star brightness and the sun/moon/star angles right after the game fills it, so it never has to name an attribute.
`FogRendererMixin` changes the fog colour (which shades the horizon) in clear overworld air only. `WorldRendererMixin` changes the cloud colour.
Not changed: the sun and moon textures, rain, the End and the Nether (Sky Mod only touches the overworld).
Not verified: whether the game's colour values carry an alpha byte (the code keeps the game's alpha), and whether the fog colour is the colour the horizon really uses.
`src/gametest` runs the real game in CI and fails if any preset does not visibly change the rendered sky (see BUILD.md); that has not run yet.

Category names in the panel layout no longer truncate.

## Hook self-check (TESTED, `HookTest`)

Each mixin reports every time the game runs it. If Sky Mod, Zoom, Custom FOV, Time Changer or Custom Crosshair has been on for 4 seconds in a world and the
game has never run its hook, that module's settings show an amber "Not connected" note instead of silently doing nothing. This cannot tell you a hook
runs but changes the wrong thing (see Time Changer in the API notes), only that it never runs.

## Minecraft integration (UNCOMPILED)

Fabric entrypoint, Right Shift open/close, module keybinds, `VexxScreen`, `HudEditorScreen`, `McRenderer`,
`McGameView` (player state, inventory counts, storage scan), `McActions`, loading-screen mixin, sky/fog/cloud mixins, entity mixin, FOV mixin, crosshair mixin, permit-server button, `fabric.mod.json`, mixin config.
All 22 mixin targets and every field accessor match the Yarn files exactly. The mixin config is `required: false`, so a mismatch logs instead of crashing the game.
Fixed this round because the Yarn files showed they would not compile: `click.x()/y()`, `input.key()`, `input.codepoint()` (no stable Yarn names) are replaced by `Mouse.getScaledX/Y`, `getKeycode()`, `asString()`.
Removed because the Yarn files showed they were dead: `ClientWorldMixin` (`getSkyColor` is gone) and `WorldTimeMixin` (`getTimeOfDay` is not declared on the class it targeted).
The loading-screen mixin is now in its own `vexxclient.splash.mixins.json` marked `required: false`, so a wrong field name there should be logged instead of stopping the game from launching. That behaviour is the intended Mixin behaviour but has not been run.

## Not started (TODO)

Needs game hooks I cannot verify without Minecraft, so they are not in the menu: Criticals, Crystal and Obsidian
optimisers, Safe Anchor, AutoTrap, No Slow, Inventory Move, Freelook and Freecam, Elytra Helper, Custom Fog, Weather
Changer, Block and Entity Highlight, Shaders, World Colour, Shulker Preview, Item Value, hand and swing animations,
Viewmodel Editor, Motion Blur, custom clouds. Gradle/Loom version numbers are also unverified.

## Custom Models: how it works and its limits

* The 3D engine (`models/`) is plain Java: boxes are rotated, shaded, culled, depth-sorted and filled. Tested by drawing pictures and counting pixels.
* In the game the characters are drawn as an overlay on top of other players, like the ESP modules, and a character is drawn even when a wall is in the way
  (which is why the module is limited to singleplayer and permitted servers).
* NEW: while the module is on and allowed, `EntityRenderManagerMixin` makes the game skip its own model for other players inside the module's range, so only the custom character
  shows. NAME-CHECKED, not run. Players outside the range keep the normal look. Press F1 (hide HUD) and the custom characters go away and the normal players come back.
* It is still not a true model swap: the characters do not take part in the game's depth buffer, lighting, armour, held items or skins. Doing that needs the entity renderer's
  real sources, and cannot be tested without running the game.
* Your own character is not replaced (only other players).

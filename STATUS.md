# VEXX Client: status (latest)

## Final quality pass (branch `visual-polish`, not merged into main)
Tested commit 3c51647, CI run 52298673480: 428 in-game PASS, 0 FAIL; 697 unit PASS. Large-base stress test 33.6 -> 4.7 to 7.0 ms of CPU per frame. Module descriptions dock outside the lists. Third-party schematics have not been rendered in a running game; real hardware FPS not measured.

## Performance pass, redesign and Fake Base (branch `visual-polish`, not merged into main)
Final tested commit: 01cdef4, CI run 52210079921: all jobs passed, 407 in-game PASS, 0 FAIL. Unit tests 687 PASS, 0 FAIL.

- Wings gallery menu frame 9.80 -> 1.09 ms, Trail 7.16 -> 0.89 ms (plus about 0.2 to 0.3 ms of vertex writing, timed separately).
- Fake Base: render-only preview; reads .litematic and saved layouts from config/vexxclient/bases. A JAR may also carry layouts under assets/vexxclient/bases with an index.txt; none are in this repository.
- Stress test of 89,180 blocks costs 33.6 ms per frame: large builds are not cheap.
- Not tested: real GPU FPS, multiplayer, shaders, normal launcher, third-party schematics in a running game.

## Visual quality update (previous round) (branch `visual-polish`, not merged into main)
Final tested commit: 7c37b98, CI run 52041584235: build, checks and in-game jobs passed, 386 in-game PASS lines, 0 FAIL. Local unit tests: 636 PASS, 0 FAIL.

Added:
- Live 3D previews (mannequin with the real cosmetic geometry) for Wings, Custom Cape, Particle Trail, Particle Aura, Aura Rings, Hit Effects and Visual Theme.
- Custom Cape: patterns Plain, Striped, Gradient, Checker, Chevron, Emblem and colour themes. It hides your account cape while on.
- Particle Trail: Ribbon, Twin, Comet, Sparkle, Shards, Footsteps, with colour, size, spacing, height, time and opacity settings.
- Particle Aura: Orbit, Halo, Helix, Embers, Constellation, Vortex.
- Wings: Feathered or Blade, colours, size, flap, unfold speed, when to show, opacity, front view. Smooth unfold and fold.
- Visual Theme module: one card sets the colours of six cosmetics and picks a sky look. It switches nothing on.

Tested in game: every card of the cape, wings, trail, aura, aura rings, hit effects and theme galleries is clicked with the real mouse and checked. Trail and aura colour cards each give different paint in the world (6 of 6). Screenshots reviewed.

History: run 52038075870 had 162 PASS and 30 FAIL and was cut short by a Fabric gametest network-synchroniser crash. The card failures were the test clicking the wrong place (the menu reported card positions before GUI scaling to the test). Fixed in 0e33f1d.

Known weak spots:
- A gallery that is open costs much more CPU than the normal menu: Wings about 9.8 ms per frame (1.9 MB allocated per frame), Trail about 7.2 ms (1.4 MB), against about 1.1 ms for the menu alone. Not optimised yet.
- Obsidian and Graphite auras are faint against grass. Sparkle, Shards and Footsteps trails are small and sparse. Cape colour themes look similar from a distance.
- The trail colour screenshots were taken after the trail had gone, so they do not show it. The trail colour check rests on the recorded world geometry.
- Elytra is not handled by the cape or wings. Cosmetics are visible only on your own client.
- Not tested: real GPU frame rate (CI renders in software), shaders, multiplayer, the release JAR in a normal launcher.

CPU time inside Vexx code per tick/frame (CI runner): idle 51 us, every module on 648 us. World cosmetics drawn together: about 0.2 to 0.9 ms per frame.

CI changes on this branch: the workflow reports compile errors as annotations and publishes the JAR with the screenshots to the `ci-screenshots` branch.

# Earlier rounds (historical; the section above supersedes anything that conflicts)

Everything below was measured on GitHub Actions in the real Minecraft 1.21.11 client (Fabric client gametest, software OpenGL under xvfb). Screenshots: branch `ci-screenshots`.

## Fully working (evidence: 180 passing in-game checks in run 51178987393, screenshots reviewed)
Note on the count: the earlier figure of 144 came from run 51006806520. Run 51178987393 (commit c4f9fd6) has 180 because the new phases added combat (9), DonutSMP (11), sky follows time of day (4) and sliders/colour picker/every setting (12) = 36 checks (144 + 36 = 180). 180 is the current number; 144 was the previous round. Run 51181895711 (docs-only commit) had its in-game job pass too; its `checks` job failed only because downloading gson from Maven Central returned HTTP 429, so that download now retries.
- Build: Loom 1.15.5, Java 21, Yarn 1.21.11+build.6, Loader 0.20.1, Fabric API 0.141.7+1.21.11. JAR = artifact `vexx-client-jar`.
- 42 modules register; each turns on and off with no exception; all on at once with the menu open for 120 frames; 6000-tick session with everything on.
- Menu: real Right Shift / Escape, 20 rapid cycles, real mouse click toggles, wheel scroll, search, every category, both layouts at 854x480 / 1280x720 / 1920x1080 / 2560x1440.
- Menu animation measured per tick: opens to 95% in 4-5 ticks with no overshoot or going backwards; closes to 0 in under 8 ticks; no menu left on screen afterwards (854x480 and 1920x1080).
- Sky Mod: 4 presets change the real sky; transitions glide (largest one-tick colour step 13 of a 58 colour distance); Lightning flashes.
- Time Changer: the game's own sun/moon/star angles were read at 11 times of day and the formula reproduces them (worst error 0.001 rad). In game, sunrise (23000), noon (6000), sunset (12000) and midnight (18000) give the same angles as the game itself, and the pictures show the sun at the horizon at sunset, the moon and stars at night.
- Fog: the fog colour hook changes the real fog colour for all 4 presets (found and fixed: open air reports submersion type NONE in 1.21.11, the old check never matched).
- Clouds: the cloud colour hook runs in the real game and recolours clouds for all 4 presets (clouds had to be switched on in the test world; the picture shows sunset-coloured clouds).
- Custom Models: another player is replaced by the VEXX robot model (screenshot).
- HUD: all 18 elements (Radar is now one of them) draw in the editor; no element overlaps another at 854x480, 1280x720, 1920x1080; real mouse click selects, real arrow keys nudge, R resets, real mouse drag moves; positions save and load; elements shrink on small GUI scales.
- Config save/load round trip (modules, settings, HUD positions).
- Stability: 6000 ticks (5 minutes of game time), heap after GC flat at 305 MB in all six blocks, no exception, slowest single Vexx section 1.3 ms.

## Performance (CPU time inside Vexx code only; not FPS)
Per frame/tick pair, averaged over 200 frames after warm-up in the real game:
- Vexx idle, no module on: 66 us.  Every module on, menu closed: 617 us.  Menu open, nothing on: 930 us.  Everything on plus menu open: 1366 us.
- Biggest costs: HUD elements (about 0.3-0.4 ms for 18 elements), the menu frame (about 0.7-0.9 ms), then single overlays at 5-20 us each.
- Memory churn: HUD all on about 126 KB per frame, menu about 342 KB per frame. This is mostly Minecraft's own draw objects (rounded corners are many small fills). At 60 fps that is 8 MB/s and 20 MB/s, and total GC time over the 5 minute session was 1.0 s.
- Before/after: the only change that could be compared is the menu text-fit cache, 359 KB/frame down to 342 KB/frame (5%); time difference is inside the noise. The Profiler did not exist before this round, so there is no earlier baseline for anything else. No FPS numbers are given because CI uses software OpenGL.

## Added this round (each backed by in-game checks in the CI report)
- Combat, against a real husk (hostile mob, NoAI) in the running game: with every combat module off the husk takes no damage (control). Kill Aura turns to face it (yaw -90.0) and damages it (20.0 -> 16.7). Trigger Bot hits what is under the crosshair (20.0 -> 15.9) and leaves a husk alone when it is not under the crosshair. Aim Assist turns the view 30 degrees toward a target and ignores one behind you. Auto Clicker damages a target while attack is held (20.0 -> 18.1; plain vanilla holding gave 19.1 in the same time, so the module's effect is real but modest).
- DonutSMP modules, with real items and a real second player: Totem Counter (0, 3, then 1 after removing two), Inventory Counter (0/36 -> 4/36), Armour HUD (nothing, then Helmet/Chest 100%, then Helmet 24% for a damaged helmet), Nearby Player Display (lists the player at 6 m, empty afterwards), Logout Spots (records the spot where the player vanished).
- Sky Mod scenes now follow the time of day: Aurora and Nebula are strongest at night and pale at noon, Sunset peaks at dawn and dusk, Lightning darkens at night. Unit test: smooth (largest step per 100 ticks 19 of 441). In game, every preset looks clearly different at noon and at midnight (colour distance 131-211), screenshots reviewed. They also follow Time Changer, because the time they read is the fake time.
- Menu controls with the real mouse: a click in the middle of the GUI scale slider sets the middle value, dragging past either end gives the maximum (1.60) and minimum (0.70); the colour picker opens by clicking its row, dragging the square gives saturated/bright and black, a click on the hue bar gives green, and the menu theme takes the chosen accent.
- All 208 settings of all modules set to minimum and maximum with every module on, both layouts, no exception; every number at its maximum survives save and load.

## Partly implemented / not verified
- Real GPU frame rates, and whether the menu stays smooth at 60+ fps on your PC: untested.
- Multiplayer: untested in a real server. The rule that Combat/ESP modules only run in singleplayer or on a server you marked as permitted is covered by unit tests only.
- Combat against other real players, and damage numbers with enchanted weapons: untested (the target was a mob).
- Sliders and colour pickers inside module setting panels were not dragged with the real mouse (the GUI scale slider and the Accent colour picker were; module panels use the same code).
- Mode (dropdown) rows were changed through the settings, not clicked.
- Fog and cloud checks measured the colour the hooks produce and the picture; Vexx does not change fog distance or density.
- Not in the project at all: cosmetic wings, afterimages, auras, trails and capes, rain/snow/weather effects, colour grading, ambient particles, a custom main menu (the loading screen exists). These were requested in the latest visual brief; they were not started, and no module claims them.
- Sound, narrator, Realms: not exercised.
- The repository is public (Settings > General > Danger Zone > Change visibility).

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

# Minecraft 1.21.11 API notes

## Verified this round against the real Yarn 1.21.11 mapping files (github.com/FabricMC/yarn, branch 1.21.11)

- Environment attributes: `net.minecraft.world.attribute.EnvironmentAttribute` / `EnvironmentAttributes` / `EnvironmentAttributeAccess`; `Camera.getEnvironmentAttributeInterpolator()`.
  Yarn does NOT name the individual attribute constants (SKY_COLOR and so on), so this mod does not use them.
- The sky is drawn from `net.minecraft.client.render.state.SkyRenderState`, filled by `SkyRendering.updateRenderState(ClientWorld, float, Camera, SkyRenderState)`.
  Its fields (all checked): `skyColor`, `sunriseAndSunsetColor`, `starBrightness`, `sunAngle`, `moonAngle`, `starAngle`. The mod rewrites them after the game fills them.
- Fog: `FogRenderer.applyFog(Camera, int, RenderTickCounter, float, ClientWorld)` returns the fog colour (`Vector4f`); `applyFog(ByteBuffer, int, Vector4f, float x6)` writes it into the fog buffer.
- Clouds: `WorldRenderer.renderClouds(FrameGraphBuilder, CloudRenderMode, Vec3d, long, float, int, float)`; the `int` is taken to be the cloud colour (position and type match; meaning not verifiable without the sources).
- Players: `EntityRenderManager.shouldRender(Entity, Frustum, double, double, double)`.
- Removed from 1.21.11 (so the old hooks were dead): `ClientWorld.getSkyColor`; `ClientWorld.getTimeOfDay` is inherited from `World`, so a mixin on `ClientWorld` could not find it.
- Input events: `Click` (`button()`), `KeyInput`, `CharInput` are records whose components have no stable Yarn names. Use `Mouse.getScaledX/Y(Window)`,
  `AbstractInput.getKeycode()`, `isEscape()`, `CharInput.asString()` and `isValidChar()`.
- `DrawContext.drawTexture(RenderPipeline, Identifier, int, int, float, float, int, int, int, int, int)` (with a tint colour) and `getMatrices()` returning `Matrix3x2fStack` exist as used.
- Registry constants such as `StatusEffects.NIGHT_VISION`, `EntityAttributes.STEP_HEIGHT` and `Items.TOTEM_OF_UNDYING` have no entry in the mapping files: Yarn's Filament tool names them at build time.
  Not checkable without a build.

## Still unverified (needs a real build or run)

Whether it compiles; whether `FogRenderer.applyFog(ByteBuffer...)` is an instance method (the argument numbering in the mappings says yes); whether the colour values carry alpha;
whether the cloud int is the colour; whether sun and moon angles are linear in time (the calibrator assumes it); everything about how it looks.


## Findings from research (Dec 2026), still NOT checked against the real game

Sources: Fabric's 1.21.11 release post (fabricmc.net/2025/12/05/12111.html) and NeoForged's 1.21.11 porting primer
(github.com/neoforged/.github, primers/1.21.11). The primer uses Mojang's names; this project uses Yarn's, so the names below
must be matched to Yarn by looking at the real sources (`./gradlew genSources`).

- **Versions:** Loom 1.14 and Loader 0.18.1 are from Fabric's post. Yarn exists for 1.21.11 and is the last Yarn version.
  Fabric API 0.139.5+1.21.11 is from a Modrinth page. The Yarn build number is unknown (`gradle.properties` asks for the newest).
- **Sky is probably broken as written.** 1.21.11 replaced `ClientLevel.getSkyColor`, `getCloudColor`, `getStarBrightness` and
  `ClientLevel.effects` with *environment attributes*: `SKY_COLOR`, `FOG_COLOR`, `CLOUD_COLOR`, `STAR_BRIGHTNESS`, `SUNRISE_SUNSET_COLOR`,
  `WATER_FOG_COLOR`, `SUN_ANGLE`, `MOON_ANGLE`. The renderers read them through the camera's attribute probe
  (`Camera#attributeProbe`, an `EnvironmentAttributeProbe`). `ClientWorldMixin` still targets the old `getSkyColor(Vec3d, float)` and
  therefore most likely matches nothing, so Sky Mod would do nothing in the game. The menu will show the "Not connected" note if so.
- **Where the sky hook should go:** the single read path, the attribute probe's value method, switching on which attribute is asked for.
  `CustomSkies` already serves each value separately and is tested: `zenith` (SKY_COLOR), `horizon` (FOG_COLOR), `cloud` (CLOUD_COLOR),
  `sunriseSunset` (SUNRISE_SUNSET_COLOR, keeps the game's alpha). Only the glue is missing. Needed from the real sources: the Yarn name
  of the probe class and its value method, and how to tell which attribute was asked for.
- **Time Changer is at risk too:** sun and moon angles are now attributes (`SUN_ANGLE`, `MOON_ANGLE`), so changing `getTimeOfDay` may not
  change what is drawn even if the hook runs. If Time Changer shows no "Not connected" note but nothing changes, that is why.
- **Rendering:** `RenderPipelines` lost `LINE_STRIP` (now `LINES` / `LINES_TRANSLUCENT`); `GuiGraphics` gained mouse-position parameters and
  text-renderer changes. Whether `DrawContext.fill`, `drawText`, `drawTexture(RenderPipelines.GUI_TEXTURED, ...)`, `enableScissor` and the
  matrix stack used in `McRenderer` still look the way the code assumes is unchecked.
- **Not found in the sources I could reach:** anything on `GameRenderer.getFov`, `InGameHud.renderCrosshair`, the player entity renderer
  (needed to fix Custom Models properly), or the input event classes. Those lines in the table below stay unverified.

## Per-call assumptions made when the code was written

I could not download Minecraft or Fabric in the build environment, so these files were written from memory of the
1.21.x API. Rendering and input changed a lot between 1.21.5 and 1.21.11, so expect compile errors on the first
`gradle build`. Each line below is a call I was not able to check. Fix them in this order.

| File | Call | What I assumed | If it fails |
|---|---|---|---|
| `McRenderer` | `ctx.getMatrices()` returns `Matrix3x2fStack` with `pushMatrix/popMatrix/translate/scale` | 2D matrix stack (1.21.6+) | older `MatrixStack` uses `push()/pop()/translate(x,y,z)/scale(x,y,z)` |
| `McRenderer` | `ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, regionW, regionH, texW, texH, color)` | 13-arg tinted variant | use the 10-arg variant and drop alpha |
| `McRenderer` | `ctx.drawText(textRenderer, String, x, y, color, shadow)` | unchanged | |
| `McRenderer` | `ctx.fillGradient`, `enableScissor`, `disableScissor` | unchanged | |
| `McGameView` | `player.getCameraPosVec(delta)`, `getLerpedPos`, `getYaw(delta)`, `getPitch(delta)` | unchanged | |
| `McGameView` | `mc.world.getEntities()` iterable, `getTimeOfDay()`, `mc.getCurrentFps()`, `mc.isInSingleplayer()` | unchanged | |
| `McGameView` | `mc.options.getFov().getValue()` | int | camera FOV effects (sprint, bow) are ignored |
| `VexxScreen`, `HudEditorScreen` | `mouseClicked(Click, boolean)`, `mouseDragged(Click, double, double)`, `mouseReleased(Click)`, `keyPressed(KeyInput)`, `charTyped(CharInput)`, `mouseScrolled(x, y, h, v)` | 1.21.9+ input event classes in `net.minecraft.client.gui` / `net.minecraft.client.input` | older: primitive `(double, double, int)` signatures |
| `VexxClient` | `HudRenderCallback` (deprecated) and `RenderTickCounter.getTickProgress(boolean)` | still present | switch to `HudElementRegistry` |
| `VexxClient` | `mc.getWindow().getHandle()` for GLFW key polling | unchanged | |
| `VexxClient` | `StatusEffects.NIGHT_VISION` as a `RegistryEntry`, 6-arg `StatusEffectInstance` | 1.21 form | |
| `ClientWorldMixin` | `ClientWorld.getSkyColor(Vec3d, float)` returns `int` | 1.21.5+ ARGB int | if it returns `Vec3d`, the injection is skipped (`require = 0`) and Custom Skies does nothing |
| `SplashOverlayMixin` | private `float progress` field and `render(DrawContext,int,int,float)` | unchanged | a missing `@Shadow` field is a hard error: delete the field and pass a time-based value |
| `build.gradle` / `gradle.properties` | Loom `1.11-SNAPSHOT`, yarn `1.21.11+build.1`, loader `0.18.1`, Fabric API `0.139.0+1.21.11` | guesses | copy the real values from https://fabricmc.net/develop |

Added in stage 4:

| File | Call | What I assumed | If it fails |
|---|---|---|---|
| `McActions` | `interactionManager.attackEntity(player, entity)`, `player.swingHand(Hand.MAIN_HAND)`, `setYaw/setPitch/setSprinting` | unchanged | |
| `McActions` | `EntityAttributes.STEP_HEIGHT` and `player.getAttributeInstance(...)` | exists in 1.21.x | Step does nothing; remove the module |
| `McActions` | `abilities.allowFlying`, `setFlySpeed`, `flying` | unchanged | |
| `McGameView` | `chunkManager.getWorldChunk(x, z).getBlockEntities()` | map of BlockPos to BlockEntity | Storage ESP shows nothing |
| `McGameView` | `getEquippedStack(EquipmentSlot)`, `getMaxDamage/getDamage`, `getStatusEffects()`, `e.getEffectType().value().getName()` | 1.21 forms | |
| `McGameView` | `options.forwardKey.isPressed()` etc., `mc.crosshairTarget`, `getAttackCooldownProgress(0.5f)`, `getCurrentServerEntry().address` | unchanged (fields may be private in newer yarn: use accessors) | |
| `GameRendererMixin` | `GameRenderer.getFov(Camera, float, boolean)` returns `float` | 1.21.x signature | skipped (`require = 0`): Zoom and Custom FOV do nothing |

| `InGameHudMixin` | `InGameHud.renderCrosshair(DrawContext, RenderTickCounter)` | 1.21.x signature | skipped (`require = 0`): two crosshairs show |
| `WorldTimeMixin` | `ClientWorld.getTimeOfDay()J` | exists on ClientWorld | skipped: Time Changer does nothing |
| `HoleScanner` | `world.getBlockState(pos).isAir()`, `BlockPos.Mutable.set(x,y,z)` | unchanged | |

| `McGameView` | `LivingEntity.getBodyYaw()` | exists | characters face the wrong way: change to `bodyYaw` field |


## Known behaviour limits (by design of the current approach)

- ESP, tracers and nametags are a 2D overlay computed from the camera. They are drawn through walls, and use the
  player's eye position and the option FOV, so they can be a few pixels off while sprinting or in third person.
- Nametags are added alongside the vanilla name label, not instead of it.
- Fullbright is a client-side night vision effect, not a gamma change.
- Custom Skies recolours the sky only. Clouds, fog and the sun and moon are not changed yet.

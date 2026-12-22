# VEXX Client

Fabric client mod for Minecraft 1.21.11, built for Java 21.

**Current implementation and test evidence:** see [`STATUS.md`](STATUS.md). That file is the source of truth for what is verified, partly implemented, and not yet tested. Do not treat a successful compilation as proof that a gameplay module behaves correctly.

## Build

The GitHub Actions workflow builds the mod and runs the in-game client GameTests. The `ingame` job is required: if the real-game tests fail or time out, the workflow must be red rather than reporting an overall green run.

The JAR is uploaded as the `vexx-client-jar` artifact on a successful workflow run.

## Project layout

- `src/main/java`: client implementation, modules, GUI, HUD, mixins and configuration.
- `src/gametest`: Fabric client GameTests that exercise the mod inside Minecraft.
- `tests`: engine-independent tests and preview utilities.
- `tools`: Yarn mapping and mixin signature checks.

## Safety and server behaviour

Modules that automate gameplay or render information through walls are gated to singleplayer or explicitly permitted worlds. The project does not include anti-cheat bypass or stealth features.

**Current versions:** Loom 1.15.5 (the template's 1.20 snapshot needs Java 25), Yarn 1.21.11+build.6 (dynamic `+build.+` is rejected), Loader 0.20.1, Fabric API 0.141.7+1.21.11, Gradle 9.9.4. Get the JAR from the latest green run on the Actions tab, artifact `vexx-client-jar`. In-game results: the `ingame` job and the `ci-screenshots` branch.

# Building VEXX Client

The project has never been built yet. This file is the shortest route to a real build, with no command line.

## Option A: GitHub Actions (works from a phone browser)

1. Create a new private repository on github.com and put the contents of this folder in it. The folder contains the Gradle wrapper
   (`gradlew`, `gradle/wrapper/`) and the workflow (`.github/workflows/build.yml`), so nothing else needs adding.
   Getting the files there from a phone is the awkward part: the GitHub website cannot unpack a zip. Easiest options: (1) connect your GitHub account to Claude in the
   Claude settings and ask Claude to push and run it for you (Claude can only do that once an account is linked), (2) ask anyone with a computer to
   unzip and push it (one `git push`), or (3) use github.dev / a Codespace from the repository page.
2. Open the repository's **Actions** tab, then **Build VEXX Client**, then the newest run. You can also press **Run workflow** to start one by hand.
   The run's **Summary** page shows, as plain text, the result of each job:
   - `checks`: the 458 unit checks, and the Yarn name check.
   - `build`: the real Fabric build. The JAR is the **vexx-client-jar** artifact. If it fails, the compiler errors are printed at the top of the summary.
   - `ingame`: boots real Minecraft 1.21.11 headless, makes a world and checks from screenshots that the sky hook ran, that all four sky presets change the sky and
     that Time Changer changes it. Screenshots are the **ingame-screenshots** artifact. This job is allowed to fail without failing the build.
   - `build-fallback`: only runs if `build` failed; retries with the older stable Loom, to tell a bad snapshot from a code error.
3. If anything fails, copy the red text from the summary back to Claude. That is all that is needed to fix it.

## Option B: on a computer

JDK 21, then in this folder: `./gradlew build`. The JAR is `build/libs/vexx-client-1.0.0.jar`. Put it in `.minecraft/mods` with Fabric Loader and Fabric API for 1.21.11.
In-game tests: `xvfb-run -a ./gradlew runClientGametest -PvexxGametest` (needs a display; CI does this for you).

## Where the versions come from

`gradle.properties` is copied from Fabric's official template (github.com/FabricMC/fabric-example-mod, branch 1.21.11). Yarn's last release for 1.21.11 is build 6
(git tag `1.21.11-build-number-6` in github.com/FabricMC/yarn); `1.21.11+build.+` asks for the newest published one.
If Gradle cannot resolve something, the workflow's fallback job tries Loom 1.14 / Loader 0.18.1 / Fabric API 0.139.5+1.21.11 (Fabric's 1.21.11 release post).

## What was checked without building

`python3 tools/yarn_check.py <yarn>/mappings src/main/java` and `python3 tools/mixin_check.py <yarn>/mappings src/main/java/dev/vexx/client/mixin`
(with `<yarn>` = a clone of github.com/FabricMC/yarn, branch 1.21.11) check every Minecraft class import, every mixin target with its full descriptor, and every field accessor.
They prove names exist. They do not prove the code compiles or works.

## First launch checklist

Right Shift opens the menu. Open Sky Mod and pick a preset; if no "Not connected" note appears after a few seconds in a world, the sky hook is running.

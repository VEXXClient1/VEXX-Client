#!/usr/bin/env bash
# Compiles the engine-independent code and runs the tests. Needs a JDK and a Gson jar (Minecraft ships one).
set -euo pipefail
cd "$(dirname "$0")/.."
GSON="${GSON:-/opt/gradle-8.14.3/lib/gson-2.10.jar}"
OUT="$(mktemp -d)"
SRC=$(find src/main/java/dev/vexx/client/{core,gui,util,visual,game,hud,modules,models,fakebase} -name '*.java')
javac -Xlint:all -Werror -d "$OUT" -cp "$GSON" $SRC tests/*.java
java -Djava.awt.headless=true -cp "$OUT:$GSON" CoreTest "$OUT"
java -Djava.awt.headless=true -cp "$OUT:$GSON" GuiTest "${PREVIEW_DIR:-docs}" src/main/resources/assets/vexxclient/textures/gui/logo.png
java -Djava.awt.headless=true -cp "$OUT:$GSON" ModuleTest "${PREVIEW_DIR:-docs}" src/main/resources/assets/vexxclient/textures/gui/logo.png
java -Djava.awt.headless=true -cp "$OUT:$GSON" FeatureTest src/main/resources/assets/vexxclient/textures/gui/logo.png
java -Djava.awt.headless=true -cp "$OUT:$GSON" ModelTest src/main/resources/assets/vexxclient/textures/gui/logo.png
java -Djava.awt.headless=true -cp "$OUT:$GSON" PerfTest
java -Djava.awt.headless=true -cp "$OUT:$GSON" SkyTest
java -Djava.awt.headless=true -cp "$OUT:$GSON" GateTest
java -Djava.awt.headless=true -cp "$OUT:$GSON" HookTest src/main/resources/assets/vexxclient/textures/gui/logo.png "${PREVIEW_DIR:-docs}"
java -Djava.awt.headless=true -cp "$OUT:$GSON" TimeTest
java -Djava.awt.headless=true -cp "$OUT:$GSON" CosmeticTest src/main/resources/assets/vexxclient/textures/gui/logo.png "${PREVIEW_DIR:-docs}"
java -Djava.awt.headless=true -cp "$OUT:$GSON" AtmosphereTest "${PREVIEW_DIR:-docs}"
java -Djava.awt.headless=true -cp "$OUT:$GSON" PolishTest src/main/resources/assets/vexxclient/textures/gui/logo.png "${PREVIEW_DIR:-docs}"
java -Djava.awt.headless=true -cp "$OUT:$GSON" GalleryPerfTest
java -Djava.awt.headless=true -cp "$OUT:$GSON" FakeBaseTest
java -Djava.awt.headless=true -cp "$OUT:$GSON" RepairTest

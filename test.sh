#!/usr/bin/env bash
# Run the Android 17 suite with a local Robolectric dependency cache.
set -euo pipefail
cd "$(dirname "$0")"
: "${ROBO_DIR:?Set ROBO_DIR to a Robolectric cache containing deps/*.jar and the API 37 runtime}"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
jar="${ANDROID_JAR:-$(find "$sdk/platforms" -mindepth 2 -maxdepth 2 -name android.jar | sort -V | tail -1)}"
test -f "$ROBO_DIR/deps/robolectric-4.18.1.jar" && test -f "$ROBO_DIR/android-all-instrumented-17-robolectric-16653203-i7.jar" || {
    echo "Missing Robolectric 4.18.1 or the instrumented Android 17 runtime in ROBO_DIR" >&2
    exit 2
}
bash build.sh classes
mkdir -p build/tests/com/android/tools build/render
cat > build/tests/com/android/tools/test_config.properties <<'EOF'
android_merged_manifest=AndroidManifest.xml
android_resource_apk=build/base.apk
android_custom_package=kr.smsm.sigak
EOF
cp="build/classes:$(printf '%s:' "$ROBO_DIR"/deps/*.jar)$jar"
java com.sun.tools.javac.Main -nowarn -encoding UTF-8 -cp "$cp" -d build/tests test/*.java
tests=()
for test_file in test/*Test.java; do
    name="${test_file##*/}"
    tests+=("kr.smsm.sigak.${name%.java}")
done
java -Xmx2600m -Dscreentime.screenshots=build/render -Djava.awt.headless=true -Drobolectric.dependency.dir="$ROBO_DIR" \
    -Drobolectric.offline=true -cp "build/tests:$cp" org.junit.runner.JUnitCore "${tests[@]}"

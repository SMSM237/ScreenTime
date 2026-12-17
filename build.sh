#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
bt="${BT:-$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)}"
jar="${ANDROID_JAR:-$(find "$sdk/platforms" -mindepth 2 -maxdepth 2 -name android.jar | sort -V | tail -1)}"
test -f "$jar" && test -x "$bt/aapt2" || { echo 'Android SDK 37 및 Build Tools 경로를 확인하세요.' >&2; exit 2; }
out=build
rm -f "$out"/classes.dex "$out"/base.apk "$out"/res.zip
mkdir -p "$out"/{classes,generated}
find "$out/classes" -name '*.class' -delete
"$bt/aapt2" compile --dir res -o "$out/res.zip"
"$bt/aapt2" link -o "$out/base.apk" --manifest AndroidManifest.xml -I "$jar" --java "$out/generated" "$out/res.zip"
java com.sun.tools.javac.Main -nowarn -encoding UTF-8 -source 11 -target 11 -classpath "$jar" -d "$out/classes" $(find src "$out/generated" -name '*.java')
if [[ "${1:-}" == "classes" ]]; then exit 0; fi
java -cp "$bt/lib/d8.jar" com.android.tools.r8.D8 --min-api 31 --release --lib "$jar" --output "$out" $(find "$out/classes" -name '*.class')
zip -qj "$out/base.apk" "$out/classes.dex"
"$bt/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
if [[ -n "${SCREENTIME_KEY:-}" ]]; then
    key="$SCREENTIME_KEY"
    test -f "$key" || { echo "Signing key not found" >&2; exit 2; }
    : "${SCREENTIME_STORE_PASS:?Set SCREENTIME_STORE_PASS for your signing key}"
else
    # Local preview builds only. Never distribute this keystore.
    key="$HOME/.android/screentime-preview.p12"
    # Keep locally built previews updatable across the app rename.
    if [[ ! -f "$key" && -f "$HOME/.android/sigak-preview.p12" ]]; then
        key="$HOME/.android/sigak-preview.p12"
    fi
    export SCREENTIME_STORE_PASS=android
    if [[ ! -f "$key" ]]; then
        mkdir -p "$(dirname "$key")"
        keytool -genkeypair -keyalg RSA -keysize 3072 -validity 10000 -alias screentime -storetype PKCS12 \
            -keystore "$key" -storepass:env SCREENTIME_STORE_PASS -keypass:env SCREENTIME_STORE_PASS -dname 'CN=SMSM, O=SMSM, C=KR'
    fi
fi
version=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
apk="$out/ScreenTime-${version:?Missing versionName}.apk"
java -jar "$bt/lib/apksigner.jar" sign --ks "$key" --ks-pass env:SCREENTIME_STORE_PASS --out "$apk" "$out/aligned.apk"
java -jar "$bt/lib/apksigner.jar" verify --verbose "$apk"

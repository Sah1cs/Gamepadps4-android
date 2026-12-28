#!/usr/bin/env bash
# PS4 Gamepad — APK build script (native Java + Android SDK, no Gradle).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ANDROID_JAR="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-34/android.jar}"
BUILD_TOOLS="${BUILD_TOOLS:-/usr/lib/android-sdk/build-tools/debian}"
AAPT2="${AAPT2:-$BUILD_TOOLS/aapt2}"
ZIPALIGN="${ZIPALIGN:-$BUILD_TOOLS/zipalign}"
APKSIGNER="${APKSIGNER:-$BUILD_TOOLS/apksigner}"
R8_JAR="${R8_JAR:-/root/tools/r8.jar}"

APP="$ROOT/app"
BUILD="$ROOT/build/apk"
DIST="$ROOT/dist"
APK="$DIST/PS4Gamepad.apk"
KEYSTORE_DIR="$ROOT/keystore"
KEYSTORE="$KEYSTORE_DIR/ps4gamepad.jks"
KEY_ALIAS="ps4gamepad"
KEY_PASS="${PS4GAMEPAD_KEY_PASS:-ps4gamepad-local-dev}"

PKG="com.ps4gamepad"
VERSION_CODE=1
VERSION_NAME="1.0.0"
MIN_SDK=26
TARGET_SDK=34

log()  { printf '[build_apk] %s\n' "$*"; }
fail() { printf '[build_apk] ERROR: %s\n' "$*" >&2; exit 1; }

[ -x "$AAPT2" ]      || fail "aapt2 not found: $AAPT2"
[ -x "$ZIPALIGN" ]   || fail "zipalign not found: $ZIPALIGN"
[ -x "$APKSIGNER" ]  || fail "apksigner not found: $APKSIGNER"
[ -f "$ANDROID_JAR" ] || fail "android.jar not found: $ANDROID_JAR"
[ -f "$R8_JAR" ]     || fail "r8.jar not found: $R8_JAR"
for t in javac java keytool zip unzip; do
  command -v "$t" >/dev/null 2>&1 || fail "required tool not found in PATH: $t"
done
[ -f "$APP/AndroidManifest.xml" ] || fail "missing $APP/AndroidManifest.xml"
[ -d "$APP/res" ] || fail "missing $APP/res"
[ -d "$APP/src" ] || fail "missing $APP/src"

rm -rf "$BUILD"
mkdir -p "$BUILD/res" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"
rm -rf "$APP/assets"; mkdir -p "$APP/assets"

log "aapt2 compile resources"
"$AAPT2" compile --dir "$APP/res" -o "$BUILD/res.zip"

log "aapt2 link"
"$AAPT2" link \
  -o "$BUILD/base-unaligned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$APP/AndroidManifest.xml" \
  -R "$BUILD/res.zip" \
  --java "$BUILD/gen" \
  -A "$APP/assets" \
  --min-sdk-version "$MIN_SDK" \
  --target-sdk-version "$TARGET_SDK" \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  --auto-add-overlay

log "javac"
find "$APP/src" "$BUILD/gen" -name '*.java' | sort > "$BUILD/sources.txt"
[ -s "$BUILD/sources.txt" ] || fail "no Java sources found"
javac --release 8 -Xlint:-options -encoding UTF-8 \
  -classpath "$ANDROID_JAR" \
  -d "$BUILD/classes" \
  @"$BUILD/sources.txt"
[ -f "$BUILD/classes/com/ps4gamepad/ConnectionActivity.class" ] || fail "ConnectionActivity.class missing"

log "D8"
mapfile -t CLASSES < <(find "$BUILD/classes" -name '*.class' | sort)
java -cp "$R8_JAR" com.android.tools.r8.D8 \
  --release --min-api "$MIN_SDK" \
  --lib "$ANDROID_JAR" \
  --output "$BUILD/dex" \
  "${CLASSES[@]}"
[ -f "$BUILD/dex/classes.dex" ] || fail "classes.dex missing"

log "package"
cp "$BUILD/base-unaligned.apk" "$BUILD/unsigned.apk"
(cd "$BUILD/dex" && zip -q -j "$BUILD/unsigned.apk" classes.dex)
"$ZIPALIGN" -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

if [ ! -f "$KEYSTORE" ]; then
  log "generating keystore $KEYSTORE"
  mkdir -p "$KEYSTORE_DIR"
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" -storetype PKCS12 \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KEY_PASS" -keypass "$KEY_PASS" \
    -dname "CN=PS4 Gamepad Dev, OU=Game, O=PS4 Gamepad, L=Local, C=US" >/dev/null 2>&1 \
    || fail "keytool failed"
  chmod 600 "$KEYSTORE"
fi

log "signing -> $APK"
mkdir -p "$DIST"
"$APKSIGNER" sign \
  --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KEY_PASS" --key-pass "pass:$KEY_PASS" \
  --v4-signing-enabled false \
  --out "$APK" \
  "$BUILD/aligned.apk"
rm -f "$APK.idsig"

"$APKSIGNER" verify --verbose "$APK" > "$BUILD/apksigner-verify.txt" || fail "verify failed"
"$AAPT2" dump badging "$APK" > "$BUILD/badging.txt" || fail "badging failed"

APK_SIZE=$(wc -c < "$APK" | tr -d ' ')
log "OK: $APK (${APK_SIZE} bytes)"
grep -E "^(package:|sdkVersion:|targetSdkVersion:|launchable-activity:|uses-feature:)" "$BUILD/badging.txt" | sed 's/^/  /'

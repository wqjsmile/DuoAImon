#!/usr/bin/env bash
# ---------------------------------------------------------------------------
# Build, align and sign the AIHOT Android app without Gradle.
#
#   bash tools/build-apk.sh                 # release APK  -> dist/aihot-<version>.apk
#   VERSION_CODE=2 VERSION_NAME=1.0.1 bash tools/build-apk.sh
#   bash tools/build-apk.sh --debug-keystore   # throwaway key, for local tests only
#
# Pipeline: aapt2 compile -> aapt2 link (+ R.java) -> javac -> d8 -> zip
#           -> zipalign -> apksigner -> verify + badging report.
# ---------------------------------------------------------------------------
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_DIR="$(cd "$HERE/.." && pwd)"
# shellcheck disable=SC1091
if [ -f "$APP_DIR/tools/android-env.sh" ]; then
    source "$APP_DIR/tools/android-env.sh"
else
    source "$(cd "$HERE/../.." && pwd)/tools/android/env.sh"
fi

PACKAGE="news.aihot.app"
VERSION_CODE="${VERSION_CODE:-1}"
VERSION_NAME="${VERSION_NAME:-1.0.0}"
MIN_SDK="${MIN_SDK:-26}"
TARGET_SDK="${TARGET_SDK:-35}"
DEBUG_KEYSTORE=0
DEBUG_BUILD=0
for arg in "$@"; do
    case "$arg" in
        --debug-keystore) DEBUG_KEYSTORE=1 ;;
        --debug) DEBUG_BUILD=1; DEBUG_KEYSTORE=1 ;;
        *) echo "unknown argument: $arg" >&2; exit 2 ;;
    esac
done

SRC="$APP_DIR/app/src/main/java"
RES="$APP_DIR/app/res"
MANIFEST="$APP_DIR/app/AndroidManifest.xml"
BUILD="$APP_DIR/build"
DIST="$APP_DIR/dist"
GEN="$BUILD/gen"
CLASSES="$BUILD/classes"
DEX="$BUILD/dex"
KEYSTORE_DIR="$APP_DIR/keystore"

rm -rf "$BUILD"
mkdir -p "$GEN" "$CLASSES" "$DEX" "$DIST" "$BUILD/apk"

step() { printf '\n\033[1m==> %s\033[0m\n' "$*"; }

# --- 0. signing key ---------------------------------------------------------
if [ "$DEBUG_KEYSTORE" = "1" ]; then
    KEYSTORE="$BUILD/debug.jks"
    KEY_PASS="android"
    KEY_ALIAS="androiddebugkey"
    "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" -storetype PKCS12 \
        -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 3650 \
        -dname "CN=AIHOT Debug, O=AIHOT, C=CN" \
        -storepass "$KEY_PASS" -keypass "$KEY_PASS" -noprompt >/dev/null 2>&1
else
    if [ ! -f "$KEYSTORE_DIR/release.jks" ] || [ ! -f "$KEYSTORE_DIR/credentials.txt" ]; then
        echo "release keystore missing; run: bash tools/gen-keystore.sh" >&2
        exit 1
    fi
    # shellcheck disable=SC1091
    source "$KEYSTORE_DIR/credentials.txt"
    KEYSTORE="$KEYSTORE_DIR/release.jks"
    KEY_PASS="$keyPassword"
    KEY_ALIAS="$keyAlias"
fi

# --- 1. resources -----------------------------------------------------------
step "aapt2 compile"
"$AAPT2" compile --dir "$RES" -o "$BUILD/res.zip"

step "aapt2 link"
# NOTE: compiled resources are positional; `-R` would mean "overlay".
"$AAPT2" link \
    -o "$BUILD/apk/base.apk" \
    -I "$ANDROID_JAR" \
    --manifest "$MANIFEST" \
    --java "$GEN" \
    --min-sdk-version "$MIN_SDK" \
    --target-sdk-version "$TARGET_SDK" \
    --version-code "$VERSION_CODE" \
    --version-name "$VERSION_NAME" \
    --auto-add-overlay \
    $( [ "$DEBUG_BUILD" = "1" ] && echo --debug-mode ) \
    "$BUILD/res.zip"

# --- 2. Java -> dex ---------------------------------------------------------
step "javac"
find "$SRC" "$GEN" -name '*.java' > "$BUILD/sources.txt"
"$JAVA_HOME/bin/javac" \
    -source 8 -target 8 -Xlint:-options -encoding UTF-8 \
    -bootclasspath "$ANDROID_JAR" \
    -classpath "$ANDROID_JAR" \
    -d "$CLASSES" \
    @"$BUILD/sources.txt"

step "d8"
"$JAVA_HOME/bin/jar" --create --file "$BUILD/classes.jar" -C "$CLASSES" .
"$D8" --release --min-api "$MIN_SDK" --lib "$ANDROID_JAR" \
    --output "$DEX" "$BUILD/classes.jar"

# --- 3. package -------------------------------------------------------------
step "package + zipalign"
cp "$BUILD/apk/base.apk" "$BUILD/apk/unsigned.apk"
(cd "$DEX" && zip -q -X "$BUILD/apk/unsigned.apk" classes.dex)
"$ZIPALIGN" -p -f 4 "$BUILD/apk/unsigned.apk" "$BUILD/apk/aligned.apk"

# --- 4. sign ----------------------------------------------------------------
step "apksigner"
if [ "$DEBUG_BUILD" = "1" ]; then OUT="$DIST/DuoAImon-$VERSION_NAME-debug.apk"; else OUT="$DIST/DuoAImon-$VERSION_NAME.apk"; fi
"$APKSIGNER" sign \
    --ks "$KEYSTORE" \
    --ks-key-alias "$KEY_ALIAS" \
    --ks-pass "pass:$KEY_PASS" \
    --key-pass "pass:$KEY_PASS" \
    --min-sdk-version "$MIN_SDK" \
    --out "$OUT" \
    "$BUILD/apk/aligned.apk"

step "verify"
"$APKSIGNER" verify --verbose --print-certs "$OUT" | sed 's/^/    /'
printf '\n    sha256: %s\n    bytes:  %s\n' \
    "$(shasum -a 256 "$OUT" | awk '{print $1}')" \
    "$(wc -c < "$OUT" | tr -d ' ')"
"$AAPT2" dump badging "$OUT" \
    | grep -E "^(package|sdkVersion|targetSdkVersion|application-label|launchable-activity|uses-permission)" \
    | sed 's/^/    /'

step "done"
echo "    $OUT"

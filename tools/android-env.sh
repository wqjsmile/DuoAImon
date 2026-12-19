#!/usr/bin/env bash
# Resolve Android SDK/JDK for a normal clone of this repository.
#
# Requirements:
#   - Android SDK platform 35 + build-tools 35.0.0
#   - JDK 17+
#
# Set ANDROID_HOME (or ANDROID_SDK_ROOT) and JAVA_HOME, or install the SDK in a
# standard location. The legacy workspace-local SDK is used as a fallback for
# the original development checkout only.

_APP_DIR="$(cd "$(dirname "${BASH_SOURCE[0]:-$0}")/.." && pwd)"

_SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [ -z "$_SDK" ] && [ -d "$_APP_DIR/../.tooling/android-sdk" ]; then
    _SDK="$_APP_DIR/../.tooling/android-sdk"
fi
if [ -z "$_SDK" ] || [ ! -d "$_SDK" ]; then
    echo "Android SDK not found. Set ANDROID_HOME or ANDROID_SDK_ROOT." >&2
    return 1 2>/dev/null || exit 1
fi

export ANDROID_SDK_ROOT="$_SDK"
export ANDROID_HOME="$_SDK"
export ANDROID_BUILD_TOOLS_VERSION="${ANDROID_BUILD_TOOLS_VERSION:-35.0.0}"
export ANDROID_PLATFORM_VERSION="${ANDROID_PLATFORM_VERSION:-35}"
export ANDROID_BUILD_TOOLS="$ANDROID_SDK_ROOT/build-tools/$ANDROID_BUILD_TOOLS_VERSION"
export ANDROID_PLATFORM="$ANDROID_SDK_ROOT/platforms/android-$ANDROID_PLATFORM_VERSION"
export ANDROID_JAR="$ANDROID_PLATFORM/android.jar"

_java_major() {
    "$1/bin/javac" -version 2>&1 | sed -n 's/^javac \([0-9][0-9]*\).*/\1/p' | head -n 1
}

# A stale JAVA_HOME (e.g. macOS's Java 8 applet plugin) must not win over JDK 17.
_java_ok=0
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
    _v="$(_java_major "$JAVA_HOME")"
    if [ -n "$_v" ] && [ "$_v" -ge 17 ]; then
        _java_ok=1
    fi
fi
if [ "$_java_ok" != "1" ]; then
    unset JAVA_HOME
    for _candidate in \
        "$(/usr/libexec/java_home -v 17 2>/dev/null || true)" \
        "/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home" \
        "/usr/lib/jvm/java-17-openjdk-amd64" \
        "/usr/lib/jvm/java-17-openjdk"; do
        if [ -n "$_candidate" ] && [ -x "$_candidate/bin/javac" ]; then
            _v="$(_java_major "$_candidate")"
            if [ -n "$_v" ] && [ "$_v" -ge 17 ]; then
                JAVA_HOME="$_candidate"
                break
            fi
        fi
    done
fi
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/javac" ]; then
    echo "JDK 17+ not found. Set JAVA_HOME." >&2
    return 1 2>/dev/null || exit 1
fi
export JAVA_HOME

export PATH="$JAVA_HOME/bin:$PATH"
export PATH="$PATH:$ANDROID_SDK_ROOT/platform-tools"
export PATH="$PATH:$ANDROID_BUILD_TOOLS"

export AAPT2="$ANDROID_BUILD_TOOLS/aapt2"
export AAPT="$ANDROID_BUILD_TOOLS/aapt"
export D8="$ANDROID_BUILD_TOOLS/d8"
export APKSIGNER="$ANDROID_BUILD_TOOLS/apksigner"
export ZIPALIGN="$ANDROID_BUILD_TOOLS/zipalign"
export AIDL="$ANDROID_BUILD_TOOLS/aidl"
export ADB="$ANDROID_SDK_ROOT/platform-tools/adb"

if [ ! -x "$AAPT2" ]; then
    echo "warning: aapt2 not found at $AAPT2" >&2
fi

unset _APP_DIR _SDK _candidate

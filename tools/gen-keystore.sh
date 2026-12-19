#!/usr/bin/env bash
# ---------------------------------------------------------------------------
# Generate the self-signed release keystore used to sign AIHOT sideload builds.
#
# The keystore is what lets later builds upgrade an installed copy, so keep it:
# if it is lost, an installed app can only be replaced by uninstalling it first.
# A Play Store release must use your own upload key instead.
#
# Usage: bash tools/gen-keystore.sh
# ---------------------------------------------------------------------------
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_DIR="$(cd "$HERE/.." && pwd)"
KEYSTORE_DIR="$APP_DIR/keystore"
KEYSTORE="$KEYSTORE_DIR/release.jks"
CREDENTIALS="$KEYSTORE_DIR/credentials.txt"
ALIAS="aihot"
DNAME="CN=AIHOT App, OU=Mobile, O=AIHOT, L=Beijing, ST=Beijing, C=CN"

# shellcheck disable=SC1091
if [ -f "$APP_DIR/tools/android-env.sh" ]; then
    source "$APP_DIR/tools/android-env.sh"
else
    source "$(cd "$HERE/../.." && pwd)/tools/android/env.sh"
fi

if [ -f "$KEYSTORE" ] && [ -f "$CREDENTIALS" ]; then
    echo "keystore already exists: $KEYSTORE"
    exit 0
fi

mkdir -p "$KEYSTORE_DIR"
chmod 700 "$KEYSTORE_DIR"

PASSWORD="$(openssl rand -hex 14)"
if [ -z "$PASSWORD" ]; then
    echo "failed to generate a password" >&2
    exit 1
fi

"$JAVA_HOME/bin/keytool" -genkeypair \
    -keystore "$KEYSTORE" \
    -storetype PKCS12 \
    -alias "$ALIAS" \
    -keyalg RSA \
    -keysize 4096 \
    -validity 10000 \
    -dname "$DNAME" \
    -storepass "$PASSWORD" \
    -keypass "$PASSWORD" \
    -noprompt

umask 077
cat > "$CREDENTIALS" <<EOF
# AIHOT sideload signing key. Keep this file private; back it up with release.jks.
storePassword=$PASSWORD
keyPassword=$PASSWORD
keyAlias=$ALIAS
EOF
chmod 600 "$CREDENTIALS" "$KEYSTORE"

echo "created $KEYSTORE"
echo "credentials: $CREDENTIALS (chmod 600)"

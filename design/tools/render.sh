#!/usr/bin/env bash
# Rasterise the logo SVGs with headless Chrome.
# Chrome needs a writable profile under the sandbox; --default-background-color=00000000 keeps alpha.
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DESIGN="$(cd "$HERE/.." && pwd)"
CHROME="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
PROFILE=/tmp/aihot-logo-chrome
mkdir -p "$PROFILE" "$DESIGN/render" "$DESIGN/preview"

shot() { # input.svg output.png width height [transparent]
    local in="$1" out="$2" w="${3:-1024}" h="${4:-1024}" bg="${5:-00000000}"
    "$CHROME" --headless=new --no-sandbox --disable-gpu --user-data-dir="$PROFILE" \
        --hide-scrollbars --force-device-scale-factor=1 \
        --default-background-color="$bg" --window-size="$w,$h" \
        --screenshot="$out" "file://$in" >/dev/null 2>&1
    [ -s "$out" ] || { echo "render failed: $out" >&2; exit 1; }
}

for svg in "$DESIGN"/concepts/*.svg; do
    name="$(basename "$svg" .svg)"
    case "$name" in
        *-mark) out="$DESIGN/render/$name.png" ;;
        *)      out="$DESIGN/render/$name.png" ;;
    esac
    shot "$svg" "$out" 1024 1024 00000000
    echo "  render/$name.png"
done

# Contact sheet (solid background, tall)
shot "$DESIGN/preview/contact.html" "$DESIGN/preview/contact-sheet.png" 1800 1420 ffffffff
echo "  preview/contact-sheet.png"

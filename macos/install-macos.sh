#!/usr/bin/env bash
set -euo pipefail

MACOS_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_SRC="$MACOS_DIR/build/Myanglish.app"
INSTALL_DIR="$HOME/Library/Input Methods"
APP_DST="$INSTALL_DIR/Myanglish.app"

if [ ! -d "$APP_SRC" ]; then
  "$MACOS_DIR/build-macos.sh"
fi

mkdir -p "$INSTALL_DIR"
killall Myanglish 2>/dev/null || true
rm -rf "$APP_DST"
cp -R "$APP_SRC" "$APP_DST"

echo "Installed to $APP_DST"
echo "Enable via: System Settings -> Keyboard -> Input Sources -> Edit... -> '+' -> Burmese -> Myanglish"
echo "(Log out and log back in if Myanglish does not appear immediately in Input Sources.)"

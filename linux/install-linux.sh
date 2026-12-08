#!/usr/bin/env bash
set -euo pipefail

LINUX_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD_DIR="$LINUX_DIR/build"

if [ ! -d "$BUILD_DIR" ]; then
  "$LINUX_DIR/build-linux.sh"
fi

echo "==> Installing Myanglish IME for Linux (requires sudo)..."
sudo cmake --install "$BUILD_DIR"

if command -v gtk-update-icon-cache >/dev/null 2>&1; then
  sudo gtk-update-icon-cache -f -t /usr/share/icons/hicolor || true
fi

if command -v ibus >/dev/null 2>&1; then
  ibus write-cache || true
  ibus restart || true
  echo "IBus: Add 'Burmese (Myanglish)' in GNOME Settings -> Keyboard -> Input Sources (or 'ibus-setup')."
fi

if command -v fcitx5-remote >/dev/null 2>&1; then
  fcitx5-remote -r || true
  echo "Fcitx5: Add 'Myanglish' in Fcitx5 Configuration ('fcitx5-configtool')."
fi

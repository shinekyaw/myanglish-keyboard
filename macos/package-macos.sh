#!/usr/bin/env bash
set -euo pipefail

MACOS_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD_DIR="$MACOS_DIR/build"
APP_DIR="$BUILD_DIR/Myanglish.app"
DIST_DIR="$BUILD_DIR/dist"
VERSION="${MYANGLISH_VERSION:-1.0.0}"

if [ ! -d "$APP_DIR" ]; then
  "$MACOS_DIR/build-macos.sh"
fi

rm -rf "$DIST_DIR"
mkdir -p "$DIST_DIR"

echo "==> Creating macOS .pkg installer..."
PKG_ROOT="$BUILD_DIR/pkg-root"
rm -rf "$PKG_ROOT"
mkdir -p "$PKG_ROOT/Library/Input Methods"
cp -R "$APP_DIR" "$PKG_ROOT/Library/Input Methods/Myanglish.app"

pkgbuild \
  --root "$PKG_ROOT" \
  --ownership recommended \
  --identifier "com.myanglish.inputmethod.Myanglish" \
  --version "$VERSION" \
  --install-location "/" \
  "$DIST_DIR/Myanglish-Keyboard-${VERSION}-macOS.pkg"

echo "==> Creating macOS .dmg..."
DMG_STAGING="$BUILD_DIR/dmg-staging"
rm -rf "$DMG_STAGING"
mkdir -p "$DMG_STAGING"
cp -R "$APP_DIR" "$DMG_STAGING/Myanglish.app"
cp "$DIST_DIR/Myanglish-Keyboard-${VERSION}-macOS.pkg" "$DMG_STAGING/"

hdiutil create \
  -volname "Myanglish Keyboard" \
  -srcfolder "$DMG_STAGING" \
  -ov \
  -format UDZO \
  "$DIST_DIR/Myanglish-Keyboard-${VERSION}-macOS.dmg"

ls -lh "$DIST_DIR"

#!/usr/bin/env bash
set -euo pipefail

MACOS_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$MACOS_DIR/.." && pwd)"
BUILD_DIR="$MACOS_DIR/build"
APP_DIR="$BUILD_DIR/Myanglish.app"
CONTENTS_DIR="$APP_DIR/Contents"
MACOS_BIN_DIR="$CONTENTS_DIR/MacOS"
RES_DIR="$CONTENTS_DIR/Resources"
GEN_DIR="$MACOS_DIR/Generated"
LIB_PATH="$BUILD_DIR/lib/libmyanglish_core.a"

"$ROOT_DIR/scripts/build-rust-apple.sh"

rm -rf "$APP_DIR"
mkdir -p "$MACOS_BIN_DIR" "$RES_DIR"

cp "$MACOS_DIR/Resources/Info.plist" "$CONTENTS_DIR/Info.plist"

# Prepare brand icons if available
SYMBOL_DIR="$ROOT_DIR/docs/brand/logo/symbol"
if [ -f "$SYMBOL_DIR/myanglish-symbol-app-icon-1024.png" ] && command -v iconutil >/dev/null 2>&1 && command -v sips >/dev/null 2>&1; then
  ICONSET_DIR="$BUILD_DIR/AppIcon.iconset"
  rm -rf "$ICONSET_DIR"
  mkdir -p "$ICONSET_DIR"
  SRC_ICON="$SYMBOL_DIR/myanglish-symbol-app-icon-1024.png"
  sips -z 16 16     "$SRC_ICON" --out "$ICONSET_DIR/icon_16x16.png" >/dev/null
  sips -z 32 32     "$SRC_ICON" --out "$ICONSET_DIR/icon_16x16@2x.png" >/dev/null
  sips -z 32 32     "$SRC_ICON" --out "$ICONSET_DIR/icon_32x32.png" >/dev/null
  sips -z 64 64     "$SRC_ICON" --out "$ICONSET_DIR/icon_32x32@2x.png" >/dev/null
  sips -z 128 128   "$SRC_ICON" --out "$ICONSET_DIR/icon_128x128.png" >/dev/null
  sips -z 256 256   "$SRC_ICON" --out "$ICONSET_DIR/icon_128x128@2x.png" >/dev/null
  sips -z 256 256   "$SRC_ICON" --out "$ICONSET_DIR/icon_256x256.png" >/dev/null
  sips -z 512 512   "$SRC_ICON" --out "$ICONSET_DIR/icon_256x256@2x.png" >/dev/null
  sips -z 512 512   "$SRC_ICON" --out "$ICONSET_DIR/icon_512x512.png" >/dev/null
  sips -z 1024 1024 "$SRC_ICON" --out "$ICONSET_DIR/icon_512x512@2x.png" >/dev/null
  iconutil -c icns "$ICONSET_DIR" -o "$RES_DIR/AppIcon.icns"
fi

if [ -f "$SYMBOL_DIR/myanglish-symbol-black-1024.png" ] && command -v sips >/dev/null 2>&1; then
  sips -z 18 18 "$SYMBOL_DIR/myanglish-symbol-black-1024.png" --out "$RES_DIR/MenuIcon.png" >/dev/null
  sips -z 36 36 "$SYMBOL_DIR/myanglish-symbol-black-1024.png" --out "$RES_DIR/MenuIcon@2x.png" >/dev/null
elif [ -f "$SYMBOL_DIR/favicon-32.png" ]; then
  cp "$SYMBOL_DIR/favicon-32.png" "$RES_DIR/MenuIcon.png"
fi

echo "==> Compiling macOS Swift InputMethodKit binary..."
HOST_ARCH="$(uname -m)"
TARGET_ARCH="arm64"
if [ "$HOST_ARCH" = "x86_64" ]; then
  TARGET_ARCH="x86_64"
fi

# Build universal if libmyanglish_core.a is fat (arm64 + x86_64)
FILE_ARCHS="$(lipo -archs "$LIB_PATH" 2>/dev/null || echo "$TARGET_ARCH")"
SWIFT_SOURCES=(
  "$GEN_DIR/myanglish_core.swift"
  "$MACOS_DIR/Sources/AppRuntime.swift"
  "$MACOS_DIR/Sources/CandidatePanelController.swift"
  "$MACOS_DIR/Sources/PreferencesWindowController.swift"
  "$MACOS_DIR/Sources/MyanglishInputController.swift"
  "$MACOS_DIR/Sources/main.swift"
)

compile_arch() {
  local arch="$1"
  local out_bin="$2"
  swiftc \
    -target "${arch}-apple-macos12.0" \
    -O \
    -import-objc-header "$GEN_DIR/myanglish_coreFFI.h" \
    -I "$GEN_DIR" \
    -L "$BUILD_DIR/lib" \
    -lmyanglish_core \
    -framework Cocoa \
    -framework InputMethodKit \
    "${SWIFT_SOURCES[@]}" \
    -o "$out_bin"
}

if echo "$FILE_ARCHS" | grep -q "arm64" && echo "$FILE_ARCHS" | grep -q "x86_64"; then
  compile_arch "arm64" "$BUILD_DIR/Myanglish-arm64"
  compile_arch "x86_64" "$BUILD_DIR/Myanglish-x86_64"
  lipo -create "$BUILD_DIR/Myanglish-arm64" "$BUILD_DIR/Myanglish-x86_64" -output "$MACOS_BIN_DIR/Myanglish"
else
  compile_arch "$TARGET_ARCH" "$MACOS_BIN_DIR/Myanglish"
fi

echo "==> Ad-hoc signing Myanglish.app..."
codesign --force --deep --sign - "$APP_DIR"

echo "==> Built $APP_DIR"
ls -lh "$MACOS_BIN_DIR/Myanglish"

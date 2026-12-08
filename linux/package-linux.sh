#!/usr/bin/env bash
set -euo pipefail

LINUX_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD_DIR="$LINUX_DIR/build"
DIST_DIR="$BUILD_DIR/dist"
STAGE_DIR="$BUILD_DIR/stage"
VERSION="${MYANGLISH_VERSION:-1.0.0}"

if [ ! -d "$BUILD_DIR" ]; then
  "$LINUX_DIR/build-linux.sh"
fi

rm -rf "$DIST_DIR" "$STAGE_DIR"
mkdir -p "$DIST_DIR" "$STAGE_DIR"

DESTDIR="$STAGE_DIR" cmake --install "$BUILD_DIR"

ARCH="$(dpkg --print-architecture 2>/dev/null || uname -m)"
if [ "$ARCH" = "x86_64" ]; then
  ARCH="amd64"
elif [ "$ARCH" = "aarch64" ]; then
  ARCH="arm64"
fi

echo "==> Creating Linux .tar.gz..."
tar -C "$STAGE_DIR" -czf "$DIST_DIR/myanglish-keyboard-${VERSION}-linux-${ARCH}.tar.gz" .

if command -v dpkg-deb >/dev/null 2>&1; then
  echo "==> Creating Linux .deb..."
  DEB_DIR="$BUILD_DIR/deb-pkg"
  rm -rf "$DEB_DIR"
  mkdir -p "$DEB_DIR/DEBIAN"
  cp -a "$STAGE_DIR/." "$DEB_DIR/"

  cat > "$DEB_DIR/DEBIAN/control" <<EOF
Package: myanglish-keyboard
Version: ${VERSION}
Section: utils
Priority: optional
Architecture: ${ARCH}
Depends: libc6, libglib2.0-0, libibus-1.0-5 | fcitx5
Maintainer: Myanglish <dev@myanglish.app>
Description: Hybrid Myanglish phonetic Myanmar keyboard for IBus and Fcitx5
 Offline-first Myanglish input method supporting IBus (GNOME/Ubuntu/Fedora)
 and Fcitx5 (KDE/Arch) powered by a shared Rust transliteration core.
EOF

  cat > "$DEB_DIR/DEBIAN/postinst" <<'EOF'
#!/bin/sh
set -e
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
  gtk-update-icon-cache -f -t /usr/share/icons/hicolor || true
fi
if command -v ibus >/dev/null 2>&1; then
  ibus write-cache || true
fi
EOF
  chmod 0755 "$DEB_DIR/DEBIAN/postinst"

  dpkg-deb --build --root-owner-group "$DEB_DIR" \
    "$DIST_DIR/myanglish-keyboard_${VERSION}_${ARCH}.deb"
fi

ls -lh "$DIST_DIR"

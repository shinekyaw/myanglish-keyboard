#!/usr/bin/env bash
set -euo pipefail

LINUX_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$LINUX_DIR/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust-core"
BUILD_DIR="$LINUX_DIR/build"

export PATH="$HOME/.cargo/bin:$PATH"

echo "==> Building rust-core static library..."
cd "$RUST_DIR"
RUSTFLAGS="${RUSTFLAGS:-} -C relocation-model=pic" cargo build --release

BUILD_IBUS="ON"
BUILD_FCITX5="ON"
if ! pkg-config --exists ibus-1.0 2>/dev/null; then
  echo "Warning: ibus-1.0 dev headers not found; skipping IBus."
  BUILD_IBUS="OFF"
fi
if ! cmake --find-package -DNAME=Fcitx5Core -DCOMPILER_ID=GNU -DLANGUAGE=CXX -DMODE=EXIST >/dev/null 2>&1; then
  if [ ! -d "/usr/include/Fcitx5" ] && [ ! -d "/usr/local/include/Fcitx5" ]; then
    echo "Warning: Fcitx5 dev headers not found; skipping Fcitx5."
    BUILD_FCITX5="OFF"
  fi
fi

if [ "$BUILD_IBUS" = "OFF" ] && [ "$BUILD_FCITX5" = "OFF" ]; then
  echo "Error: Neither ibus-1.0 nor Fcitx5 development packages found." >&2
  exit 1
fi

LIBEXEC_DIR="libexec"
if [ -d "/usr/lib/ibus" ] && [ ! -d "/usr/libexec" ]; then
  LIBEXEC_DIR="lib/ibus"
fi

cmake -S "$LINUX_DIR" -B "$BUILD_DIR" \
  -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_INSTALL_PREFIX=/usr \
  -DCMAKE_INSTALL_LIBEXECDIR="$LIBEXEC_DIR" \
  -DBUILD_IBUS="$BUILD_IBUS" \
  -DBUILD_FCITX5="$BUILD_FCITX5"

cmake --build "$BUILD_DIR" -j"$(nproc 2>/dev/null || echo 4)"
echo "==> Linux build complete in $BUILD_DIR"

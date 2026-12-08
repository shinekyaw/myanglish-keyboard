#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust-core"
GEN_DIR="$ROOT_DIR/macos/Generated"
LIB_OUT_DIR="$ROOT_DIR/macos/build/lib"

export PATH="$HOME/.cargo/bin:$PATH"

mkdir -p "$GEN_DIR" "$LIB_OUT_DIR"
cd "$RUST_DIR"

echo "==> Building host release library for UniFFI Swift bindings..."
cargo build --release

HOST_DYLIB="$RUST_DIR/target/release/libmyanglish_core.dylib"
echo "==> Generating UniFFI Swift bindings..."
cargo run --bin uniffi-bindgen -- generate \
  --library "$HOST_DYLIB" \
  --language swift \
  --out-dir "$GEN_DIR"

if [ -f "$GEN_DIR/myanglish_coreFFI.modulemap" ]; then
  cp "$GEN_DIR/myanglish_coreFFI.modulemap" "$GEN_DIR/module.modulemap"
fi

INSTALLED_TARGETS="$(rustup target list --installed || true)"
MAC_ARCHES=()

if echo "$INSTALLED_TARGETS" | grep -q "^aarch64-apple-darwin$"; then
  echo "==> Building macOS arm64 static library..."
  cargo build --release --target aarch64-apple-darwin
  MAC_ARCHES+=("$RUST_DIR/target/aarch64-apple-darwin/release/libmyanglish_core.a")
fi

if echo "$INSTALLED_TARGETS" | grep -q "^x86_64-apple-darwin$"; then
  echo "==> Building macOS x86_64 static library..."
  cargo build --release --target x86_64-apple-darwin
  MAC_ARCHES+=("$RUST_DIR/target/x86_64-apple-darwin/release/libmyanglish_core.a")
fi

if [ "${#MAC_ARCHES[@]}" -eq 2 ]; then
  echo "==> Creating universal macOS libmyanglish_core.a..."
  lipo -create "${MAC_ARCHES[@]}" -output "$LIB_OUT_DIR/libmyanglish_core.a"
elif [ "${#MAC_ARCHES[@]}" -eq 1 ]; then
  cp "${MAC_ARCHES[0]}" "$LIB_OUT_DIR/libmyanglish_core.a"
else
  cp "$RUST_DIR/target/release/libmyanglish_core.a" "$LIB_OUT_DIR/libmyanglish_core.a"
fi

# Phase 2 iOS hook: if iOS Rust targets are installed and --ios is passed, build them here too.
if [[ "${1:-}" == "--ios" ]]; then
  for target in aarch64-apple-ios aarch64-apple-ios-sim; do
    if echo "$INSTALLED_TARGETS" | grep -q "^${target}$"; then
      echo "==> Building iOS target: $target..."
      cargo build --release --target "$target"
    fi
  done
fi

ls -lh "$LIB_OUT_DIR/libmyanglish_core.a"
echo "==> Apple Rust build complete."

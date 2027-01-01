#!/usr/bin/env bash
# Builds native/babads (adblock-rust) for the phones Bab runs on and puts the
# libraries where Gradle packs them. Without Rust or the NDK it says so and
# stops cleanly: Bab then simply uses its own engine.
set -eu
cd "$(dirname "$0")/.."
if ! command -v cargo > /dev/null; then echo "build-rust-ads: no cargo, skipped"; exit 0; fi
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_LATEST_HOME:-}}"
if [ -z "$NDK" ]; then
  SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  [ -n "$SDK" ] && NDK=$(ls -d "$SDK"/ndk/* 2>/dev/null | sort -V | tail -1 || true)
fi
if [ -z "$NDK" ] || [ ! -d "$NDK" ]; then echo "build-rust-ads: no NDK, skipped"; exit 0; fi
BIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
API=26
build() { # rust target, clang prefix, android abi
  local target=$1 clang=$2 abi=$3 up
  rustup target add "$target" > /dev/null 2>&1 || true
  up=$(echo "$target" | tr 'a-z-' 'A-Z_')
  env "CARGO_TARGET_${up}_LINKER=$BIN/${clang}${API}-clang" \
      "CC_${target//-/_}=$BIN/${clang}${API}-clang" \
      "AR_${target//-/_}=$BIN/llvm-ar" \
      cargo build --release --locked --manifest-path native/babads/Cargo.toml --target "$target"
  mkdir -p "app/src/main/jniLibs/$abi"
  cp "native/babads/target/$target/release/libbabads.so" "app/src/main/jniLibs/$abi/libbabads.so"
  echo "build-rust-ads: $abi $(stat -c %s "app/src/main/jniLibs/$abi/libbabads.so") bytes"
}
build aarch64-linux-android aarch64-linux-android arm64-v8a
build armv7-linux-androideabi armv7a-linux-androideabi armeabi-v7a

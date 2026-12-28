#!/usr/bin/env bash
# Builds libwinfg.so for arm64 into jniLibs. Needs ANDROID_HOME and NDK r27
set -e
src="$(cd "$(dirname "$0")" && pwd)"
ndk="$ANDROID_HOME/ndk/27.2.12479018"
[ -d "$ndk" ] || yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "ndk;27.2.12479018" > /dev/null || true
out="${RUNNER_TEMP:-/tmp}/winfg"
cmake -S "$src" -B "$out" -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release
cmake --build "$out" --parallel
mkdir -p "$src/../ZalithLauncher/src/main/jniLibs/arm64-v8a"
"$ndk"/toolchains/llvm/prebuilt/*/bin/llvm-strip --strip-unneeded "$out/libwinfg.so"
cp "$out/libwinfg.so" "$src/../ZalithLauncher/src/main/jniLibs/arm64-v8a/"

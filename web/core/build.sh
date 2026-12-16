#!/bin/bash
# Builds the core as WebAssembly into web/core/out: parrotmetric-core.js and
# .wasm. OCCT is built for it first (core/build/occt/wasm, or under $PM_OCCT_ROOT), which takes a while
# the first time. The CMake build goes in web/core/build, or $PM_WEB_CORE_BUILD.
set -e
# The SDK's CMake and Ninja, as the app build uses.
PATH=${ANDROID_HOME:-$HOME/Android/Sdk}/cmake/4.1.2/bin:$PATH
here=$(cd "$(dirname "$0")" && pwd)
root=$here/../..
export EMSDK=${EMSDK:-$HOME/.local/share/emsdk}
. "$EMSDK/emsdk_env.sh" >/dev/null 2>&1
toolchain=$EMSDK/upstream/emscripten/cmake/Modules/Platform/Emscripten.cmake
jdk=${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}
top=$(cd "$root" && pwd -P)
# With parrotmetric.buildRoot set in ~/.gradle/gradle.properties, the CMake build
# goes to <root>/<checkout>/webApp/core and OCCT to <root>/core-build, as Gradle does.
buildRoot=$(sed -n 's/^parrotmetric\.buildRoot=//p' "${GRADLE_USER_HOME:-$HOME/.gradle}/gradle.properties" 2>/dev/null | tail -1)
if [ -n "$buildRoot" ]; then
    export PM_OCCT_ROOT=${PM_OCCT_ROOT:-$buildRoot/core-build}
    B=${PM_WEB_CORE_BUILD:-$buildRoot/$(basename "$top")/webApp/core}
else
    B=${PM_WEB_CORE_BUILD:-$here/build}
fi
launcher=
command -v ccache >/dev/null && launcher="-DCMAKE_C_COMPILER_LAUNCHER=ccache -DCMAKE_CXX_COMPILER_LAUNCHER=ccache"
# In a throwaway checkout (a git worktree, as the F-Droid publisher makes), OCCT is
# copied from the main checkout rather than built again. build-occt.sh still builds
# it if the copy was made from a different OCCT.
main=$(dirname "$(git -C "$top" rev-parse --path-format=absolute --git-common-dir 2>/dev/null || echo "$top/.git")")
if [ -z "${PM_OCCT_ROOT:-}" ] && [ "$main" != "$top" ] && [ ! -f "$top/core/build/occt/wasm/.rev" ] && [ -f "$main/core/build/occt/wasm/.rev" ]; then
    mkdir -p "$top/core/build/occt"
    cp -a "$main/core/build/occt/wasm" "$top/core/build/occt/"
fi
OCCT_FLAGS=-fexceptions OCCT_CMAKE_ARGS="$launcher" "$root/core/scripts/build-occt.sh" wasm "$toolchain"
cmake -S "$here" -B "$B" -G Ninja -DCMAKE_BUILD_TYPE=Release -DCMAKE_TOOLCHAIN_FILE="$toolchain" \
    -DJNI_HEADER_DIR="$jdk/include" $launcher >/dev/null
cmake --build "$B" -j "${JOBS:-10}"
mkdir -p "$here/out"
cp "$B/parrotmetric-core.js" "$B/parrotmetric-core.wasm" "$here/out/"
ls -la "$here/out"

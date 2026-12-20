#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT_W="$(pwd -W 2>/dev/null || pwd)"
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
NDK_PKG="${NDK_PKG:-ndk;30.0.16248370}"
SDKM="$SDK/cmdline-tools/latest/bin/sdkmanager.bat"

echo "== JDK 21"
if [ ! -d tools/jdk21 ]; then
  curl -sS "https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse" -o tools/jdk.json
  URL=$(grep -oE '"link"[^"]*"[^"]+\.zip"' tools/jdk.json | head -1 | sed -E 's/.*"(https[^"]+)"/\1/')
  rm -f tools/jdk.json
  echo "JDK url: $URL"
  curl -sSL "$URL" -o tools/jdk21.zip
  (cd tools && unzip -q jdk21.zip && rm jdk21.zip && mv jdk-21* jdk21)
fi
export JAVA_HOME="$ROOT_W/tools/jdk21"
tools/jdk21/bin/java -version

echo "== SDK packages"
CMAKE_PKG=$("$SDKM" --list 2>/dev/null | grep -oE "cmake;[0-9.]+" | sort -uV | tail -1)
yes | "$SDKM" --licenses >/dev/null 2>&1 || true
"$SDKM" "$NDK_PKG" "$CMAKE_PKG" "platform-tools" "platforms;android-37.2" "build-tools;37.0.0" | tr '\r' '\n' | grep -v '^\[' || true
{ echo "cmake package: $CMAKE_PKG"; echo "ndk package: $NDK_PKG"; } > tools/versions.txt

echo "== llama.cpp submodule"
git submodule update --init --depth 1 app/src/main/cpp/llama.cpp
echo "llama.cpp: $(git -C app/src/main/cpp/llama.cpp describe --tags 2>/dev/null)" >> tools/versions.txt
echo "== done"; cat tools/versions.txt

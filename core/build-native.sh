#!/usr/bin/env bash
# Builds the C# core as an Android shared library and copies it into the app's jniLibs.
# Needs: .NET SDK 11, Android NDK r26+ (ANDROID_NDK_ROOT), linux x64 host.
set -euo pipefail

: "${ANDROID_NDK_ROOT:?Set ANDROID_NDK_ROOT to an Android NDK (r26 or newer) directory}"

here="$(cd "$(dirname "$0")" && pwd)"
rid="linux-bionic-arm64"
abi="arm64-v8a"

dotnet run --project "$here/Tus.SelfTest" -c Release
dotnet publish "$here/Tus.Native/Tus.Native.csproj" -c Release -r "$rid" -p:NativeAot=true

dest="$here/../app/src/main/jniLibs/$abi"
mkdir -p "$dest"
cp "$here/Tus.Native/bin/Release/net11.0/$rid/publish/libtuscore.so" "$dest/"
echo "Copied libtuscore.so -> $dest"

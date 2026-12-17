#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
SINGBOX_VERSION="v1.14.7"
git clone --depth 1 --branch "$SINGBOX_VERSION" https://github.com/SagerNet/sing-box.git "$TMP/sing-box"
cd "$TMP/sing-box"
go run ./cmd/internal/build_libbox -target apple -platform ios
mkdir -p "$ROOT/ios/Frameworks"
rm -rf "$ROOT/ios/Frameworks/Libbox.xcframework"
mv Libbox.xcframework "$ROOT/ios/Frameworks/Libbox.xcframework"
cp LICENSE "$ROOT/ios/A4VPN/Resources/SINGBOX-LICENSE.txt"

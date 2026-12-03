#!/bin/bash
set -euo pipefail
ROOT="$(pwd)"
mkdir -p build
if [[ ! -d build/moonlight/.git ]]; then
  git clone https://github.com/moonlight-stream/moonlight-ios.git build/moonlight
fi
cd build/moonlight
git checkout --detach 02dc9780496eeeac6d01c8bbdccb8b6fe71ef28a
git submodule update --init --recursive
/usr/libexec/PlistBuddy -c 'Set :CFBundleDisplayName Evoqia' Limelight/Limelight-Info.plist
xcodebuild -project Moonlight.xcodeproj -scheme Moonlight -configuration Release -destination 'generic/platform=iOS' -derivedDataPath "$ROOT/build/products" CODE_SIGNING_ALLOWED=NO PRODUCT_BUNDLE_IDENTIFIER=com.evoqia.remote.ios build
cd "$ROOT/build"
mkdir -p Payload
cp -R products/Build/Products/Release-iphoneos/Moonlight.app Payload/
ditto -c -k --keepParent Payload Evoqia-unsigned.ipa

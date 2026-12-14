#!/bin/bash
# 編譯「片語收藏.app」放到 ~/Applications（Spotlight 打「片語」就找得到）
set -e
cd "$(dirname "$0")"
A=~/Applications/片語收藏.app
rm -rf "$A" && mkdir -p "$A/Contents/MacOS" "$A/Contents/Resources"
swiftc -O -parse-as-library main.swift -o "$A/Contents/MacOS/PhraseApp"
cp ~/Projects/Fonts/full-original/JJSans-Full-Regular.ttf "$A/Contents/Resources/JJSans-Regular.ttf"
cp ~/Projects/Fonts/full-original/OFL.txt "$A/Contents/Resources/"
cat > "$A/Contents/Info.plist" <<'P'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>CFBundleName</key><string>片語收藏</string>
<key>CFBundleDisplayName</key><string>片語收藏</string>
<key>CFBundleIdentifier</key><string>tw.jjptt.phrase-collection</string>
<key>CFBundleExecutable</key><string>PhraseApp</string>
<key>CFBundlePackageType</key><string>APPL</string>
<key>CFBundleShortVersionString</key><string>1.0</string>
<key>LSMinimumSystemVersion</key><string>14.0</string>
<key>NSHighResolutionCapable</key><true/>
</dict></plist>
P
codesign -s - --force "$A" >/dev/null 2>&1 || true
echo "已建好：$A"

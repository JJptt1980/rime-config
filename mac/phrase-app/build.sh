#!/bin/bash
# 編譯「片語收藏.app」放到 ~/Applications（Spotlight 打「片語」就找得到）
set -e
cd "$(dirname "$0")"
A=~/Applications/片語收藏.app
rm -rf "$A" && mkdir -p "$A/Contents/MacOS" "$A/Contents/Resources"
swiftc -O -parse-as-library main.swift Incoming.swift Help.swift -o "$A/Contents/MacOS/PhraseApp"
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
<key>CFBundleURLTypes</key><array><dict><key>CFBundleURLName</key><string>tw.jjptt.phrase-collection</string>
<key>CFBundleURLSchemes</key><array><string>jjphrase</string></array></dict></array>
<key>NSServices</key><array>
<dict><key>NSMenuItem</key><dict><key>default</key><string>加入快速片語</string></dict>
<key>NSMessage</key><string>addPhrase</string><key>NSPortName</key><string>片語收藏</string>
<key>NSSendTypes</key><array><string>NSStringPboardType</string><string>public.utf8-plain-text</string></array></dict>
<dict><key>NSMenuItem</key><dict><key>default</key><string>加入收藏夾</string></dict>
<key>NSMessage</key><string>addCollection</string><key>NSPortName</key><string>片語收藏</string>
<key>NSSendTypes</key><array><string>NSStringPboardType</string><string>public.utf8-plain-text</string></array></dict>
</array>
</dict></plist>
P
codesign -s - --force "$A" >/dev/null 2>&1 || true
"$A/Contents/MacOS/PhraseApp" --selftest
/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -f "$A"
/System/Library/CoreServices/pbs -update
echo "已建好：$A"

#!/bin/zsh
# Builds Prayer Times, signs it for this Mac only, and installs it in /Applications.
set -e
cd "${0:A:h}"
app="/Applications/PrayerTimes.app"
if [[ -e "$app" && "$(defaults read "$app/Contents/Info" CFBundleIdentifier 2>/dev/null)" != "local.PrayerTimes" ]]; then
  echo "$app belongs to another app, so nothing was installed."; exit 1
fi
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
# A new build number for each install.
echo "Building..."
if ! xcodebuild -project PrayerTimes.xcodeproj -target PrayerTimes -configuration Release \
    ARCHS="$(uname -m)" ONLY_ACTIVE_ARCH=NO CURRENT_PROJECT_VERSION="$(date +%Y%m%d.%H%M)" SYMROOT="$tmp/build" OBJROOT="$tmp/obj" build >"$tmp/log" 2>&1; then
  grep -E "error|FAILED" "$tmp/log"; exit 1
fi
built="$tmp/build/Release/PrayerTimes.app"
codesign --verify --deep --strict "$built"
lsregister=/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister
"$lsregister" -u "$built" 2>/dev/null || true
osascript -e 'tell application id "local.PrayerTimes" to quit' >/dev/null 2>&1 || true
rm -rf "$app"
ditto "$built" "$app"
"$lsregister" -f "$app"
# A widget process from the previous version would keep drawing the old design.
pkill -f "^$app/Contents/PlugIns/PrayerTimesWidget.appex/" || true
open "$app" 2>/dev/null || { sleep 2; open "$app"; }
echo "Installed $app"

#!/bin/zsh
# Installs Prayer Times on a Galaxy Watch over Wi-Fi. Asks for the pairing details the watch shows.
cd "${0:A:h}"
adb=~/Library/Android/sdk/platform-tools/adb
[[ -x $adb ]] || { echo "Android tools are missing: $adb"; exit 1; }
[[ -f PrayerTimes.apk ]] || { echo "PrayerTimes.apk is missing. Build it first, as README.md explains."; exit 1; }
watch() { $adb devices | awk '$2 == "device" && $1 !~ /^emulator/ { print $1; exit }'; }

# ask <question> <pattern> <hint>: repeats until the answer has the right form. The answer is in $reply.
ask() {
  while true; do
    read "reply?$1: " || exit 1
    reply=${reply//[[:space:]]/}
    [[ $reply =~ $2 ]] && return
    echo "  That doesn't look right. $3"
  done
}
address_form='^[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+:[0-9]+$'
address_hint="Type the numbers with the dots and the colon, like 192.168.1.20:37123"

# A watch that was paired before connects by itself.
echo "Looking for the watch. Keep Wireless debugging open on its screen..."
for i in {1..30}; do device=$(watch); [[ -n $device ]] && break; sleep 1; done
paired=n
if [[ -z $device ]]; then
  ask "Have you paired the watch with this Mac before? (y/n)" '^[yYnN]$' "Type y or n."
  paired=${reply:l}
  device=$(watch) # It may have connected in the meantime.
fi
if [[ -z $device && $paired == n ]]; then
  echo "On the watch: Settings > Developer options > Wireless debugging > Pair new device."
  while true; do
    ask "IP address and port on that screen" "$address_form" "$address_hint"
    address=$reply
    ask "Wi-Fi pairing code" '^[0-9]{6}$' "It has 6 digits."
    $adb pair "$address" "$reply" && break
    echo "Pairing failed. On the watch, close that screen and tap Pair new device again: it shows a new code and port."
  done
  for i in {1..8}; do device=$(watch); [[ -n $device ]] && break; sleep 1; done
fi
if [[ -z $device ]]; then
  echo "On the watch, open Settings > Developer options > Wireless debugging."
  ask "IP address and port shown there (the port is different)" "$address_form" "$address_hint"
  $adb connect "$reply"
  sleep 1; device=$(watch)
fi
[[ -n $device ]] || { echo "The watch isn't connected. Check that both are on the same Wi-Fi, then try again."; exit 1; }
$adb -s "$device" install -r PrayerTimes.apk || exit 1
$adb -s "$device" shell am start -n local.prayertimes/.MainActivity >/dev/null
echo "Installed. If the watch asks, allow notifications."

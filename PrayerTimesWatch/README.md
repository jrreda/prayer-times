# Prayer Times for Galaxy Watch

A tile, a watch face item and vibrating alerts. Times are calculated on the watch, with the same method and cities as the Mac widget. The app has no internet permission.

## Install
If there is no `PrayerTimes.apk` in this folder yet, build it first (see Build below).

1. On the watch, open Settings > About watch > Software information and tap Software version until developer mode turns on.
2. In Settings > Developer options, turn on ADB debugging and Wireless debugging. Use the same Wi-Fi as the Mac.
3. Run `./install.sh` in Terminal and type in what the watch shows.
4. To update later, turn both options on again and run the same script. It skips pairing.
5. Turn both debugging options off again when you're done.

## Use
- **Tile:** swipe to the end of the tiles, add a tile and choose Prayer Times.
- **Watch face item:** hold the watch face, tap Customize, pick a slot and choose Next prayer.
- **Iqamah:** each prayer stays on show for 20 minutes after it begins (Fajr 25, Maghrib 15), and the tile counts up from the call. Change this under Wait for Iqamah in the settings.
- **Sunrise:** after Fajr it counts down to sunrise, then to Dhuhr. There is no alert for sunrise.
- **Qibla:** open Prayer Times, scroll past the prayers and tap Qibla. Hold the watch flat and turn until the Kaaba is at the top; the watch taps your wrist. It points from the middle of the chosen city, so change the city when you travel. Metal and magnets nearby, such as a magnetic strap, put any compass off.
- **Color:** follows the watch face where the watch shares its colors. Samsung watches do not, so there it starts as gold. The tile can take up to 10 minutes to pick up a new watch face. Choose a fixed color under Color in the settings.
- **Font:** choose Aref Ruqaa, Reem Kufi, Rakkas, Amiri, Gulzar or the plain one under Font in the settings. They are free under the SIL Open Font License (`app/src/main/assets/*-OFL.txt`).
- **Settings:** open Prayer Times on the watch and scroll down.
- **Alerts** stay silent in Do Not Disturb, theater and sleep modes.

## Build
Needs JDK 21 and the Android SDK in `~/Library/Android/sdk`, with platform 36 and the platform tools.
```
export ANDROID_HOME=~/Library/Android/sdk
./gradlew testDebugUnitTest assembleRelease
cp app/build/outputs/apk/release/app-release.apk PrayerTimes.apk
```
The tests compare the times with published Cairo timetables. The app is signed with this Mac's debug key (`~/.android/debug.keystore`); an update must use the same key.

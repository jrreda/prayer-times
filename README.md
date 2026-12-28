# Prayer Times

The next prayer, a countdown and the sun's path, on your Mac desktop and your Galaxy Watch. The watch app also has a Qibla compass. Names are in English, Arabic or both.

![The Mac widget at different times of day, in its sizes, fonts, colors and languages](PrayerTimes/preview.png)
![The watch tile at different times of day, the prayer list, the font settings and the Qibla compass](PrayerTimesWatch/watch-preview.png)

- **[PrayerTimes](PrayerTimes/README.md)**: a macOS widget in three sizes, made with SwiftUI and WidgetKit.
- **[PrayerTimesWatch](PrayerTimesWatch/README.md)**: a Wear OS app with a tile, a watch face item and prayer alerts, made with Kotlin.

Both apps calculate the times on the device and have no internet access. City, calculation method, Asr method, language, Iqamah wait, font and color can be changed. The Cairo times are tested against published timetables.

## Get started
```
git clone https://github.com/jrreda/prayer-times.git
```
- **Mac:** needs macOS 15 or later and Xcode. Run `PrayerTimes/install.sh`, then add the widget from Edit Widgets.
- **Watch:** needs a watch with Wear OS 4 or later, plus the Android SDK and JDK 21 on a Mac. Build the app, then run `PrayerTimesWatch/install.sh`. The steps are in the [watch README](PrayerTimesWatch/README.md).

## License
The code is under the [MIT License](LICENSE). The fonts are not: Aref Ruqaa, Reem Kufi, Rakkas, Amiri and Gulzar come from Google Fonts, each under the SIL Open Font License. Their licenses are next to them in `PrayerTimes/Shared/Fonts`.

# Prayer Times

A macOS widget with today's prayers and a countdown to the next one. The times are calculated on this Mac. The app has no network access.

- **Install or update:** `./install.sh` builds the app, signs it for this Mac only and puts it in /Applications.
- **Add the widget:** right-click the desktop, choose Edit Widgets, search for Prayer Times and drag a size out.
- **Change city, method, Asr, Iqamah wait, language, font or color:** open Prayer Times, or click a widget. The settings apply to every Prayer Times widget. The Edit Widget panel has none, because macOS only supports that for apps signed by an Apple developer team.
- **Iqamah:** each prayer stays on show for 20 minutes after it begins (Fajr 25, Maghrib 15), counting up from the call.
- **Sunrise:** after Fajr it counts down to sunrise, then to Dhuhr.
- **Fonts:** Aref Ruqaa, Reem Kufi, Rakkas, Amiri and Gulzar, free under the SIL Open Font License (`Shared/Fonts/*-OFL.txt`).
- **Add a city:** add a line to `Shared/Cities.swift`, then run `./install.sh`.
- **Check the times:** `./test.sh` compares them with the published Cairo timetables in `Tests/cairo-published.csv`.
- **Remove:** delete /Applications/PrayerTimes.app.

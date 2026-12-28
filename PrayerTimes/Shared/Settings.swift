import SwiftUI

/// One of the lists in the settings. The raw value is what gets saved.
protocol Choice: RawRepresentable, CaseIterable, Hashable where RawValue == String, AllCases == [Self] {
    var label: String { get }
}

enum CalculationMethod: String, Choice {
    case egyptian, muslimWorldLeague, ummAlQura, karachi, northAmerica, dubai, kuwait, singapore

    var label: String {
        switch self {
        case .egyptian: "Egypt (official)"
        case .muslimWorldLeague: "Muslim World League"
        case .ummAlQura: "Saudi Arabia (Umm al-Qura)"
        case .karachi: "Pakistan (Karachi)"
        case .northAmerica: "North America (ISNA)"
        case .dubai: "Dubai"
        case .kuwait: "Kuwait"
        case .singapore: "Singapore and Malaysia"
        }
    }

    var parameters: MethodParameters {
        switch self {
        case .egyptian: MethodParameters(fajrAngle: 19.5, ishaAngle: 17.5)
        case .muslimWorldLeague: MethodParameters(fajrAngle: 18, ishaAngle: 17)
        case .ummAlQura: MethodParameters(fajrAngle: 18.5, ishaMinutes: 90, ishaMinutesRamadan: 120)
        case .karachi: MethodParameters(fajrAngle: 18, ishaAngle: 18)
        case .northAmerica: MethodParameters(fajrAngle: 15, ishaAngle: 15)
        case .dubai: MethodParameters(fajrAngle: 18.2, ishaAngle: 18.2)
        case .kuwait: MethodParameters(fajrAngle: 18, ishaAngle: 17.5)
        case .singapore: MethodParameters(fajrAngle: 20, ishaAngle: 18)
        }
    }
}

enum AsrMethod: String, Choice {
    case standard, hanafi

    var label: String {
        switch self {
        case .standard: "Standard (Shafi'i, Maliki, Hanbali)"
        case .hanafi: "Hanafi (later)"
        }
    }
}

enum DisplayLanguage: String, Choice {
    case both, english, arabic

    var label: String {
        switch self {
        case .both: "English and Arabic"
        case .english: "English"
        case .arabic: "العربية"
        }
    }
}

/// How long a prayer stays on show after it begins, while people wait for Iqamah.
enum IqamahWait: String, Choice {
    case byPrayer = "prayer"
    case off = "0", ten = "10", fifteen = "15", twenty = "20", twentyFive = "25", thirty = "30"

    var label: String {
        switch self {
        case .byPrayer: "20 min (Fajr 25, Maghrib 15)"
        case .off: "Off"
        case .ten: "10 minutes"
        case .fifteen: "15 minutes"
        case .twenty: "20 minutes"
        case .twentyFive: "25 minutes"
        case .thirty: "30 minutes"
        }
    }

    static let longest: TimeInterval = 30 * 60

    func seconds(after prayer: Prayer) -> TimeInterval {
        if let minutes = Double(rawValue) { return minutes * 60 }
        return switch prayer {
        case .fajr: 25 * 60
        case .maghrib: 15 * 60
        default: 20 * 60
        }
    }
}

/// The font of prayer and city names.
enum FontChoice: String, Choice {
    case arefRuqaa, reemKufi, rakkas, amiri, gulzar, plain

    var label: String {
        switch self {
        case .arefRuqaa: "Aref Ruqaa"
        case .reemKufi: "Reem Kufi"
        case .rakkas: "Rakkas"
        case .amiri: "Amiri"
        case .gulzar: "Gulzar"
        case .plain: "Plain"
        }
    }
}

/// The color of the sun and of the prayer it is moving towards.
enum AccentChoice: String, Choice {
    case gold, orange, rose, purple, blue, teal, green, white

    var label: String {
        switch self {
        case .gold: "Gold"
        case .orange: "Orange"
        case .rose: "Rose"
        case .purple: "Purple"
        case .blue: "Blue"
        case .teal: "Teal"
        case .green: "Green"
        case .white: "White"
        }
    }

    /// All light enough to read on the sky.
    var color: Color {
        switch self {
        case .gold: Color(red: 1.0, green: 0.82, blue: 0.45)
        case .orange: Color(red: 1.0, green: 0.71, blue: 0.48)
        case .rose: Color(red: 1.0, green: 0.67, blue: 0.75)
        case .purple: Color(red: 0.83, green: 0.74, blue: 1.0)
        case .blue: Color(red: 0.65, green: 0.82, blue: 1.0)
        case .teal: Color(red: 0.51, green: 0.91, blue: 0.88)
        case .green: Color(red: 0.67, green: 0.91, blue: 0.62)
        case .white: .white
        }
    }
}

/// What the app window saves and the widgets read. All widgets share it: macOS only passes settings from its own
/// Edit Widget panel to apps signed by an Apple developer team.
struct PrayerSettings: Equatable {
    var city = City.cairo.id
    var method = CalculationMethod.egyptian
    var asr = AsrMethod.standard
    var language = DisplayLanguage.both
    var wait = IqamahWait.byPrayer
    var font = FontChoice.arefRuqaa
    var accent = AccentChoice.gold

    /// Both apps' entitlements allow this file by name.
    private static let store = UserDefaults(suiteName: "local.PrayerTimes.settings")!

    static func load() -> PrayerSettings {
        func saved<T: Choice>(_ key: String, or standard: T) -> T {
            store.string(forKey: key).flatMap(T.init) ?? standard
        }
        let standard = PrayerSettings()
        return PrayerSettings(
            city: City.named(store.string(forKey: "city")).id,
            method: saved("method", or: standard.method), asr: saved("asr", or: standard.asr),
            language: saved("language", or: standard.language), wait: saved("wait", or: standard.wait),
            font: saved("font", or: standard.font), accent: saved("accent", or: standard.accent))
    }

    func save() {
        let values = [
            "city": city, "method": method.rawValue, "asr": asr.rawValue, "language": language.rawValue,
            "wait": wait.rawValue, "font": font.rawValue, "accent": accent.rawValue,
        ]
        for (key, value) in values { Self.store.set(value, forKey: key) }
        Self.store.synchronize() // The widgets read it from another process right away.
    }

    var selectedCity: City { City.named(city) }

    var calculator: PrayerCalculator {
        PrayerCalculator(
            latitude: selectedCity.latitude, longitude: selectedCity.longitude,
            timeZone: selectedCity.timeZone, method: method.parameters,
            asrShadow: asr == .hanafi ? 2 : 1)
    }

    /// What to show: the prayer that has just begun, or else the next one. Between Fajr and Dhuhr, sunrise comes first.
    func shown(at instant: Date) -> NextPrayer {
        let calculator = calculator
        var began: NextPrayer?
        var candidate = calculator.next(after: instant - IqamahWait.longest)
        while candidate.time <= instant {
            began = candidate.time + wait.seconds(after: candidate.prayer) > instant ? candidate : nil
            candidate = calculator.next(after: candidate.time)
        }
        if let began { return began }
        let sunrise = candidate.day[.sunrise]
        if candidate.prayer == .dhuhr && sunrise > instant {
            return NextPrayer(prayer: .sunrise, time: sunrise, day: candidate.day)
        }
        return candidate
    }
}

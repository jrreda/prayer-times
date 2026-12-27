import AppIntents
import SwiftUI
import WidgetKit

enum CalculationMethod: String, AppEnum {
    case egyptian, muslimWorldLeague, ummAlQura, karachi, northAmerica, dubai, kuwait, singapore

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Calculation Method"
    static let caseDisplayRepresentations: [CalculationMethod: DisplayRepresentation] = [
        .egyptian: "Egypt (official)",
        .muslimWorldLeague: "Muslim World League",
        .ummAlQura: "Saudi Arabia (Umm al-Qura)",
        .karachi: "Pakistan (Karachi)",
        .northAmerica: "North America (ISNA)",
        .dubai: "Dubai",
        .kuwait: "Kuwait",
        .singapore: "Singapore and Malaysia",
    ]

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

enum AsrMethod: String, AppEnum {
    case standard, hanafi

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Asr Method"
    static let caseDisplayRepresentations: [AsrMethod: DisplayRepresentation] = [
        .standard: "Standard (Shafi'i, Maliki, Hanbali)",
        .hanafi: "Hanafi (later)",
    ]
}

enum DisplayLanguage: String, AppEnum {
    case both, english, arabic

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Language"
    static let caseDisplayRepresentations: [DisplayLanguage: DisplayRepresentation] = [
        .both: "English and Arabic",
        .english: "English",
        .arabic: "العربية",
    ]
}

/// How long a prayer stays on show after it begins, while people wait for Iqamah.
enum IqamahWait: String, AppEnum {
    case byPrayer = "prayer"
    case off = "0", ten = "10", fifteen = "15", twenty = "20", twentyFive = "25", thirty = "30"

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Wait for Iqamah"
    static let caseDisplayRepresentations: [IqamahWait: DisplayRepresentation] = [
        .byPrayer: "20 minutes (Fajr 25, Maghrib 15)",
        .off: "Off",
        .ten: "10 minutes",
        .fifteen: "15 minutes",
        .twenty: "20 minutes",
        .twentyFive: "25 minutes",
        .thirty: "30 minutes",
    ]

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
enum FontChoice: String, AppEnum {
    case arefRuqaa, reemKufi, rakkas, amiri, gulzar, plain

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Font"
    static let caseDisplayRepresentations: [FontChoice: DisplayRepresentation] = [
        .arefRuqaa: "Aref Ruqaa", .reemKufi: "Reem Kufi", .rakkas: "Rakkas",
        .amiri: "Amiri", .gulzar: "Gulzar", .plain: "Plain",
    ]
}

/// The color of the sun and of the prayer it is moving towards.
enum AccentChoice: String, AppEnum {
    case gold, orange, rose, purple, blue, teal, green, white

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Color"
    static let caseDisplayRepresentations: [AccentChoice: DisplayRepresentation] = [
        .gold: "Gold", .orange: "Orange", .rose: "Rose", .purple: "Purple",
        .blue: "Blue", .teal: "Teal", .green: "Green", .white: "White",
    ]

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

struct CityEntity: AppEntity {
    let id: String

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "City"
    static let defaultQuery = CityQuery()

    var displayRepresentation: DisplayRepresentation {
        let city = City.named(id)
        return DisplayRepresentation(title: "\(city.english)", subtitle: "\(city.arabic) · \(city.country)")
    }
}

struct CityQuery: EntityStringQuery {
    func entities(for identifiers: [String]) async throws -> [CityEntity] {
        let known = Set(City.all.map(\.id))
        return identifiers.filter(known.contains).map(CityEntity.init)
    }

    func entities(matching string: String) async throws -> [CityEntity] {
        City.all.filter {
            $0.english.localizedStandardContains(string)
                || $0.arabic.localizedStandardContains(string)
                || $0.country.localizedStandardContains(string)
        }.map { CityEntity(id: $0.id) }
    }

    func suggestedEntities() async throws -> [CityEntity] { City.all.map { CityEntity(id: $0.id) } }

    func defaultResult() async -> CityEntity? { CityEntity(id: City.cairo.id) }
}

struct PrayerSettingsIntent: WidgetConfigurationIntent {
    static let title: LocalizedStringResource = "Prayer Times"
    static let description = IntentDescription("Choose the city and how the times are calculated.")

    @Parameter(title: "City") var city: CityEntity?
    @Parameter(title: "Method", default: .egyptian) var method: CalculationMethod
    @Parameter(title: "Asr", default: .standard) var asr: AsrMethod
    @Parameter(title: "Language", default: .both) var language: DisplayLanguage

    @Parameter(title: "Wait for Iqamah", default: .byPrayer) var wait: IqamahWait

    @Parameter(title: "Font", default: .arefRuqaa) var font: FontChoice

    @Parameter(title: "Color", default: .gold) var accent: AccentChoice

    var selectedCity: City { City.named(city?.id) }

    var calculator: PrayerCalculator {
        PrayerCalculator(
            latitude: selectedCity.latitude, longitude: selectedCity.longitude,
            timeZone: selectedCity.timeZone, method: method.parameters,
            asrShadow: asr == .hanafi ? 2 : 1)
    }

    /// The prayer to show: the one that has just begun, or else the next one.
    func shown(at instant: Date) -> NextPrayer {
        let calculator = calculator
        var began: NextPrayer?
        var candidate = calculator.next(after: instant - IqamahWait.longest)
        while candidate.time <= instant {
            began = candidate.time + wait.seconds(after: candidate.prayer) > instant ? candidate : nil
            candidate = calculator.next(after: candidate.time)
        }
        return began ?? candidate
    }
}

import Foundation

enum Prayer: Int, CaseIterable, Codable {
    case fajr, sunrise, dhuhr, asr, maghrib, isha

    /// Sunrise ends the time for Fajr, but it is not a prayer itself.
    var isPrayer: Bool { self != .sunrise }

    var english: String {
        switch self {
        case .fajr: "Fajr"
        case .sunrise: "Sunrise"
        case .dhuhr: "Dhuhr"
        case .asr: "Asr"
        case .maghrib: "Maghrib"
        case .isha: "Isha"
        }
    }

    var arabic: String {
        switch self {
        case .fajr: "الفجر"
        case .sunrise: "الشروق"
        case .dhuhr: "الظهر"
        case .asr: "العصر"
        case .maghrib: "المغرب"
        case .isha: "العشاء"
        }
    }
}

struct MethodParameters {
    var fajrAngle: Double
    /// Used when `ishaMinutes` is nil.
    var ishaAngle: Double = 0
    /// Fixed interval after Maghrib, in minutes.
    var ishaMinutes: Double?
    /// Longer interval used during Ramadan, in minutes.
    var ishaMinutesRamadan: Double?
}

struct PrayerDay {
    let date: DateComponents
    let times: [Prayer: Date]

    subscript(_ prayer: Prayer) -> Date { times[prayer]! }
}

struct NextPrayer {
    let prayer: Prayer
    let time: Date
    /// The day whose timetable this prayer belongs to.
    let day: PrayerDay
}

/// Computes prayer times from the position of the sun. Works offline.
struct PrayerCalculator {
    var latitude: Double
    var longitude: Double
    var timeZone: TimeZone
    var method: MethodParameters
    /// 1 for the standard Asr, 2 for Hanafi.
    var asrShadow: Double

    var calendar: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = timeZone
        return c
    }

    func day(containing instant: Date) -> PrayerDay {
        day(calendar.dateComponents([.year, .month, .day], from: instant))
    }

    func day(_ date: DateComponents) -> PrayerDay {
        // Work in hours after 00:00 UTC of the local calendar date.
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        let start = utc.date(from: DateComponents(year: date.year, month: date.month, day: date.day))!

        // Sun 0.833° below the horizon: refraction plus the sun's radius.
        let horizon = 0.833
        let noon = solve(start, guess: 12) { transit(at: $0) }
        let sunrise = solve(start, guess: 6) { crossing(depth: horizon, before: true, at: $0) }
        let sunset = solve(start, guess: 18) { crossing(depth: horizon, before: false, at: $0) }

        // Polar day or night: fall back to 6 hours either side of noon.
        let rise = sunrise ?? noon! - 6
        let set = sunset ?? noon! + 6
        let night = 24 - (set - rise)

        // At high latitudes twilight can last all night. Cap Fajr and Isha at a
        // share of the night proportional to the angle.
        let fajrCap = night * method.fajrAngle / 60
        let fajrRaw = solve(start, guess: 5) { crossing(depth: method.fajrAngle, before: true, at: $0) }
        let fajr = max(fajrRaw ?? -.infinity, rise - fajrCap)

        let isha: Double
        if let minutes = method.ishaMinutes {
            let ramadan = isRamadan(date) ? method.ishaMinutesRamadan : nil
            isha = set + (ramadan ?? minutes) / 60
        } else {
            let ishaCap = night * method.ishaAngle / 60
            let raw = solve(start, guess: 19) { crossing(depth: method.ishaAngle, before: false, at: $0) }
            isha = min(raw ?? .infinity, set + ishaCap)
        }

        let asr = solve(start, guess: 15) { hour in
            let declination = sun(at: hour).declination
            let altitude = atan(1 / (asrShadow + tan(abs(latitude.radians - declination))))
            return crossing(depth: -altitude.degrees, before: false, at: hour)
        } ?? (noon! + set) / 2

        func instant(_ hours: Double) -> Date {
            // Published timetables use whole minutes.
            let seconds = start.timeIntervalSince1970 + hours * 3600
            return Date(timeIntervalSince1970: (seconds / 60).rounded() * 60)
        }

        return PrayerDay(date: date, times: [
            .fajr: instant(fajr), .sunrise: instant(rise), .dhuhr: instant(noon!),
            .asr: instant(asr), .maghrib: instant(set), .isha: instant(isha),
        ])
    }

    /// The first prayer strictly after `instant`. Starts from yesterday, because in northern
    /// summers Isha can fall after midnight.
    func next(after instant: Date) -> NextPrayer {
        for offset in -1...2 {
            let day = day(containing: calendar.date(byAdding: .day, value: offset, to: instant)!)
            for prayer in Prayer.allCases where prayer.isPrayer && day[prayer] > instant {
                return NextPrayer(prayer: prayer, time: day[prayer], day: day)
            }
        }
        preconditionFailure("No prayer found within two days")
    }

    /// Height of the sun in degrees. Negative is below the horizon.
    func sunAltitude(at instant: Date) -> Double {
        let position = sun(at: Moment(start: instant, hours: 0))
        let utcHours = instant.timeIntervalSince1970.truncatingRemainder(dividingBy: 86_400) / 3600
        let hourAngle = ((utcHours + longitude / 15 + position.equationOfTime - 12) * 15).radians
        let phi = latitude.radians
        return asin(sin(phi) * sin(position.declination)
            + cos(phi) * cos(position.declination) * cos(hourAngle)).degrees
    }

    // MARK: - Solar position

    private func isRamadan(_ date: DateComponents) -> Bool {
        let noon = calendar.date(from: DateComponents(year: date.year, month: date.month, day: date.day, hour: 12))!
        var hijri = Calendar(identifier: .islamicUmmAlQura)
        hijri.timeZone = timeZone
        return hijri.component(.month, from: noon) == 9
    }

    /// Repeats the calculation at its own result, so the sun's position is right for that moment.
    /// `guess` is local solar time; the result is in UTC hours.
    private func solve(_ start: Date, guess: Double, _ step: (Moment) -> Double?) -> Double? {
        var hours = guess - longitude / 15
        for _ in 0..<5 {
            guard let result = step(Moment(start: start, hours: hours)) else { return nil }
            hours = result
        }
        return hours
    }

    private struct Moment {
        let start: Date
        let hours: Double
        var daysSince2000: Double {
            (start.timeIntervalSince1970 + hours * 3600 - 946_728_000) / 86_400
        }
    }

    /// Low-precision formulas from the Astronomical Almanac, good to about 0.01°.
    private func sun(at moment: Moment) -> (declination: Double, equationOfTime: Double) {
        let d = moment.daysSince2000
        let anomaly = (357.529 + 0.98560028 * d).radians
        let meanLongitude = 280.459 + 0.98564736 * d
        let longitude = (meanLongitude + 1.915 * sin(anomaly) + 0.020 * sin(2 * anomaly)).radians
        let obliquity = (23.439 - 0.00000036 * d).radians
        let ascension = atan2(cos(obliquity) * sin(longitude), cos(longitude)).degrees
        var difference = (meanLongitude - ascension).truncatingRemainder(dividingBy: 360)
        if difference > 180 { difference -= 360 }
        if difference < -180 { difference += 360 }
        return (asin(sin(obliquity) * sin(longitude)), difference / 15)
    }

    private func transit(at moment: Moment) -> Double {
        12 - longitude / 15 - sun(at: moment).equationOfTime
    }

    /// When the sun is `depth` degrees below the horizon, or nil if it never is.
    private func crossing(depth: Double, before noon: Bool, at moment: Moment) -> Double? {
        let declination = sun(at: moment).declination
        let phi = latitude.radians
        let cosine = (-sin(depth.radians) - sin(phi) * sin(declination)) / (cos(phi) * cos(declination))
        guard abs(cosine) <= 1 else { return nil }
        let hours = acos(cosine).degrees / 15
        return transit(at: moment) + (noon ? -hours : hours)
    }
}

private extension Double {
    var radians: Double { self * .pi / 180 }
    var degrees: Double { self * 180 / .pi }
}

// Compares the calculation with published Cairo timetables. Run with ./test.sh
import Foundation

let cairo = PrayerCalculator(
    latitude: City.cairo.latitude, longitude: City.cairo.longitude, timeZone: City.cairo.timeZone,
    method: CalculationMethod.egyptian.parameters, asrShadow: 1)
var failures = 0
func check(_ condition: Bool, _ message: String) {
    if !condition { failures += 1; print("FAIL:", message) }
}

let rows = try String(contentsOfFile: CommandLine.arguments[1], encoding: .utf8)
    .split(separator: "\n").filter { !$0.hasPrefix("#") }.map { $0.split(separator: ",").map(String.init) }
var tally: [String: [Int: Int]] = [:]
for row in rows {
    let date = row[0].split(separator: "-").map { Int($0)! }
    let day = cairo.day(DateComponents(year: date[0], month: date[1], day: date[2]))
    for (index, prayer) in Prayer.allCases.enumerated() {
        let parts = cairo.calendar.dateComponents([.hour, .minute], from: day[prayer])
        let published = row[index + 1].split(separator: ":").map { Int($0)! }
        let difference = parts.hour! * 60 + parts.minute! - published[0] * 60 - published[1]
        tally[row[7], default: [:]][difference, default: 0] += 1
        check(abs(difference) <= 1, "\(row[0]) \(prayer) is \(difference) min from \(row[7])")
    }
}
for (source, counts) in tally.sorted(by: { $0.key < $1.key }) {
    print(source, counts.sorted { $0.key < $1.key }.map { "\($0.key) min: \($0.value)" }.joined(separator: ", "))
}

// Every city, method and Asr choice gives times in order, all year, and next() moves forward.
for city in City.all {
    check(TimeZone(identifier: city.zone) != nil, "\(city.id) has an unknown time zone")
    for method in CalculationMethod.allCases {
        for shadow in [1.0, 2.0] {
            let calculator = PrayerCalculator(
                latitude: city.latitude, longitude: city.longitude, timeZone: city.timeZone,
                method: method.parameters, asrShadow: shadow)
            for offset in stride(from: 0, to: 365, by: 5) {
                let noon = calculator.calendar.date(from: DateComponents(year: 2026, month: 1, day: 1 + offset, hour: 12))!
                let day = calculator.day(containing: noon)
                let times = Prayer.allCases.map { day[$0] }
                check(times == times.sorted() && Set(times).count == 6, "\(city.id) \(method) out of order on day \(offset)")
                check(calculator.calendar.isDate(day[.dhuhr], inSameDayAs: noon), "\(city.id) Dhuhr is on the wrong day")
                let next = calculator.next(after: day[.isha])
                check(next.prayer == .fajr && next.time > day[.isha], "\(city.id) after Isha is not Fajr on day \(offset)")
                check(calculator.next(after: day[.fajr]).prayer == .dhuhr, "\(city.id) after Fajr is not Dhuhr")
            }
        }
    }
}
// Amsterdam in June: Isha falls after midnight and must still be next at one minute before it.
let amsterdam = City.named("Amsterdam")
let summer = PrayerCalculator(
    latitude: amsterdam.latitude, longitude: amsterdam.longitude, timeZone: amsterdam.timeZone,
    method: CalculationMethod.muslimWorldLeague.parameters, asrShadow: 1)
let lateIsha = summer.day(DateComponents(year: 2026, month: 6, day: 21))[.isha]
check(summer.calendar.component(.day, from: lateIsha) == 22, "Amsterdam's June Isha should fall after midnight")
check(summer.next(after: lateIsha.addingTimeInterval(-60)).time == lateIsha, "A late Isha is skipped after midnight")

// A prayer stays on show until the Iqamah wait ends, then the next one takes over.
let standardWaits: [Prayer: Double] = [.fajr: 25, .dhuhr: 20, .asr: 20, .maghrib: 15, .isha: 20]
for (prayer, minutes) in standardWaits {
    check(PrayerSettings().wait.seconds(after: prayer) == minutes * 60, "\(prayer) does not wait \(minutes) minutes")
}
let sample = cairo.day(DateComponents(year: 2026, month: 12, day: 27))
for wait in IqamahWait.allCases {
    var settings = PrayerSettings()
    settings.wait = wait
    for prayer in Prayer.allCases where prayer.isPrayer {
        let time = sample[prayer], end = time + wait.seconds(after: prayer)
        check(settings.shown(at: time - 1).time == time, "\(prayer) is not next before it begins")
        if wait != .off {
            check(settings.shown(at: time).time == time, "\(prayer) disappears when it begins")
            check(settings.shown(at: end - 1).time == time, "\(prayer) disappears before \(wait) ends")
        }
        let following = prayer == .fajr ? sample[.sunrise] : cairo.next(after: time).time
        check(settings.shown(at: end).time == following, "\(prayer) is not followed by the right time after \(wait)")
    }
    let sunrise = sample[.sunrise]
    check(settings.shown(at: sunrise - 1).prayer == .sunrise, "Sunrise is not shown until it comes")
    check(settings.shown(at: sunrise).prayer == .dhuhr, "Dhuhr is not next from sunrise")
}

print(failures == 0 ? "All checks passed" : "\(failures) checks failed")
exit(failures == 0 ? 0 : 1)

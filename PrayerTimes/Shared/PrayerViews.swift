import SwiftUI
import WidgetKit

/// Everything one widget needs to draw, for one moment.
struct PrayerSnapshot {
    let now: Date
    let city: City
    let language: DisplayLanguage
    /// Today's times. After Isha these are tomorrow's, so the list always contains the prayer shown.
    let day: PrayerDay
    /// The next prayer or sunrise, or the prayer that has just begun.
    let shown: NextPrayer
    let iqamah: TimeInterval
    let calculator: PrayerCalculator
    let accent: Color
    let font: FontChoice

    init(now: Date, settings: PrayerSettings) {
        let calculator = settings.calculator
        self.now = now
        self.calculator = calculator
        city = settings.selectedCity
        language = settings.language
        shown = settings.shown(at: now)
        iqamah = settings.wait.seconds(after: shown.prayer)
        accent = settings.accent.color
        font = settings.font
        day = shown.day
    }

    var began: Bool { shown.time <= now }

    /// Between Isha and Fajr the sun is off its path.
    var sunIsUp: Bool { now >= day[.fajr] && now < day[.isha] }

    var isTomorrow: Bool {
        shown.prayer == .fajr && !calculator.calendar.isDate(shown.time, inSameDayAs: now)
    }

    var locale: Locale { language == .arabic ? Locale(identifier: "ar_EG") : .current }

    func time(_ date: Date) -> String {
        var style = Date.FormatStyle(date: .omitted, time: .shortened, locale: locale)
        style.timeZone = city.timeZone
        return date.formatted(style)
    }

    var dateText: String {
        var style = Date.FormatStyle(locale: locale).weekday(.abbreviated).day().month(.abbreviated)
        style.timeZone = city.timeZone
        return day[.dhuhr].formatted(style)
    }

    var cityText: String { language == .arabic ? city.arabic : city.english }

    var name: String { language == .arabic ? shown.prayer.arabic : shown.prayer.english }

    var timeText: String {
        let time = time(shown.time)
        if began { return language == .arabic ? "منذ \(time)" : "Since \(time)" }
        guard isTomorrow else { return time }
        return language == .arabic ? "غدًا \(time)" : "\(time) tomorrow"
    }

    /// The sky now, dark enough at every hour for white text.
    var sky: LinearGradient {
        let colors: [Color] = if now < day[.fajr] || now >= day[.isha] {
            [Color(red: 0.05, green: 0.07, blue: 0.18), Color(red: 0.10, green: 0.15, blue: 0.32)]
        } else if now < day[.sunrise] {
            [Color(red: 0.12, green: 0.15, blue: 0.36), Color(red: 0.48, green: 0.30, blue: 0.42)]
        } else if now < day[.asr] {
            [Color(red: 0.05, green: 0.22, blue: 0.45), Color(red: 0.13, green: 0.42, blue: 0.62)]
        } else if now < day[.maghrib] {
            [Color(red: 0.13, green: 0.28, blue: 0.45), Color(red: 0.42, green: 0.29, blue: 0.22)]
        } else {
            [Color(red: 0.20, green: 0.13, blue: 0.34), Color(red: 0.46, green: 0.20, blue: 0.22)]
        }
        return LinearGradient(colors: colors, startPoint: .top, endPoint: .bottom)
    }
}

/// The accent is only ever the sun and the prayer it is moving towards. On an inactive desktop macOS
/// drops color and keeps brightness, so there the same things are plain white.
private struct Highlight: ViewModifier {
    @Environment(\.widgetRenderingMode) private var mode
    let accent: Color

    func body(content: Content) -> some View {
        content
            .foregroundStyle(mode == .fullColor ? accent : .white)
            .widgetAccentable()
    }
}

/// The sun's height from before Fajr until after Isha, with a dot at each prayer, and at sunrise while it is next.
struct SunPathView: View {
    @Environment(\.widgetRenderingMode) private var mode
    let snapshot: PrayerSnapshot
    var scale: CGFloat = 1

    var body: some View {
        Canvas { context, size in draw(in: context, size: size) }
            // Time runs from right to left in Arabic.
            .scaleEffect(x: snapshot.language == .arabic ? -1 : 1)
            .accessibilityHidden(true)
    }

    private func draw(in context: GraphicsContext, size: CGSize) {
        let margin: TimeInterval = 40 * 60
        let start: Date = snapshot.day[.fajr].addingTimeInterval(-margin)
        let length: TimeInterval = snapshot.day[.isha].timeIntervalSince(start) + margin
        let samples: [Date] = (0...80).map { start.addingTimeInterval(length * Double($0) / 80) }
        let heights = samples.map(snapshot.calculator.sunAltitude)
        let low = heights.min()!, high = heights.max()!
        let inset = 7 * scale

        func point(_ date: Date) -> CGPoint {
            let across: Double = date.timeIntervalSince(start) / length
            let down: Double = (high - snapshot.calculator.sunAltitude(at: date)) / (high - low)
            return CGPoint(
                x: inset + (size.width - inset * 2) * across,
                y: inset + (size.height - inset * 2) * down)
        }
        func path(_ dates: [Date]) -> Path {
            Path { path in path.addLines(dates.map(point)) }
        }
        func circle(_ center: CGPoint, _ radius: CGFloat) -> Path {
            Path(ellipseIn: CGRect(x: center.x - radius, y: center.y - radius, width: radius * 2, height: radius * 2))
        }

        let highlight = mode == .fullColor ? snapshot.accent : .white
        let horizon = point(snapshot.day[.maghrib]).y
        context.fill(
            Path(CGRect(x: 0, y: horizon, width: size.width, height: 0.75)), with: .color(.white.opacity(0.35)))

        let now = min(max(snapshot.now, start), start.addingTimeInterval(length))
        let stroke = StrokeStyle(lineWidth: 2 * scale, lineCap: .round, lineJoin: .round)
        context.stroke(path(samples), with: .color(.white.opacity(0.35)), style: stroke)
        let travelled = samples.filter { $0 < now } + [now]
        if travelled.count > 1 {
            context.stroke(path(travelled), with: .color(.white.opacity(0.9)), style: stroke)
        }

        for prayer in Prayer.allCases where prayer.isPrayer || prayer == snapshot.shown.prayer {
            let center = point(snapshot.day[prayer])
            // Cut the line away so each dot reads on its own.
            var cut = context
            cut.blendMode = .destinationOut
            cut.fill(circle(center, 5 * scale), with: .color(.black))
            // Just after a prayer begins, the sun itself marks it.
            if prayer == snapshot.shown.prayer && !(snapshot.sunIsUp && snapshot.began) {
                context.stroke(circle(center, 3.5 * scale), with: .color(highlight), lineWidth: 2 * scale)
            } else {
                let passed = snapshot.day[prayer] <= snapshot.now
                context.fill(circle(center, 2.5 * scale), with: .color(.white.opacity(passed ? 0.9 : 0.5)))
            }
        }

        guard snapshot.sunIsUp else { return }
        let sun = point(snapshot.now)
        var cut = context
        cut.blendMode = .destinationOut
        cut.fill(circle(sun, 7 * scale), with: .color(.black))
        if mode == .fullColor {
            context.fill(circle(sun, 13 * scale), with: .radialGradient(
                Gradient(colors: [snapshot.accent.opacity(0.55), snapshot.accent.opacity(0)]),
                center: sun, startRadius: 3 * scale, endRadius: 13 * scale))
        }
        context.fill(circle(sun, 5 * scale), with: .color(highlight))
    }
}

extension EnvironmentValues {
    @Entry var nameFont = FontChoice.arefRuqaa
}

/// A prayer or city name, in the chosen font.
struct NameText: View {
    @Environment(\.nameFont) private var font
    let name: String
    let size: CGFloat

    init(_ name: String, size: CGFloat) {
        self.name = name
        self.size = size
    }

    var body: some View {
        Text(name).font(font.font(size)).padding(font.padding(size))
    }
}

/// Counts down to the next prayer or sunrise, or up from one that has just begun.
struct CountdownView: View {
    let snapshot: PrayerSnapshot
    let size: CGFloat

    var body: some View {
        clock
            .font(.system(size: size, weight: .semibold, design: .rounded).monospacedDigit())
            .lineLimit(1)
            .minimumScaleFactor(0.6)
            .accessibilityLabel(snapshot.began ? "Time since the call to prayer" : "Time left")
    }

    private var clock: Text {
        let time = snapshot.shown.time
        guard snapshot.began else { return Text(timerInterval: snapshot.now...time, countsDown: true) }
        return Text("+\(Text(timerInterval: time...(time + snapshot.iqamah), countsDown: false))")
    }
}

/// The whole small widget, and the leading half of the medium one.
struct NextPrayerView: View {
    let snapshot: PrayerSnapshot

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .firstTextBaseline) {
                NameText(snapshot.name, size: 19)
                Spacer(minLength: 4)
                if snapshot.language == .both { NameText(snapshot.shown.prayer.arabic, size: 19) }
            }
            .modifier(Highlight(accent: snapshot.accent))
            CountdownView(snapshot: snapshot, size: 34)
            HStack(alignment: .firstTextBaseline) {
                Text(snapshot.timeText).fontWeight(.semibold)
                Spacer(minLength: 4)
                NameText(snapshot.cityText, size: 13).opacity(0.75)
            }
            .font(.system(size: 12, design: .rounded))
            SunPathView(snapshot: snapshot)
                .padding(.top, 4)
                .padding(.horizontal, -6)
        }
        .lineLimit(1)
        .minimumScaleFactor(0.7)
    }
}

struct PrayerListView: View {
    let snapshot: PrayerSnapshot
    var fontSize: CGFloat = 12.5

    var body: some View {
        VStack(spacing: 0) {
            ForEach(Prayer.allCases, id: \.self) { prayer in
                if prayer == snapshot.shown.prayer {
                    row(prayer)
                        .fontWeight(.bold)
                        .modifier(Highlight(accent: snapshot.accent))
                        .background(.white.opacity(0.15), in: RoundedRectangle(cornerRadius: 7))
                } else {
                    row(prayer).opacity(opacity(prayer))
                }
            }
        }
        .font(.system(size: fontSize, weight: .medium, design: .rounded))
        .lineLimit(1)
    }

    private func opacity(_ prayer: Prayer) -> Double {
        snapshot.day[prayer] <= snapshot.now || !prayer.isPrayer ? 0.7 : 1
    }

    private func row(_ prayer: Prayer) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 4) {
            NameText(snapshot.language == .arabic ? prayer.arabic : prayer.english, size: fontSize * 1.12)
                .fixedSize()
            Spacer(minLength: 0)
            if snapshot.language == .both {
                NameText(prayer.arabic, size: fontSize * 1.12).fixedSize()
            }
            Text(snapshot.time(snapshot.day[prayer]))
                .monospacedDigit()
                .minimumScaleFactor(0.8)
                .frame(width: fontSize * 4.2, alignment: .trailing)
        }
        .padding(.horizontal, 7)
        .frame(maxHeight: .infinity)
    }
}

enum PrayerLayout { case small, medium, large }

struct PrayerWidgetContent: View {
    let snapshot: PrayerSnapshot
    let layout: PrayerLayout

    var body: some View {
        Group {
            switch layout {
            case .small:
                NextPrayerView(snapshot: snapshot)
            case .medium:
                HStack(spacing: 10) {
                    NextPrayerView(snapshot: snapshot).frame(width: 124)
                    PrayerListView(snapshot: snapshot)
                }
            case .large:
                VStack(alignment: .leading, spacing: 0) {
                    HStack(alignment: .firstTextBaseline) {
                        NameText(snapshot.name, size: 26)
                        Spacer()
                        if snapshot.language == .both { NameText(snapshot.shown.prayer.arabic, size: 26) }
                    }
                    .padding(.bottom, 5)
                    .modifier(Highlight(accent: snapshot.accent))
                    HStack(alignment: .lastTextBaseline) {
                        CountdownView(snapshot: snapshot, size: 46)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        VStack(alignment: .trailing, spacing: 1) {
                            Text(snapshot.timeText).fontWeight(.semibold)
                            NameText(snapshot.cityText, size: 15).opacity(0.75)
                            Text(snapshot.dateText).opacity(0.75)
                        }
                        .font(.system(size: 13, design: .rounded))
                        .fixedSize()
                    }
                    SunPathView(snapshot: snapshot, scale: 1.4)
                        .frame(height: 84)
                        .padding(.vertical, 6)
                    PrayerListView(snapshot: snapshot, fontSize: 15)
                        .padding(.horizontal, -7)
                }
            }
        }
        .foregroundStyle(.white)
        .environment(\.layoutDirection, snapshot.language == .arabic ? .rightToLeft : .leftToRight)
        .environment(\.locale, snapshot.locale)
        .environment(\.nameFont, snapshot.font)
    }
}

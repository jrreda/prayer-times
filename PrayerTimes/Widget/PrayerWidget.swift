import SwiftUI
import WidgetKit

struct PrayerEntry: TimelineEntry {
    let date: Date
    let settings: PrayerSettings
}

struct PrayerProvider: TimelineProvider {
    func placeholder(in context: Context) -> PrayerEntry { PrayerEntry(date: .now, settings: .load()) }

    func getSnapshot(in context: Context, completion: @escaping (PrayerEntry) -> Void) {
        completion(PrayerEntry(date: .now, settings: .load()))
    }

    /// One entry now, then one at every prayer, end of Iqamah wait, sunrise and midnight for three days, plus one
    /// every ten minutes for six hours so the sun moves along its path. The countdown ticks by itself between
    /// entries. Fewer entries make a changed setting show sooner.
    func getTimeline(in context: Context, completion: @escaping (Timeline<PrayerEntry>) -> Void) {
        let now = Date.now
        let settings = PrayerSettings.load()
        let calculator = settings.calculator
        let calendar = calculator.calendar
        var moments: Set<Date> = [now]
        for offset in -1..<3 {
            let day = calendar.date(byAdding: .day, value: offset, to: now)!
            moments.insert(calendar.startOfDay(for: day))
            let times = calculator.day(containing: day).times
            moments.formUnion(times.values)
            moments.formUnion(times.map { $0.value + settings.wait.seconds(after: $0.key) })
        }
        for step in 1...36 {
            moments.insert(now.addingTimeInterval(Double(step) * 600))
        }
        let entries = moments.filter { $0 >= now }.sorted().map { PrayerEntry(date: $0, settings: settings) }
        completion(Timeline(entries: entries, policy: .after(now.addingTimeInterval(6 * 3600))))
    }
}

struct PrayerWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: PrayerEntry

    var body: some View {
        let snapshot = PrayerSnapshot(now: entry.date, settings: entry.settings)
        PrayerWidgetContent(
            snapshot: snapshot,
            layout: family == .systemSmall ? .small : family == .systemMedium ? .medium : .large
        )
        // On an inactive desktop macOS replaces this with its own glass.
        .containerBackground(for: .widget) { snapshot.sky }
    }
}

struct PrayerWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "PrayerTimes", provider: PrayerProvider()) {
            PrayerWidgetView(entry: $0)
        }
        .configurationDisplayName("Prayer Times")
        .description("Today's prayers and a countdown to the next one.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

@main
struct PrayerWidgetBundle: WidgetBundle {
    var body: some Widget { PrayerWidget() }
}

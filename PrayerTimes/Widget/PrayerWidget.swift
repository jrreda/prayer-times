import SwiftUI
import WidgetKit

struct PrayerEntry: TimelineEntry {
    let date: Date
    let settings: PrayerSettingsIntent
}

struct PrayerProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> PrayerEntry {
        PrayerEntry(date: .now, settings: PrayerSettingsIntent())
    }

    func snapshot(for configuration: PrayerSettingsIntent, in context: Context) async -> PrayerEntry {
        PrayerEntry(date: .now, settings: configuration)
    }

    /// One entry now, then one at every prayer, end of Iqamah wait, sunrise and midnight for three days, plus one
    /// every ten minutes for the first day so the sun moves along its path. The countdown
    /// ticks by itself between entries.
    func timeline(for configuration: PrayerSettingsIntent, in context: Context) async -> Timeline<PrayerEntry> {
        let now = Date.now
        let calculator = configuration.calculator
        let calendar = calculator.calendar
        var moments: Set<Date> = [now]
        for offset in -1..<3 {
            let day = calendar.date(byAdding: .day, value: offset, to: now)!
            moments.insert(calendar.startOfDay(for: day))
            let times = calculator.day(containing: day).times
            moments.formUnion(times.values)
            moments.formUnion(times.map { $0.value + configuration.wait.seconds(after: $0.key) })
        }
        for step in 1...144 {
            moments.insert(now.addingTimeInterval(Double(step) * 600))
        }
        let entries = moments.filter { $0 >= now }.sorted().map { PrayerEntry(date: $0, settings: configuration) }
        return Timeline(entries: entries, policy: .after(calendar.date(byAdding: .day, value: 1, to: now)!))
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
        AppIntentConfiguration(kind: "PrayerTimes", intent: PrayerSettingsIntent.self, provider: PrayerProvider()) {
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

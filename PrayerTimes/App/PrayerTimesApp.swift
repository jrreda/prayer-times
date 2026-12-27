import SwiftUI
import WidgetKit

@main
struct PrayerTimesApp: App {
    var body: some Scene {
        Window("Prayer Times", id: "main") { ContentView() }
            .windowResizability(.contentSize)
    }

    /// Redraws placed widgets, so an updated design or city list shows at once.
    init() { WidgetCenter.shared.reloadAllTimelines() }
}

struct ContentView: View {
    @State private var settings = PrayerSettingsIntent()
    @State private var placed: Int?
    @Environment(\.scenePhase) private var phase

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            TimelineView(.everyMinute) { context in
                let snapshot = PrayerSnapshot(now: context.date, settings: settings)
                PrayerWidgetContent(snapshot: snapshot, layout: .large)
                    .padding(16)
                    .frame(width: 344, height: 344)
                    .background(snapshot.sky, in: RoundedRectangle(cornerRadius: 22))
            }
            VStack(alignment: .leading, spacing: 6) {
                Text(status).font(.headline)
                Text("**Add it:** right-click the desktop, choose Edit Widgets, search for Prayer Times and drag it out.")
                Text("**Change city, font, color and more:** right-click the widget and choose Edit “Prayer Times”.")
            }
            .fixedSize(horizontal: false, vertical: true)
        }
        .frame(width: 344)
        .padding(20)
        .task(id: phase) { await refresh() }
    }

    private var status: String {
        switch placed {
        case nil: "Checking for your widget…"
        case 0: "The widget is not on your desktop yet"
        case 1: "The widget is on your Mac"
        case let count?: "\(count) widgets are on your Mac"
        }
    }

    /// Shows the same settings as the first widget the user has placed.
    private func refresh() async {
        guard let widgets = try? await WidgetCenter.shared.currentConfigurations() else {
            placed = 0
            return
        }
        placed = widgets.count
        if let intent = widgets.lazy.compactMap({ $0.widgetConfigurationIntent(of: PrayerSettingsIntent.self) }).first {
            settings = intent
        }
    }
}

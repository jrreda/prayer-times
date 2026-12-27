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
    @State private var settings = PrayerSettings.load()
    @State private var placed: Int?
    @Environment(\.scenePhase) private var phase

    var body: some View {
        HStack(alignment: .top, spacing: 8) {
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
                    Text("To add one, right-click the desktop, choose Edit Widgets, search for Prayer Times and drag it out.")
                        .foregroundStyle(.secondary)
                }
                .fixedSize(horizontal: false, vertical: true)
            }
            .frame(width: 344)
            .padding(.vertical, 20)
            .padding(.leading, 20)
            Form {
                Section {
                    Picker("City", selection: $settings.city) {
                        ForEach(countries, id: \.self) { country in
                            Section(country) {
                                ForEach(City.all.filter { $0.country == country }) { Text($0.english).tag($0.id) }
                            }
                        }
                    }
                    picker("Method", $settings.method)
                    picker("Asr", $settings.asr)
                    picker("Wait for Iqamah", $settings.wait)
                }
                Section {
                    picker("Language", $settings.language)
                    picker("Font", $settings.font)
                    picker("Color", $settings.accent)
                } footer: {
                    Text("These settings change all your Prayer Times widgets. macOS hides the color while another app is in front.")
                        .font(.callout)
                        .foregroundStyle(.secondary)
                }
            }
            .formStyle(.grouped)
            .frame(width: 400)
        }
        .onChange(of: settings) {
            settings.save()
            WidgetCenter.shared.reloadAllTimelines()
        }
        .task(id: phase) {
            placed = (try? await WidgetCenter.shared.currentConfigurations())?.count ?? 0
        }
    }

    private var countries: [String] {
        City.all.map(\.country).reduce(into: []) { if !$0.contains($1) { $0.append($1) } }
    }

    private func picker<T: Choice>(_ title: String, _ selection: Binding<T>) -> some View {
        Picker(title, selection: selection) {
            ForEach(T.allCases, id: \.self) { Text($0.label).tag($0) }
        }
    }

    private var status: String {
        switch placed {
        case nil: "Checking for your widget…"
        case 0: "The widget is not on your desktop yet"
        case 1: "The widget is on your Mac"
        case let count?: "\(count) widgets are on your Mac"
        }
    }
}

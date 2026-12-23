import SwiftUI
import WidgetKit

// Spiegelt WidgetSnapshot aus dem gemeinsamen Kotlin-Code.
struct Snapshot: Decodable {
    struct Item: Decodable {
        let title: String
        let board: String
        let color: String
        let due: Int?
    }

    struct Colors: Decodable {
        let bg: String
        let surface: String
        let ink: String
        let ink2: String
        let err: String
    }

    let signedIn: Bool
    let items: [Item]
    let light: Colors
    let dark: Colors

    static func load() -> Snapshot? {
        guard let file = AppGroup.snapshotFile, let data = try? Data(contentsOf: file) else { return nil }
        return try? JSONDecoder().decode(Snapshot.self, from: data)
    }
}

/// Fristen sind Tage seit 1970 ohne Uhrzeit, deshalb wird durchgehend in UTC gerechnet und formatiert.
enum Day {
    static func today(_ date: Date) -> Int {
        let parts = Calendar.current.dateComponents([.year, .month, .day], from: date)
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(secondsFromGMT: 0)!
        return Int(utc.date(from: parts)!.timeIntervalSince1970 / 86_400)
    }

    static func format(_ day: Int, _ pattern: String) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "de_DE")
        formatter.timeZone = TimeZone(secondsFromGMT: 0)
        formatter.dateFormat = pattern
        return formatter.string(from: Date(timeIntervalSince1970: TimeInterval(day) * 86_400))
    }
}

struct Entry: TimelineEntry {
    let date: Date
    let snapshot: Snapshot?
}

struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> Entry { Entry(date: Date(), snapshot: nil) }

    func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
        completion(Entry(date: Date(), snapshot: Snapshot.load()))
    }

    /// Ein zweiter Eintrag um Mitternacht, damit „Heute“ und „Überfällig“ ohne App stimmen.
    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        let now = Date()
        let snapshot = Snapshot.load()
        let midnight = Calendar.current.startOfDay(for: now.addingTimeInterval(86_400))
        let entries = [Entry(date: now, snapshot: snapshot), Entry(date: midnight, snapshot: snapshot)]
        completion(Timeline(entries: entries, policy: .atEnd))
    }
}

private extension Color {
    init(hex: String) {
        let value = UInt32(hex, radix: 16) ?? 0
        self.init(
            red: Double((value >> 16) & 0xFF) / 255,
            green: Double((value >> 8) & 0xFF) / 255,
            blue: Double(value & 0xFF) / 255
        )
    }
}

/// Dunkle Schrift auf Boardfarben, wie in der App.
private let onBoard = Color(hex: "161617")

struct TasksView: View {
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var scheme
    let entry: Entry

    private var colors: Snapshot.Colors? {
        scheme == .dark ? entry.snapshot?.dark : entry.snapshot?.light
    }

    private var background: Color { Color(hex: colors?.bg ?? "1B1B1D") }
    private var ink: Color { Color(hex: colors?.ink ?? "F0EFEC") }
    private var ink2: Color { Color(hex: colors?.ink2 ?? "ADADB2") }

    var body: some View {
        if #available(iOS 17.0, *) {
            content.containerBackground(background, for: .widget)
        } else {
            content.padding(14).background(background)
        }
    }

    private var content: some View {
        Group {
            if let snapshot = entry.snapshot, snapshot.signedIn {
                if snapshot.items.isEmpty {
                    message("Alles erledigt")
                } else if family == .systemSmall {
                    next(snapshot.items[0], total: snapshot.items.count)
                } else {
                    list(snapshot.items)
                }
            } else {
                message(entry.snapshot == nil ? "Öffne Deck einmal, damit Deine Aufgaben hier erscheinen." : "Bitte in der App anmelden.")
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }

    private func message(_ text: String) -> some View {
        Text(text).font(.system(.headline, design: .serif)).foregroundColor(ink)
    }

    private var today: Int { Day.today(entry.date) }

    private func dueLabel(_ due: Int?) -> String? {
        guard let due = due else { return nil }
        switch due - today {
        case ..<0: return "Überfällig"
        case 0: return "Heute"
        case 1: return "Morgen"
        default: return Day.format(due, "EE, d. MMM")
        }
    }

    private func isOverdue(_ item: Snapshot.Item) -> Bool { (item.due ?? today) < today }

    /// Klein: nur die nächste Karte.
    private func next(_ item: Snapshot.Item, total: Int) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            if let due = item.due {
                Text(Day.format(due, "d")).font(.system(size: 38, weight: .medium, design: .serif))
            }
            Text(dueLabel(item.due) ?? "Ohne Frist")
                .font(.caption.weight(.semibold))
                .foregroundColor(isOverdue(item) ? Color(hex: colors?.err ?? "FF6B60") : ink2)
            Spacer(minLength: 0)
            Text(item.title).font(.subheadline.weight(.semibold)).lineLimit(2)
            HStack(spacing: 5) {
                Circle().fill(Color(hex: item.color)).frame(width: 8, height: 8)
                Text(total > 1 ? "\(item.board), \(total) offen" : item.board).font(.caption2).foregroundColor(ink2).lineLimit(1)
            }
        }
        .foregroundColor(ink)
    }

    private func list(_ items: [Snapshot.Item]) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .firstTextBaseline) {
                Text("Aufgaben").font(.system(.title3, design: .serif).weight(.medium)).foregroundColor(ink)
                Spacer()
                Text("\(items.count) offen").font(.caption).foregroundColor(ink2)
            }
            ForEach(Array(items.prefix(family == .systemLarge ? 6 : 2).enumerated()), id: \.offset) { _, item in
                row(item)
            }
            Spacer(minLength: 0)
        }
    }

    private func row(_ item: Snapshot.Item) -> some View {
        HStack(spacing: 8) {
            VStack(spacing: 0) {
                Text(item.due.map { Day.format($0, "d") } ?? "–").font(.system(size: 17, weight: .medium, design: .serif))
                if let due = item.due { Text(Day.format(due, "MMM")).font(.system(size: 9, weight: .medium)) }
            }
            .foregroundColor(onBoard)
            .frame(width: 34, height: 34)
            .background(RoundedRectangle(cornerRadius: 9).fill(isOverdue(item) ? Color(hex: colors?.err ?? "FF6B60") : Color(hex: item.color)))
            VStack(alignment: .leading, spacing: 1) {
                Text(item.title).font(.footnote.weight(.semibold)).foregroundColor(ink).lineLimit(1)
                Text([dueLabel(item.due), item.board].compactMap { $0 }.joined(separator: ", "))
                    .font(.caption2).foregroundColor(ink2).lineLimit(1)
            }
            Spacer(minLength: 0)
        }
    }
}

@main
struct DeckTasksWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "de.theo687.deck.tasks", provider: Provider()) { entry in
            TasksView(entry: entry)
        }
        .configurationDisplayName("Aufgaben")
        .description("Deine nächsten Karten nach Frist.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

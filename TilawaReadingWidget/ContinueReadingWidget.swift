import SwiftUI
import WidgetKit

@main
struct ContinueReadingWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: ReadingWidgetSnapshot.kind, provider: ReadingTimelineProvider()) { entry in
            ContinueReadingView(reading: entry.reading)
                .widgetURL(ReadingWidgetSnapshot.url)
        }
        .configurationDisplayName("Continue Reading")
        .description("Pick up where you left off in Tilawa.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryRectangular])
    }
}

private struct ReadingEntry: TimelineEntry {
    var date: Date
    var reading: ReadingWidgetSnapshot?
}

private struct ReadingTimelineProvider: TimelineProvider {
    func placeholder(in context: Context) -> ReadingEntry {
        ReadingEntry(date: Date(), reading: .preview)
    }

    func getSnapshot(in context: Context, completion: @escaping (ReadingEntry) -> Void) {
        completion(ReadingEntry(
            date: Date(),
            reading: context.isPreview ? .preview : ReadingWidgetSnapshot.load()
        ))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<ReadingEntry>) -> Void) {
        completion(Timeline(
            entries: [ReadingEntry(date: Date(), reading: ReadingWidgetSnapshot.load())],
            policy: .never
        ))
    }
}

struct ContinueReadingView: View {
    let reading: ReadingWidgetSnapshot?
    @Environment(\.widgetFamily) private var family
    @Environment(\.widgetRenderingMode) private var renderingMode

    private var isMedium: Bool { family == .systemMedium }
    private var isTinted: Bool { renderingMode != .fullColor }
    private var accent: Color { isTinted ? .primary : DesignTokens.accent }
    private var ink: Color { isTinted ? .primary : DesignTokens.ink }
    private var muted: Color { isTinted ? .secondary : DesignTokens.muted }

    var body: some View {
        if family == .accessoryRectangular {
            if #available(iOS 17.0, *) {
                lockScreenCard.containerBackground(.clear, for: .widget)
            } else {
                lockScreenCard
            }
        } else if #available(iOS 17.0, *) {
            card.containerBackground(DesignTokens.paper, for: .widget)
        } else {
            card.padding(DesignTokens.spacingL).background(DesignTokens.paper)
        }
    }

    private var lockScreenCard: some View {
        VStack(alignment: .leading, spacing: 3) {
            HStack(spacing: 5) {
                Image(systemName: "book.closed")
                    .widgetAccentable()
                    .accessibilityHidden(true)
                Text(reading?.surahName ?? "Tilawa")
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .font(.system(.headline))

            Group {
                if let reading, reading.isReview {
                    Text(reading.label("goal.review.title", "Muraja’ah"))
                } else if let reading, let first = reading.ayahs.first {
                    Text(reading.label("ayah", "Ayah %1$@").replacingOccurrences(of: "%1$@", with: "\(reading.surahNumber):\(first.id)"))
                } else {
                    Text("Continue reading")
                }
            }
            .font(.subheadline)
            .foregroundStyle(.secondary)
            .lineLimit(1)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    private var card: some View {
        VStack(alignment: .leading, spacing: DesignTokens.spacingXs) {
            HStack(spacing: 5) {
                Image(systemName: "book.closed")
                    .accessibilityHidden(true)
                Text("TILAWA")
                    .tracking(1.1)
                Spacer(minLength: 0)
                Image(systemName: "arrow.up.right")
                    .accessibilityHidden(true)
            }
            .font(.system(size: 10, weight: .semibold))
            .foregroundStyle(accent)
            .widgetAccentable()

            if let reading {
                Text(reading.surahName)
                    .font(DesignTokens.headline)
                    .foregroundStyle(ink)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                    .accessibilityAddTraits(.isHeader)

                if reading.isReview {
                    prompt(
                        Text(verbatim: reading.label("widget.review_moment", "A moment for Muraja’ah")),
                        action: Text(verbatim: reading.label("action.review_now", "Review now"))
                    )
                } else if let first = reading.ayahs.first {
                    preview(reading, first: first)
                } else {
                    prompt(
                        Text(verbatim: reading.label("widget.pick_up", "Pick up where you left off.")),
                        action: Text(verbatim: reading.label("widget.continue", "Continue reading"))
                    )
                }
            } else {
                Text("Continue Reading")
                    .font(DesignTokens.headline)
                    .foregroundStyle(ink)
                    .accessibilityAddTraits(.isHeader)
                prompt(Text("Choose a surah to get started."), action: Text("Open Tilawa"))
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .accessibilityElement(children: .combine)
    }

    private func preview(_ reading: ReadingWidgetSnapshot, first: ReadingWidgetSnapshot.Ayah) -> some View {
        ViewThatFits(in: .vertical) {
            if isMedium, reading.ayahs.count == 3, reading.ayahs.allSatisfy({ $0.isArabic == first.isArabic }) {
                verses(reading.ayahs, surahNumber: reading.surahNumber, in: reading)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if isMedium, reading.ayahs.count >= 2, reading.ayahs[1].isArabic == first.isArabic {
                verses(Array(reading.ayahs.prefix(2)), surahNumber: reading.surahNumber, in: reading)
                    .fixedSize(horizontal: false, vertical: true)
            }
            verses([first], surahNumber: reading.surahNumber, in: reading)
        }
        .frame(maxHeight: .infinity, alignment: .bottomLeading)
    }

    private func verses(_ ayahs: [ReadingWidgetSnapshot.Ayah], surahNumber: Int, in reading: ReadingWidgetSnapshot) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            if let first = ayahs.first, let last = ayahs.last {
                Text(ayahs.map(\.text).joined(separator: "  ·  "))
                    .font(first.isArabic ? DesignTokens.arabic(isMedium ? 21 : 24) : DesignTokens.serif(17))
                    .foregroundStyle(ink)
                    .lineLimit(ayahs.count == 1 ? 2 : nil)
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .environment(\.layoutDirection, first.isArabic ? .rightToLeft : .leftToRight)
                Text(first.id == last.id
                     ? reading.label("ayah", "Ayah %1$@").replacingOccurrences(of: "%1$@", with: "\(surahNumber):\(first.id)")
                     : reading.label("ayahs", "Ayahs %1$@").replacingOccurrences(of: "%1$@", with: "\(surahNumber):\(first.id)–\(last.id)"))
                    .font(.system(size: 11, weight: .medium))
                    .foregroundStyle(muted)
                    .lineLimit(1)
            }
        }
    }

    private func prompt(_ message: Text, action: Text) -> some View {
        VStack(alignment: .leading, spacing: DesignTokens.spacingXs) {
            message
                .font(DesignTokens.serif(17))
                .foregroundStyle(ink)
                .lineLimit(2)
            action
                .font(.system(size: 11, weight: .semibold))
                .foregroundStyle(accent)
                .widgetAccentable()
        }
        .frame(maxHeight: .infinity, alignment: .bottomLeading)
    }
}

private extension ReadingWidgetSnapshot {
    static let preview = Self(
        surahName: "Al-Fatihah", surahNumber: 1,
        ayahs: [
            Ayah(id: 1, text: "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ", isArabic: true),
            Ayah(id: 2, text: "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ", isArabic: true),
            Ayah(id: 3, text: "الرَّحْمَٰنِ الرَّحِيمِ", isArabic: true)
        ],
        isReview: false
    )
}

import SwiftUI

// MARK: - Buttons

/// Full-width filled teal button (56pt), used for every primary action.
struct PrimaryButtonStyle: ButtonStyle {
    var height: CGFloat = 56
    var enabled: Bool = true

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 17, weight: .semibold))
            .foregroundColor(enabled ? .white : DesignTokens.accent)
            .frame(maxWidth: .infinity)
            .frame(height: height)
            .background(
                RoundedRectangle(cornerRadius: DesignTokens.radiusLg, style: .continuous)
                    .fill(enabled
                          ? (configuration.isPressed ? DesignTokens.accentPressed : DesignTokens.accent)
                          : DesignTokens.accentTint)
            )
    }
}

/// Outlined teal button for a second action beside a primary one: same size and type, clearly active
/// (a pale fill read as disabled next to the primary button).
struct SoftButtonStyle: ButtonStyle {
    var height: CGFloat = 56

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 17, weight: .semibold))
            .foregroundColor(DesignTokens.accent)
            .frame(maxWidth: .infinity)
            .frame(height: height)
            .background(
                RoundedRectangle(cornerRadius: DesignTokens.radiusLg, style: .continuous)
                    .fill(configuration.isPressed ? DesignTokens.accentTint : DesignTokens.paper)
            )
            .overlay(
                RoundedRectangle(cornerRadius: DesignTokens.radiusLg, style: .continuous)
                    .stroke(DesignTokens.accent, lineWidth: 1.5)
            )
    }
}

/// Plain text button in the accent color (e.g. "Not now", "Browse all").
struct TextButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 16, weight: .semibold))
            .foregroundColor(DesignTokens.accent.opacity(configuration.isPressed ? 0.6 : 1))
            .frame(minHeight: 44)
    }
}

/// Round 44pt icon button (back, close).
struct CircleIconButton: View {
    let systemName: String
    let accessibilityLabel: String
    var background: Color = DesignTokens.surface
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: systemName)
                .font(.system(size: 16, weight: .semibold))
                .foregroundColor(DesignTokens.ink)
                .frame(width: 44, height: 44)
                .background(Circle().fill(background))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(accessibilityLabel)
    }
}

struct VerseRecitationButton: View {
    @ObservedObject var player: RecitationPlayer
    let ref: Mushaf.Ref

    var body: some View {
        let isCurrent = player.current == ref
        let isPlaying = isCurrent && player.wantsPlayback
        Button {
            player.toggleVerse(ref)
        } label: {
            Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                .font(.system(size: 14, weight: .semibold))
                .foregroundColor(DesignTokens.accent)
                .frame(width: 32, height: 32)
                .background(Circle().fill(isCurrent ? DesignTokens.paper : DesignTokens.accentTint))
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(tr(isPlaying ? "audio.pause_ayah" : "audio.listen_ayah", ref.ayah))
    }
}

/// Who recites: one card per reciter with a sample to hear, the chosen one ticked.
struct ReciterSheet: View {
    @ObservedObject private var player = RecitationPlayer.shared

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text(tr("reciter.title"))
                    .font(.system(size: 22, weight: .bold))
                    .foregroundColor(DesignTokens.ink)
                    .accessibilityAddTraits(.isHeader)
                Text(tr("reciter.hint"))
                    .font(.system(size: 14))
                    .foregroundColor(DesignTokens.muted)
                    .fixedSize(horizontal: false, vertical: true)
                if player.failed { RecitationError().padding(.horizontal, -20) }
                ForEach(Reciter.all) { reciter in
                    ReciterCard(player: player, reciter: reciter)
                }
            }
            .padding(20)
        }
        .background(DesignTokens.paper.ignoresSafeArea())
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        .onDisappear { if player.previewing != nil { player.stop() } }
    }
}

private struct ReciterCard: View {
    @ObservedObject var player: RecitationPlayer
    let reciter: Reciter

    var body: some View {
        let chosen = player.reciter == reciter
        let playing = player.previewing == reciter && player.wantsPlayback
        HStack(spacing: 8) {
            Button { player.choose(reciter) } label: {
                HStack(spacing: 12) {
                    ReciterAvatar(reciter: reciter, size: 56)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(reciter.nameArabic)
                            .font(DesignTokens.arabic(20))
                            .foregroundColor(DesignTokens.ink)
                            .lineLimit(1)
                        Text(reciter.name)
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundColor(DesignTokens.ink)
                            .lineLimit(2)
                        HStack(spacing: 6) {
                            if chosen {
                                Image(systemName: "checkmark")
                                    .font(.system(size: 12, weight: .bold))
                            }
                            Text(chosen ? tr("reciter.selected") + " · " + reciter.details : reciter.details)
                                .font(.system(size: 13))
                                .lineLimit(1)
                        }
                        .foregroundColor(chosen ? DesignTokens.accent : DesignTokens.muted)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(chosen ? [.isSelected] : [])

            Button { player.togglePreview(reciter) } label: {
                Image(systemName: playing ? "pause.fill" : "play.fill")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(DesignTokens.accent)
                    .frame(width: 40, height: 40)
                    .background(Circle().fill(DesignTokens.accentTint))
                    .frame(width: 48, height: 48)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(playing ? tr("reciter.stop_sample") : tr("reciter.sample", reciter.name))
        }
        .padding(.leading, 12)
        .padding(.trailing, 4)
        .padding(.vertical, 12)
        .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(DesignTokens.surface))
        .overlay(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .strokeBorder(chosen ? DesignTokens.accent : DesignTokens.hairline, lineWidth: chosen ? 2 : 1)
        )
    }
}

/// The reciter's photo when the app has one (asset `reciter-<id>`), else the first letter of the Arabic name.
struct ReciterAvatar: View {
    let reciter: Reciter
    let size: CGFloat

    var body: some View {
        Group {
            if let photo = UIImage(named: "reciter-\(reciter.id)") {
                Image(uiImage: photo)
                    .resizable()
                    .scaledToFill()
            } else {
                Text(String(reciter.nameArabic.prefix(1)))
                    .font(DesignTokens.arabic(size * 0.42))
                    .foregroundColor(DesignTokens.accent)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(DesignTokens.accentTint)
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .accessibilityHidden(true)
    }
}

struct RecitationError: View {
    var body: some View {
        Label(tr("audio.unavailable"), systemImage: "exclamationmark.circle")
            .font(DesignTokens.caption)
            .foregroundColor(DesignTokens.streak)
            .padding(.horizontal, 20)
            .padding(.vertical, 8)
    }
}

// MARK: - Surfaces

extension View {
    /// White rounded card.
    func card(padding: CGFloat = DesignTokens.spacingXl, radius: CGFloat = DesignTokens.radiusCard) -> some View {
        self
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .fill(DesignTokens.surface)
            )
    }
}

/// Small uppercase label in accent color ("NOW READING").
struct Overline: View {
    let text: String
    var color: Color = DesignTokens.accent

    var body: some View {
        Text(text.uppercased())
            .font(DesignTokens.overline)
            .tracking(1)
            .foregroundColor(color)
    }
}

/// Pill with a book icon: "12 days" (the reading streak).
struct StreakPill: View {
    let text: String

    var body: some View {
        HStack(spacing: 6) {
            Image(systemName: "book.fill")
                .font(.system(size: 14, weight: .semibold))
                .foregroundColor(DesignTokens.streak)
            Text(text)
                .font(.system(size: 14, weight: .bold))
                .foregroundColor(DesignTokens.ink)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(Capsule().fill(DesignTokens.surface))
        .accessibilityElement(children: .combine)
    }
}

/// Plain white pill.
struct InfoPill: View {
    let text: String
    var body: some View {
        Text(text)
            .font(.system(size: 14, weight: .semibold))
            .foregroundColor(DesignTokens.ink)
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
            .background(Capsule().fill(DesignTokens.surface))
    }
}

/// Thin rounded progress bar.
struct LineProgress: View {
    let value: Double // 0...1
    var height: CGFloat = 6

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(DesignTokens.track)
                Capsule().fill(DesignTokens.accent)
                    .frame(width: max(0, min(1, value)) * geo.size.width)
                    .animation(.easeInOut(duration: 0.3), value: value)
            }
        }
        .frame(height: height)
        .accessibilityElement()
        .accessibilityValue(tr("common.percent", Int((value * 100).rounded())))
    }
}

/// Circular progress ring with a percentage label.
struct RingProgress: View {
    let value: Double
    var size: CGFloat = 64

    var body: some View {
        ZStack {
            Circle().stroke(DesignTokens.track, lineWidth: 6)
            Circle()
                .trim(from: 0, to: max(0, min(1, value)))
                .stroke(DesignTokens.accent, style: StrokeStyle(lineWidth: 6, lineCap: .round))
                .rotationEffect(.degrees(-90))
            Text("\(Int((value * 100).rounded()))%")
                .font(.system(size: 14, weight: .bold))
                .foregroundColor(DesignTokens.ink)
        }
        .frame(width: size, height: size)
        .accessibilityElement()
        .accessibilityLabel(tr("common.percent", Int((value * 100).rounded())))
    }
}

/// Step indicator used in onboarding ("Step 2 of 3" bars).
struct StepBars: View {
    let current: Int
    let total: Int

    var body: some View {
        HStack(spacing: 6) {
            ForEach(0..<total, id: \.self) { i in
                Capsule()
                    .fill(i < current ? DesignTokens.accent : DesignTokens.outline)
                    .frame(height: 4)
            }
        }
        .accessibilityElement()
        .accessibilityLabel(tr("onb.step", current, total))
    }
}

/// Segmented control drawn in the Tilawa style (white thumb on soft track).
struct TilawaSegmented<T: Hashable>: View {
    let options: [(T, String)]
    @Binding var selection: T
    var height: CGFloat = 44

    var body: some View {
        HStack(spacing: 4) {
            ForEach(options.indices, id: \.self) { index in
                let value = options[index].0
                let label = options[index].1
                let on = value == selection
                Button {
                    selection = value
                } label: {
                    Text(label)
                        .font(.system(size: 14, weight: on ? .bold : .semibold))
                        .foregroundColor(on ? DesignTokens.ink : DesignTokens.mutedStrong)
                        .frame(maxWidth: .infinity)
                        .frame(height: height)
                        .background(
                            RoundedRectangle(cornerRadius: DesignTokens.radiusSm, style: .continuous)
                                .fill(on ? DesignTokens.surface : Color.clear)
                                .shadow(color: on ? Color.black.opacity(0.08) : .clear, radius: 2, y: 1)
                        )
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .padding(4)
        .background(RoundedRectangle(cornerRadius: DesignTokens.radiusMd, style: .continuous).fill(DesignTokens.track))
    }
}

struct ReadingSessionLengthPicker: View {
    @Binding var length: ReadingSessionLength
    let language: Language

    var body: some View {
        let format = Localization.L("reading.session_minutes", language)
        TilawaSegmented(
            options: ReadingSessionLength.allCases.map { ($0, String(format: format, $0.rawValue)) },
            selection: $length
        )
        .accessibilityElement(children: .contain)
        .accessibilityLabel(Localization.L("reading.session_length", language))
    }
}

/// Small numbered verse badge.
struct VerseBadge: View {
    let number: Int
    var body: some View {
        HStack(spacing: 10) {
            Text("\(number)")
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(DesignTokens.accent)
                .frame(minWidth: 28, minHeight: 28)
                .background(Circle().fill(DesignTokens.accentTint))
            Rectangle().fill(DesignTokens.hairline).frame(height: 1)
        }
        .accessibilityLabel("Ayah \(number)")
    }
}

// MARK: - Translation

/// Translation text with footnote markers like "[2]" kept (QuranEnc asks that the text is not changed)
/// but drawn small and raised.
enum TranslationText {
    static func make(_ text: String) -> Text {
        var result = Text("")
        var rest = Substring(text)
        while let range = rest.range(of: #"\[\d+\]"#, options: .regularExpression) {
            result = result + Text(String(rest[rest.startIndex..<range.lowerBound]))
            let number = rest[range].dropFirst().dropLast()
            result = result + Text(String(number))
                .font(.system(size: 10, weight: .semibold))
                .foregroundColor(DesignTokens.accent)
                .baselineOffset(7)
            rest = rest[range.upperBound...]
        }
        return result + Text(String(rest))
    }

    /// Credit line for the bundled translation; the version comes from translation_info.txt.
    static let credit: String = {
        let info = Bundle.main.url(forResource: "translation_info", withExtension: "txt")
            .flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? ""
        var version = ""
        if let match = info.range(of: #"\(v[^)]+\)"#, options: .regularExpression) {
            version = String(info[match].dropFirst().dropLast())
            if let dash = version.range(of: "-csv") { version = String(version[..<dash.lowerBound]) }
        }
        return "Saheeh International, by Noor International Center, from QuranEnc.com \(version)"
            .trimmingCharacters(in: .whitespaces)
    }()
}

/// The translator's footnotes for a verse, collapsed behind a small link so a pause stays short.
struct FootnotesView: View {
    let text: String?
    @State private var open = false

    private var notes: [String] {
        (text ?? "").split(whereSeparator: \.isNewline).map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
    }

    var body: some View {
        if !notes.isEmpty {
            VStack(alignment: .leading, spacing: 6) {
                Button(open ? tr("notes.hide") : tr("notes.show", notes.count)) {
                    withAnimation(.easeInOut(duration: 0.2)) { open.toggle() }
                }
                .font(.system(size: 13, weight: .semibold))
                .foregroundColor(DesignTokens.accent)
                .buttonStyle(.plain)
                if open {
                    ForEach(notes, id: \.self) { note in
                        Text(note)
                            .font(.system(size: 12))
                            .foregroundColor(DesignTokens.muted)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
        }
    }
}

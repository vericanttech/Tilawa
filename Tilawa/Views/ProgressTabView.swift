import SwiftUI

/// "Progress": the Mushaf lighting up page by page, the streak, the last four weeks, and what the
/// current goal has built up.
/// (Named ProgressTabView so it does not clash with SwiftUI's ProgressView.)
struct ProgressTabView: View {
    @ObservedObject var appState: AppStateStore

    private let quran = QuranService.shared
    private let columns = Array(repeating: GridItem(.flexible(), spacing: 8), count: 7)

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 20) {
                Text("Progress")
                    .font(DesignTokens.largeTitle)
                    .foregroundColor(DesignTokens.ink)

                mushafCards
                streakCard
                heatmapCard
                HStack(spacing: 12) {
                    ForEach(stats, id: \.label) { stat in
                        statCard(stat)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, 32)
        }
        .background(DesignTokens.mist.ignoresSafeArea())
    }

    // MARK: Illuminated Mushaf

    private static let gold = Color(red: 217 / 255, green: 162 / 255, blue: 58 / 255)
    private static let goldText = Color(red: 138 / 255, green: 100 / 255, blue: 20 / 255)
    private static let goldTint = Color(red: 243 / 255, green: 231 / 255, blue: 201 / 255)
    private static let goldFrame = Color(red: 201 / 255, green: 162 / 255, blue: 74 / 255)
    private static let goldGround = Color(red: 251 / 255, green: 243 / 255, blue: 223 / 255)
    private static let unread = Color(red: 228 / 255, green: 223 / 255, blue: 210 / 255)

    /// Every page of the Mushaf, lit as it's read; a finished juz gets a gold frame.
    private var mushafCards: some View {
        let states = Mushaf.pageStates(appState.state.readAyahs)
        let lit = states.filter { $0 == .read }.count
        let today = Set(Mushaf.pagesLitToday(appState.state))
        let finishedJuz = (1...30).filter { Mushaf.pages(ofJuz: $0).allSatisfy { states[$0 - 1] == .read } }
        let percent = Int((Double(lit) / Double(Mushaf.pageCount) * 100).rounded())
        return VStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(alignment: .firstTextBaseline) {
                    Text("\(lit)")
                        .font(.system(size: 34, weight: .bold))
                        .foregroundColor(DesignTokens.accent)
                    Text("of 604 pages lit")
                        .font(.system(size: 14))
                        .foregroundColor(DesignTokens.muted)
                    Spacer()
                    Text(lit > 0 && percent == 0 ? "<1% of a khatm" : "\(percent)% of a khatm")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(Self.goldText)
                }
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(Self.unread)
                        Capsule().fill(DesignTokens.accent)
                            .frame(width: max(lit > 0 ? 6 : 0, geo.size.width * CGFloat(lit) / CGFloat(Mushaf.pageCount)))
                    }
                }
                .frame(height: 6)
                if !today.isEmpty || !finishedJuz.isEmpty {
                    HStack(spacing: 8) {
                        if !today.isEmpty {
                            chip(today.count == 1 ? "+1 page lit today" : "+\(today.count) pages lit today",
                                 color: Self.goldText, background: Self.goldTint)
                        }
                        if !finishedJuz.isEmpty {
                            chip(finishedJuz.count == 1 ? "Juz \(finishedJuz[0]) illuminated" : "\(finishedJuz.count) juz illuminated",
                                 color: DesignTokens.ink, background: DesignTokens.accentTint)
                        }
                    }
                } else if lit == 0 {
                    Text("Each page you finish lights up below.")
                        .font(DesignTokens.caption)
                        .foregroundColor(DesignTokens.muted)
                }
            }
            .card()

            VStack(alignment: .leading, spacing: 3) {
                ForEach(1...30, id: \.self) { juz in
                    let finished = finishedJuz.contains(juz)
                    HStack(spacing: 6) {
                        Text("\(juz)")
                            .font(.system(size: 8, weight: .semibold))
                            .foregroundColor(finished ? Self.goldText : DesignTokens.muted)
                            .frame(width: 16, alignment: .trailing)
                        HStack(spacing: 2) {
                            ForEach(Array(Mushaf.pages(ofJuz: juz)), id: \.self) { page in
                                RoundedRectangle(cornerRadius: 2)
                                    .fill(color(page: page, state: states[page - 1], today: today))
                                    .frame(width: 8, height: 8)
                            }
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, 4)
                    .padding(.vertical, 1)
                    .background(RoundedRectangle(cornerRadius: 4).fill(finished ? Self.goldGround : .clear))
                    .overlay(RoundedRectangle(cornerRadius: 4).stroke(finished ? Self.goldFrame : .clear, lineWidth: 1))
                }
                HStack(spacing: 12) {
                    legend(DesignTokens.accent, "Read")
                    legend(DesignTokens.accent.opacity(0.35), "Started")
                    legend(Self.gold, "Today")
                }
                .padding(.top, 8)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("\(lit) of 604 Mushaf pages read" + (finishedJuz.isEmpty ? "" : ", \(finishedJuz.count) juz complete"))
            .card()
        }
    }

    private func color(page: Int, state: Mushaf.PageState, today: Set<Int>) -> Color {
        switch state {
        case .read: return today.contains(page) ? Self.gold : DesignTokens.accent
        case .partial: return DesignTokens.accent.opacity(0.35)
        case .unread: return Self.unread
        }
    }

    private func chip(_ text: String, color: Color, background: Color) -> some View {
        Text(text)
            .font(.system(size: 12, weight: .semibold))
            .foregroundColor(color)
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(Capsule().fill(background))
    }

    private func legend(_ color: Color, _ label: String) -> some View {
        HStack(spacing: 5) {
            RoundedRectangle(cornerRadius: 2).fill(color).frame(width: 8, height: 8)
            Text(label).font(.system(size: 11)).foregroundColor(DesignTokens.muted)
        }
    }

    private var streakCard: some View {
        let s = appState.state
        return HStack(spacing: 16) {
            Image(systemName: "flame.fill")
                .font(.system(size: 26))
                .foregroundColor(DesignTokens.streak)
                .frame(width: 56, height: 56)
                .background(Circle().fill(DesignTokens.streakTint))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(s.streakDays == 1 ? "1 day" : "\(s.streakDays) days")
                    .font(.system(size: 26, weight: .bold))
                    .foregroundColor(DesignTokens.ink)
                Text("Current streak · longest \(max(s.longestStreak, s.streakDays))")
                    .font(DesignTokens.caption)
                    .foregroundColor(DesignTokens.muted)
            }
            Spacer()
        }
        .card()
    }

    private var heatmapCard: some View {
        let days = StatsService.shared.history(days: 28, state: appState.state)
        let maxDay = max(1, days.max() ?? 1)
        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("Last 4 weeks")
                    .font(DesignTokens.headline)
                    .foregroundColor(DesignTokens.ink)
                Spacer()
                Text("\(days.filter { $0 > 0 }.count) of 28 days")
                    .font(DesignTokens.caption)
                    .foregroundColor(DesignTokens.muted)
            }
            LazyVGrid(columns: columns, spacing: 8) {
                ForEach(days.indices, id: \.self) { i in
                    RoundedRectangle(cornerRadius: 6, style: .continuous)
                        .fill(color(for: days[i], max: maxDay))
                        .aspectRatio(1, contentMode: .fit)
                        .overlay(
                            RoundedRectangle(cornerRadius: 6, style: .continuous)
                                .stroke(i == days.count - 1 ? DesignTokens.ink.opacity(0.4) : .clear, lineWidth: 1.5)
                        )
                }
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("Read on \(days.filter { $0 > 0 }.count) of the last 28 days")
            HStack(spacing: 6) {
                Text("Less").font(.system(size: 11)).foregroundColor(DesignTokens.muted)
                ForEach(0..<DesignTokens.heat.count, id: \.self) { i in
                    RoundedRectangle(cornerRadius: 3).fill(DesignTokens.heat[i]).frame(width: 12, height: 12)
                }
                Text("More").font(.system(size: 11)).foregroundColor(DesignTokens.muted)
            }
            .accessibilityHidden(true)
        }
        .card()
    }

    private func color(for count: Int, max: Int) -> Color {
        guard count > 0 else { return DesignTokens.heat[0] }
        let ratio = Double(count) / Double(max)
        if ratio > 0.66 { return DesignTokens.heat[3] }
        if ratio > 0.33 { return DesignTokens.heat[2] }
        return DesignTokens.heat[1]
    }

    private struct Stat { let value: String; let label: String }

    private var stats: [Stat] {
        let s = appState.state
        let surah = quran.surah(id: s.selectedSurahId)
        switch s.goal {
        case .review:
            let strong = surah.map { StatsService.shared.strongVerseCount(in: $0, state: s) } ?? 0
            return [
                Stat(value: "\(strong)/\(surah?.totalVerses ?? 0)", label: "Verses strong"),
                Stat(value: "\(s.totalReviews)", label: "Reviews done"),
            ]
        case .familiar:
            return [
                Stat(value: "\(s.timesThroughSurah)×", label: "Through \(surah?.name ?? "the surah")"),
                Stat(value: "\(s.totalAyahsRead)", label: "Verses read"),
            ]
        case .meaning:
            return [
                Stat(value: "\(s.totalAyahsRead)", label: "Verses understood"),
                Stat(value: "\(s.surahsCompleted)", label: "Surahs finished"),
            ]
        }
    }

    private func statCard(_ stat: Stat) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(stat.value)
                .font(.system(size: 26, weight: .bold))
                .foregroundColor(DesignTokens.ink)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
            Text(stat.label)
                .font(DesignTokens.caption)
                .foregroundColor(DesignTokens.muted)
                .lineLimit(2)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .card(padding: 18, radius: DesignTokens.radiusXl)
    }
}

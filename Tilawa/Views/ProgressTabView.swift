import SwiftUI

/// "Progress": the Mushaf filling in page by page, this week's reading (the streak lives here), and
/// what the current goal has built up.
/// (Named ProgressTabView so it does not clash with SwiftUI's ProgressView.)
struct ProgressTabView: View {
    @ObservedObject var appState: AppStateStore

    private let quran = QuranService.shared
    /// The picture of the Mushaf card and page map, while the share sheet is open.
    @State private var sharing: SharedImage?

    /// Pages finished today: the app's warm streak colour, a little lighter so it reads as a square.
    private static let todayPage = Color(red: 201 / 255, green: 138 / 255, blue: 62 / 255)

    var body: some View {
        let states = Mushaf.pageStates(appState.state.readAyahs)
        let finishedJuz = (1...30).filter { Mushaf.pages(ofJuz: $0).allSatisfy { states[$0 - 1] == .read } }
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Text(tr("tab.progress"))
                        .font(DesignTokens.largeTitle)
                        .foregroundColor(DesignTokens.ink)
                    Spacer()
                    Button {
                        sharing = shareImage(states: states, finishedJuz: finishedJuz).map(SharedImage.init)
                    } label: {
                        Image(systemName: "square.and.arrow.up")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundColor(DesignTokens.ink)
                            .frame(width: 44, height: 44)
                            .background(Circle().fill(DesignTokens.surface))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(tr("progress.share"))
                }

                mushafCard(states: states)
                pageByPageCard(states: states, finishedJuz: finishedJuz)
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
        .sheet(item: $sharing) { shared in
            ActivityView(items: [shared.image])
                .ignoresSafeArea()
        }
    }

    /// The Mushaf card and the page map as a picture: on the app's background with a margin, and "Tilawa"
    /// underneath so whoever receives it knows where it's from.
    @MainActor
    private func shareImage(states: [Mushaf.PageState], finishedJuz: [Int]) -> UIImage? {
        let content = VStack(alignment: .leading, spacing: 16) {
            mushafCard(states: states)
            pageByPageCard(states: states, finishedJuz: finishedJuz)
            Text(tr("share.mark"))
                .font(.system(size: 15, weight: .bold))
                .tracking(2)
                .foregroundColor(DesignTokens.accent)
                .frame(maxWidth: .infinity)
                .padding(.top, 8)
        }
        .padding(20)
        .frame(width: UIScreen.main.bounds.width)
        .background(DesignTokens.mist)
        let renderer = ImageRenderer(content: content)
        renderer.scale = UIScreen.main.scale
        return renderer.uiImage
    }

    // MARK: The Mushaf and this week

    /// The streak as it stands today: it holds through yesterday, so a day isn't lost before it ends.
    private var currentStreak: Int {
        let s = appState.state
        guard let last = s.lastReadDate else { return 0 }
        let cal = Calendar.current
        let days = cal.dateComponents([.day], from: cal.startOfDay(for: last), to: cal.startOfDay(for: Date())).day ?? 0
        return days <= 1 ? s.streakDays : 0
    }

    private func mushafCard(states: [Mushaf.PageState]) -> some View {
        let s = appState.state
        let read = states.filter { $0 == .read }.count
        let today = Mushaf.pagesLitToday(s).count
        let share = Double(read) / Double(Mushaf.pageCount)
        let percent = Int((share * 100).rounded())
        let streak = currentStreak
        let longest = max(s.longestStreak, streak)
        let week = StatsService.shared.history(days: 7, state: s)
        let maxDay = max(1, week.max() ?? 1)
        let cal = Calendar.current
        let todayStart = cal.startOfDay(for: Date())
        let weekday = DateFormatter()
        weekday.locale = L10n.locale
        weekday.setLocalizedDateFormatFromTemplate("EEE")
        return VStack(alignment: .leading, spacing: 16) {
            HStack(spacing: 16) {
                VStack(alignment: .leading, spacing: 4) {
                    Overline(text: tr("mushaf.title"))
                    HStack(alignment: .firstTextBaseline, spacing: 6) {
                        Text("\(read)")
                            .font(.system(size: 34, weight: .bold))
                            .foregroundColor(DesignTokens.ink)
                        Text(tr("mushaf.of_pages").trimmingCharacters(in: .whitespaces))
                            .font(.system(size: 15))
                            .foregroundColor(DesignTokens.muted)
                    }
                    if today > 0 {
                        Text(tr("mushaf.today", today))
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(DesignTokens.streak)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 4)
                            .background(Capsule().fill(DesignTokens.streakTint))
                    } else if read == 0 {
                        Text(tr("mushaf.fills_in"))
                            .font(DesignTokens.caption)
                            .foregroundColor(DesignTokens.muted)
                    }
                }
                Spacer(minLength: 0)
                ZStack {
                    Circle().stroke(DesignTokens.track, lineWidth: 7)
                    Circle()
                        .trim(from: 0, to: read > 0 ? max(0.012, share) : 0)
                        .stroke(DesignTokens.accent, style: StrokeStyle(lineWidth: 7, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                    VStack(spacing: 0) {
                        Text(read > 0 && percent == 0 ? "<1%" : "\(percent)%")
                            .font(.system(size: 17, weight: .bold))
                            .foregroundColor(DesignTokens.ink)
                        Text(tr("mushaf.khatm"))
                            .font(.system(size: 9))
                            .foregroundColor(DesignTokens.muted)
                    }
                }
                .frame(width: 72, height: 72)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(tr("mushaf.khatm_desc", percent))
            }

            Rectangle().fill(DesignTokens.hairline).frame(height: 1)

            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Overline(text: tr("week.title"))
                    Spacer()
                    HStack(spacing: 6) {
                        Image(systemName: "book.fill")
                            .font(.system(size: 12, weight: .semibold))
                            .accessibilityHidden(true)
                        Text(streak == 0 ? trp("week.longest", longest) : trp("week.in_a_row", streak))
                            .font(.system(size: 13, weight: .semibold))
                    }
                    .foregroundColor(DesignTokens.streak)
                }
                HStack(spacing: 8) {
                    ForEach(0..<7, id: \.self) { i in
                        let count = week[i]
                        let isToday = i == 6
                        let day = cal.date(byAdding: .day, value: i - 6, to: todayStart) ?? todayStart
                        let level = heatLevel(count, max: maxDay)
                        VStack(spacing: 6) {
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(DesignTokens.heat[level])
                                .aspectRatio(1, contentMode: .fit)
                                .overlay(
                                    Text(count > 0 ? "\(count)" : "")
                                        .font(.system(size: 11, weight: .semibold))
                                        .foregroundColor(level >= 2 ? .white : DesignTokens.onAccentTint)
                                        .minimumScaleFactor(0.7)
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .stroke(isToday ? DesignTokens.streak : .clear, lineWidth: 1.5)
                                        .padding(-3)
                                )
                            Text(isToday ? tr("week.today_short") : weekday.string(from: day))
                                .font(.system(size: 11, weight: isToday ? .semibold : .regular))
                                .foregroundColor(isToday ? DesignTokens.streak : DesignTokens.muted)
                                .lineLimit(1)
                                .minimumScaleFactor(0.8)
                        }
                        .frame(maxWidth: .infinity)
                    }
                }
                .padding(.horizontal, 3)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(tr("week.read_on", week.filter { $0 > 0 }.count))
                // Only after a break: a gentle nudge, no "streak lost".
                if streak == 0 && week[6] == 0 {
                    Text(tr("week.new_run"))
                        .font(DesignTokens.caption)
                        .foregroundColor(DesignTokens.muted)
                }
            }
        }
        .card()
    }

    private func heatLevel(_ count: Int, max: Int) -> Int {
        guard count > 0 else { return 0 }
        let ratio = Double(count) / Double(max)
        if ratio > 0.66 { return 3 }
        if ratio > 0.33 { return 2 }
        return 1
    }

    // MARK: Page by page

    /// Every page of the Mushaf by juz: read, started, finished today; a finished juz is shaded. Straight on
    /// the background (no card) so the pages get the full width; each is drawn page-shaped, taller than wide.
    private func pageByPageCard(states: [Mushaf.PageState], finishedJuz: [Int]) -> some View {
        let today = Set(Mushaf.pagesLitToday(appState.state))
        let read = states.filter { $0 == .read }.count
        let widest = (1...30).map { Mushaf.pages(ofJuz: $0).count }.max() ?? 23
        // The widest juz fills the row: screen margins 40, row padding 8, label 16, gap 6, 2.5 between pages.
        let width = UIScreen.main.bounds.width - 40 - 8 - 16 - 6 - 2.5 * CGFloat(widest - 1)
        let cell = max(8, floor(width / CGFloat(widest) * 2) / 2)
        return VStack(alignment: .leading, spacing: 12) {
            HStack {
                Overline(text: tr("map.title"))
                    .padding(.leading, 4)
                Spacer()
                if !finishedJuz.isEmpty {
                    Text(finishedJuz.count == 1 ? tr("map.juz_complete", finishedJuz[0]) : trp("map.juz_count", finishedJuz.count))
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundColor(DesignTokens.onAccentTint)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(Capsule().fill(DesignTokens.accentTint))
                }
            }
            VStack(alignment: .leading, spacing: 3) {
                ForEach(1...30, id: \.self) { juz in
                    let finished = finishedJuz.contains(juz)
                    HStack(spacing: 6) {
                        Text("\(juz)")
                            .font(.system(size: 10, weight: .bold))
                            .foregroundColor(finished ? DesignTokens.accent : DesignTokens.muted)
                            .frame(width: 16, alignment: .trailing)
                        HStack(spacing: 2.5) {
                            ForEach(Array(Mushaf.pages(ofJuz: juz)), id: \.self) { page in
                                RoundedRectangle(cornerRadius: 2.5)
                                    .fill(color(page: page, state: states[page - 1], today: today))
                                    .frame(width: cell, height: (cell * 1.35).rounded())
                            }
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, 4)
                    .padding(.vertical, 2)
                    .background(RoundedRectangle(cornerRadius: 6).fill(finished ? DesignTokens.accentTint : .clear))
                }
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(tr("map.desc", read) + (finishedJuz.isEmpty ? "" : ", " + trp("map.juz_count", finishedJuz.count)))
            HStack(spacing: 14) {
                legend(DesignTokens.accent, tr("map.read"))
                legend(DesignTokens.heat[1], tr("map.started"))
                legend(Self.todayPage, tr("map.today"))
            }
            .padding(.leading, 4)
            .accessibilityHidden(true)
        }
        .padding(.top, 4)
    }

    private func color(page: Int, state: Mushaf.PageState, today: Set<Int>) -> Color {
        switch state {
        case .read: return today.contains(page) ? Self.todayPage : DesignTokens.accent
        case .partial: return DesignTokens.heat[1]
        case .unread: return DesignTokens.track
        }
    }

    private func legend(_ color: Color, _ label: String) -> some View {
        HStack(spacing: 5) {
            RoundedRectangle(cornerRadius: 2.5).fill(color).frame(width: 9, height: 9)
            Text(label).font(.system(size: 11)).foregroundColor(DesignTokens.muted)
        }
    }

    // MARK: Goal

    private struct Stat { let value: String; let label: String }

    private var stats: [Stat] {
        let s = appState.state
        let surah = quran.surah(id: s.selectedSurahId)
        switch s.goal {
        case .review:
            let strong = surah.map { StatsService.shared.strongVerseCount(in: $0, state: s) } ?? 0
            return [
                Stat(value: "\(strong)/\(surah?.totalVerses ?? 0)", label: tr("stat.strong")),
                Stat(value: "\(s.totalReviews)", label: tr("stat.reviews")),
            ]
        case .familiar:
            return [
                Stat(value: "\(s.timesThroughSurah)×", label: tr("stat.through", surah?.title ?? tr("stat.the_surah"))),
                Stat(value: "\(s.totalAyahsRead)", label: tr("stat.verses_read")),
            ]
        case .meaning:
            return [
                Stat(value: "\(s.totalAyahsRead)", label: tr("stat.understood")),
                Stat(value: "\(s.surahsCompleted)", label: tr("stat.surahs_finished")),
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

private struct SharedImage: Identifiable {
    let id = UUID()
    let image: UIImage
}

/// The system share sheet.
private struct ActivityView: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}

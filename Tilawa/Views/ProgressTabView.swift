import SwiftUI

/// "Progress": the Mushaf filling in page by page, this week's reading (the streak lives here), and
/// what the current goal has built up.
/// (Named ProgressTabView so it does not clash with SwiftUI's ProgressView.)
struct ProgressTabView: View {
    @ObservedObject var appState: AppStateStore

    private let quran = QuranService.shared
    /// The picture of the Mushaf card and page map, while the share sheet is open.
    @State private var sharing: SharedImage?
    @State private var showingKhatmSheet = false
    /// The juz whose sheet is open.
    @State private var openJuz: OpenJuz?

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
                if appState.state.khatm != nil {
                    KhatmPlanCard(appState: appState) { showingKhatmSheet = true }
                }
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
        .sheet(isPresented: $showingKhatmSheet) { KhatmSheet(appState: appState) }
        .sheet(item: $openJuz) { open in
            JuzSheet(appState: appState, juz: open.id, todayColor: Self.todayPage)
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
                    .contentShape(Rectangle())
                    .onTapGesture { openJuz = OpenJuz(id: juz) }
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(tr("khatm.juz", juz))
                    .accessibilityAddTraits(.isButton)
                }
            }
            .accessibilityElement(children: .contain)
            .accessibilityLabel(tr("map.desc", read) + (finishedJuz.isEmpty ? "" : ", " + trp("map.juz_count", finishedJuz.count)))
            HStack(spacing: 14) {
                legend(DesignTokens.accent, tr("map.read"))
                legend(DesignTokens.heat[1], tr("map.started"))
                legend(Self.todayPage, tr("map.today"))
            }
            .padding(.leading, 4)
            .accessibilityHidden(true)
            Text(tr("map.tap_hint"))
                .font(.system(size: 12))
                .foregroundColor(DesignTokens.muted)
                .padding(.leading, 4)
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

// MARK: - Khatm (الختمة)

/// "12 Jan 2027", in the app language.
func khatmDate(_ date: Date) -> String {
    date.formatted(Date.FormatStyle(date: .abbreviated, time: .omitted).locale(L10n.locale))
}

/// Today: the pages to read today to finish the khatm on time, and a way in.
struct KhatmCard: View {
    @ObservedObject var appState: AppStateStore
    @ObservedObject var shield: ShieldService
    let plan: KhatmPlan
    let now: Date
    let onEdit: () -> Void

    var body: some View {
        let today = Khatm.today(plan, now: now)
        let page = Khatm.currentPage(plan)
        let done = Khatm.pagesDone(plan), total = Khatm.totalPages(plan)
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Overline(text: tr("khatm.by", khatmDate(plan.endDay)))
                Spacer()
                Button(tr("common.edit"), action: onEdit)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(DesignTokens.accent)
                    .buttonStyle(.plain)
            }
            .padding(.bottom, 8)
            if Khatm.isComplete(plan) {
                Text(tr("khatm.complete"))
                    .font(.system(size: 22, weight: .bold))
                    .foregroundColor(DesignTokens.ink)
                Text(tr("khatm.complete_sub"))
                    .font(.system(size: 14))
                    .foregroundColor(DesignTokens.muted)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 4)
                Button(tr("khatm.start_another"), action: onEdit)
                    .buttonStyle(SoftButtonStyle(height: 48))
                    .padding(.top, 16)
            } else {
                if today.overdue {
                    Text(tr("khatm.ended", khatmDate(plan.endDay)))
                        .font(.system(size: 20, weight: .bold))
                        .foregroundColor(DesignTokens.ink)
                    Text(trp("khatm.pages_to_go", Khatm.pagesLeft(plan)) + " " + tr("khatm.new_date_hint"))
                        .font(.system(size: 14))
                        .foregroundColor(DesignTokens.muted)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.top, 4)
                } else if today.left > 0 {
                    Text(trp("khatm.pages_today", today.left))
                        .font(.system(size: 22, weight: .bold))
                        .foregroundColor(DesignTokens.ink)
                    Text(tr("mushaf.page_juz", page, Mushaf.juz(page: page)))
                        .font(.system(size: 14))
                        .foregroundColor(DesignTokens.muted)
                        .padding(.top, 2)
                } else {
                    HStack(spacing: 10) {
                        Image(systemName: "checkmark")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(.white)
                            .frame(width: 28, height: 28)
                            .background(Circle().fill(DesignTokens.accent))
                        Text(tr("khatm.done_today"))
                            .font(.system(size: 20, weight: .bold))
                            .foregroundColor(DesignTokens.ink)
                    }
                    Text(tr("khatm.done_today_sub"))
                        .font(.system(size: 14))
                        .foregroundColor(DesignTokens.muted)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.top, 6)
                }
                LineProgress(value: Double(done) / Double(max(total, 1)))
                    .padding(.top, 14)
                Text(tr("khatm.progress", done, total) + (today.daysLeft > 0 ? " · " + trp("khatm.days_left", today.daysLeft) : ""))
                    .font(.system(size: 13))
                    .foregroundColor(DesignTokens.muted)
                    .padding(.top, 8)
                Group {
                    if today.overdue {
                        Button(tr("khatm.new_date"), action: onEdit)
                            .buttonStyle(PrimaryButtonStyle(height: 48))
                    } else if today.left > 0 {
                        Button(today.read > 0 ? tr("wird.continue") : tr("khatm.read"), action: read)
                            .buttonStyle(PrimaryButtonStyle(height: 48, enabled: canOpen))
                            .disabled(!canOpen)
                    } else {
                        Button(tr("khatm.read_more"), action: read)
                            .buttonStyle(SoftButtonStyle(height: 48))
                            .disabled(!canOpen)
                    }
                }
                .padding(.top, 16)
            }
        }
        .card()
    }

    private var canOpen: Bool { !Features.appPausing || shield.canStartNewGate || !shield.hasAppsToShield }

    private func read() {
        appState.gateWird = .khatm
        Analytics.nextSource = "khatm_card"
        shield.userRequestedReadingGate = true
        shield.skipGateAfterAddingApps = false
    }
}

/// The plan in a line, for the Khatm row in Settings.
func khatmSummary(_ plan: KhatmPlan?) -> String {
    guard let plan else { return tr("khatm.not_set") }
    if Khatm.isComplete(plan) { return tr("khatm.complete") }
    if Khatm.today(plan).overdue { return tr("khatm.ended", khatmDate(plan.endDay)) }
    return tr("khatm.by_date", khatmDate(plan.endDay)) + " · " + tr("khatm.progress", Khatm.pagesDone(plan), Khatm.totalPages(plan))
}

/// The plan in a line (Progress, Settings), or an invitation to set one (Today, Settings).
struct KhatmPlanCard: View {
    @ObservedObject var appState: AppStateStore
    let onOpen: () -> Void

    var body: some View {
        Button(action: onOpen) {
            VStack(alignment: .leading, spacing: 0) {
                Overline(text: tr("khatm.title"))
                    .padding(.bottom, 6)
                if let plan = appState.state.khatm {
                    let today = Khatm.today(plan)
                    let complete = Khatm.isComplete(plan)
                    let done = Khatm.pagesDone(plan), total = Khatm.totalPages(plan)
                    Text(complete ? tr("khatm.complete")
                         : today.overdue ? tr("khatm.ended", khatmDate(plan.endDay))
                         : tr("khatm.by_date", khatmDate(plan.endDay)))
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(DesignTokens.ink)
                    Text(tr("khatm.progress", done, total)
                         + (today.daysLeft > 0 && !complete ? " · " + trp("khatm.per_day", Khatm.perDay(pages: Khatm.pagesLeft(plan), days: today.daysLeft)) : ""))
                        .font(.system(size: 14))
                        .foregroundColor(DesignTokens.muted)
                        .padding(.top, 2)
                    LineProgress(value: Double(done) / Double(max(total, 1)))
                        .padding(.top, 12)
                } else {
                    Text(tr("khatm.plan"))
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(DesignTokens.ink)
                    Text(tr("khatm.plan_sub"))
                        .font(.system(size: 14))
                        .foregroundColor(DesignTokens.muted)
                        .fixedSize(horizontal: false, vertical: true)
                        .multilineTextAlignment(.leading)
                        .padding(.top, 4)
                    Text(tr("khatm.plan_button"))
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundColor(DesignTokens.accent)
                        .frame(maxWidth: .infinity)
                        .frame(height: 48)
                        .overlay(
                            RoundedRectangle(cornerRadius: DesignTokens.radiusLg, style: .continuous)
                                .stroke(DesignTokens.accent, lineWidth: 1.5)
                        )
                        .padding(.top, 14)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .card()
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// Setting up (or changing) a khatm: when to finish, and where to start.
struct KhatmSheet: View {
    @ObservedObject var appState: AppStateStore
    @Environment(\.dismiss) private var dismiss

    private let existing: KhatmPlan?
    private let ramadan = Khatm.daysUntilRamadan()
    @State private var days: Int
    @State private var juz = 1
    @State private var confirmStop = false

    init(appState: AppStateStore) {
        self.appState = appState
        let plan = appState.state.khatm.flatMap { Khatm.isComplete($0) ? nil : $0 }
        existing = plan
        let choices = [30, 60, 90] + [Khatm.daysUntilRamadan()].compactMap { $0 }
        let current = plan.map { Khatm.daysLeft($0) }
        _days = State(initialValue: current.flatMap { choices.contains($0) ? $0 : nil } ?? 30)
    }

    var body: some View {
        let startPage = Mushaf.pages(ofJuz: juz).lowerBound
        let pages = existing.map { Khatm.pagesLeft($0) } ?? (Mushaf.pageCount - startPage + 1)
        let end = Calendar.current.date(byAdding: .day, value: days - 1, to: Calendar.current.startOfDay(for: Date())) ?? Date()
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 16) {
                VStack(alignment: .leading, spacing: 6) {
                    Text(existing == nil ? tr("khatm.plan") : tr("khatm.change"))
                        .font(.system(size: 22, weight: .bold))
                        .foregroundColor(DesignTokens.ink)
                    Text(tr("khatm.plan_sub"))
                        .font(.system(size: 14))
                        .foregroundColor(DesignTokens.muted)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Text(tr("khatm.finish_in"))
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(DesignTokens.ink)
                TilawaSegmented(options: [30, 60, 90].map { ($0, trp("khatm.days", $0)) }, selection: $days)
                // Ramadan is the season for a khatm: finishing the day before it begins.
                if let ramadan {
                    let on = days == ramadan
                    Button { days = ramadan } label: {
                        HStack {
                            Text(tr("khatm.ramadan"))
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundColor(on ? DesignTokens.onAccentTint : DesignTokens.ink)
                            Spacer()
                            Text(trp("khatm.days", ramadan))
                                .font(.system(size: 14))
                                .foregroundColor(on ? DesignTokens.onAccentTint : DesignTokens.muted)
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 12)
                        .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(on ? DesignTokens.accentTint : DesignTokens.surfaceMuted))
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
                if existing == nil {
                    Text(tr("khatm.start_at"))
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(DesignTokens.ink)
                    HStack {
                        Text(tr("khatm.page", startPage))
                            .font(.system(size: 15))
                            .foregroundColor(DesignTokens.muted)
                        Spacer()
                        juzStep("minus", tr("khatm.earlier_juz")) { juz = max(1, juz - 1) }
                        Text(tr("khatm.juz", juz))
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundColor(DesignTokens.ink)
                            .frame(width: 80)
                        juzStep("plus", tr("khatm.later_juz")) { juz = min(30, juz + 1) }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(DesignTokens.surfaceMuted))
                }
                Text(tr("khatm.summary", trp("khatm.per_day", Khatm.perDay(pages: pages, days: days)), khatmDate(end)))
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(DesignTokens.accent)
                Button(existing == nil ? tr("khatm.start") : tr("common.save")) {
                    if existing == nil { appState.startKhatm(page: startPage, days: days) } else { appState.rescheduleKhatm(days: days) }
                    dismiss()
                }
                .buttonStyle(PrimaryButtonStyle())
                if appState.state.khatm != nil {
                    Button {
                        if confirmStop { appState.stopKhatm(); dismiss() } else { confirmStop = true }
                    } label: {
                        Text(confirmStop ? tr("khatm.stop_confirm") : tr("khatm.stop"))
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundColor(confirmStop ? DesignTokens.streak : DesignTokens.muted)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(20)
        }
        .background(DesignTokens.surface.ignoresSafeArea())
    }

    private func juzStep(_ icon: String, _ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 15, weight: .semibold))
                .foregroundColor(DesignTokens.accent)
                .frame(width: 36, height: 36)
                .background(Circle().fill(DesignTokens.surface))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

/// A juz picked on the Progress map (for `.sheet(item:)`).
struct OpenJuz: Identifiable { let id: Int }

/// One juz from the Progress map: its pages and surahs. Tapping one opens it right here, in the same sheet,
/// to read page by page; "I read this page" lights it on the map and turns to the next. The main surah, the
/// wird and the khatm plan don't move back.
struct JuzSheet: View {
    @ObservedObject var appState: AppStateStore
    @ObservedObject private var recitation = RecitationPlayer.shared
    let juz: Int
    let todayColor: Color

    /// The page being read, or nil for the juz overview.
    @State private var reading: Int?
    /// Shown on the next page after "I read this page".
    @State private var marked: Int?
    private let quran = QuranService.shared

    var body: some View {
        let states = Mushaf.pageStates(appState.state.readAyahs)
        Group {
            if let page = reading {
                reader(page: page, states: states)
            } else {
                overview(states: states)
            }
        }
        .background(DesignTokens.paper.ignoresSafeArea())
        .presentationDetents([.large])
        .onChange(of: reading) { _ in recitation.stop() }
        .onDisappear { recitation.stop() }
    }

    // MARK: Overview

    private func overview(states: [Mushaf.PageState]) -> some View {
        let pages = Array(Mushaf.pages(ofJuz: juz))
        let read = pages.filter { states[$0 - 1] == .read }.count
        let today = Set(Mushaf.pagesLitToday(appState.state))
        let unread = Mushaf.nextUnread(appState.state.readAyahs, in: Mushaf.indices(ofJuz: juz))
        return ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 16) {
                VStack(alignment: .leading, spacing: 6) {
                    Text(tr("khatm.juz", juz))
                        .font(.system(size: 22, weight: .bold))
                        .foregroundColor(DesignTokens.ink)
                    Text(tr("juz.pages_read", read, pages.count) + " · " + tr("juz.pick_page"))
                        .font(.system(size: 14))
                        .foregroundColor(DesignTokens.muted)
                }
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 5), spacing: 6) {
                    ForEach(pages, id: \.self) { page in
                        let style = colors(states[page - 1], today: today.contains(page))
                        Button {
                            open(page)
                        } label: {
                            RoundedRectangle(cornerRadius: 8, style: .continuous)
                                .fill(style.0)
                                .aspectRatio(1.25, contentMode: .fit)
                                .overlay {
                                    Text("\(page)")
                                        .font(.system(size: 14, weight: .semibold))
                                        .monospacedDigit()
                                        .foregroundColor(style.1)
                                        .lineLimit(1)
                                }
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(tr("juz.page", page))
                    }
                }
                Text(tr("juz.surahs"))
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(DesignTokens.ink)
                VStack(spacing: 0) {
                    ForEach(Array(Mushaf.surahs(inJuz: juz).enumerated()), id: \.offset) { i, ref in
                        if let surah = quran.surah(id: ref.surah) {
                            if i > 0 { Divider() }
                            Button {
                                open(Mushaf.page(surah: ref.surah, ayah: ref.ayah))
                            } label: {
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text("\(surah.id). \(surah.title)")
                                            .font(.system(size: 15, weight: .semibold))
                                            .foregroundColor(DesignTokens.ink)
                                        if ref.ayah > 1 {
                                            Text(tr("juz.from_ayah", ref.ayah))
                                                .font(.system(size: 13))
                                                .foregroundColor(DesignTokens.muted)
                                        }
                                    }
                                    Spacer()
                                    Image(systemName: "chevron.forward")
                                        .font(.system(size: 13, weight: .semibold))
                                        .foregroundColor(DesignTokens.muted)
                                }
                                .padding(.horizontal, 16)
                                .padding(.vertical, 12)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(DesignTokens.surface))
                if let main = quran.surah(id: appState.state.selectedSurahId) {
                    Text(tr("juz.note", main.title))
                        .font(.system(size: 13))
                        .foregroundColor(DesignTokens.muted)
                }
                if let unread {
                    let ref = Mushaf.ref(unread)
                    let page = Mushaf.page(surah: ref.surah, ayah: ref.ayah)
                    let fresh = read == 0 && states[page - 1] == .unread
                    Button(tr(fresh ? "juz.start" : "juz.continue", page)) { open(page) }
                        .buttonStyle(PrimaryButtonStyle(height: 52))
                } else {
                    Button(tr("juz.again")) { open(pages.first ?? 1) }
                        .buttonStyle(SoftButtonStyle(height: 52))
                }
            }
            .padding(24)
        }
    }

    private func open(_ page: Int) {
        marked = nil
        reading = page
    }

    private func colors(_ state: Mushaf.PageState, today: Bool) -> (Color, Color) {
        switch state {
        case .read: return (today ? todayColor : DesignTokens.accent, DesignTokens.paper)
        case .partial: return (DesignTokens.heat[1], DesignTokens.ink)
        case .unread: return (DesignTokens.surface, DesignTokens.muted)
        }
    }

    // MARK: Reading a page

    private struct Run: Identifiable {
        let id: Int
        let surah: Surah
        let verses: [Verse]
    }

    /// The page's verses, in runs from the same surah.
    private func runs(page: Int) -> [Run] {
        var result: [Run] = []
        for ref in Mushaf.refs(onPage: page, quran: quran) {
            guard let surah = quran.surah(id: ref.surah), let verse = surah.verses.first(where: { $0.id == ref.ayah }) else { continue }
            if let last = result.last, last.surah.id == surah.id {
                result[result.count - 1] = Run(id: last.id, surah: surah, verses: last.verses + [verse])
            } else {
                result.append(Run(id: result.count, surah: surah, verses: [verse]))
            }
        }
        return result
    }

    /// One Mushaf page: the whole page as in the Mushaf, or verse by verse for other readers.
    private func reader(page: Int, states: [Mushaf.PageState]) -> some View {
        let isRead = states[page - 1] == .read
        let note = marked.map { tr("juz.page_marked", $0) } ?? (isRead ? tr("map.read") : nil)
        return VStack(spacing: 0) {
            HStack(spacing: 8) {
                circleButton("arrow.backward", tr("juz.all_pages"), enabled: true) { reading = nil }
                VStack(alignment: .leading, spacing: 2) {
                    Text(tr("mushaf.page_juz", page, Mushaf.juz(page: page)))
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor(DesignTokens.ink)
                    if let note {
                        Label(note, systemImage: "checkmark")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(DesignTokens.accent)
                    }
                }
                .padding(.leading, 4)
                Spacer()
                circleButton("chevron.backward", tr("mushaf.prev"), enabled: page > 1) { marked = nil; reading = page - 1 }
                circleButton("chevron.forward", tr("juz.page", page + 1), enabled: page < Mushaf.pageCount) { marked = nil; reading = page + 1 }
            }
            .padding(.horizontal, 20)
            .padding(.top, 20)
            .padding(.bottom, 12)

            pageAudioControls(page: page)
            if recitation.failed { RecitationError() }

            ScrollView(showsIndicators: false) {
                VStack(spacing: 14) {
                    ForEach(runs(page: page)) { run in
                        if run.verses.first?.id == 1 {
                            Text(run.surah.nameArabic)
                                .font(DesignTokens.arabic(20))
                                .foregroundColor(DesignTokens.accent)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 6)
                                .overlay(RoundedRectangle(cornerRadius: 8).stroke(DesignTokens.paperLine, lineWidth: 1))
                        }
                        if appState.state.readIn == .arabic {
                            // As on the Mushaf page: the verses run on, each closed by its number.
                            Text(arabicPassage(run))
                                .font(DesignTokens.readingArabic(28))
                                .foregroundColor(DesignTokens.ink)
                                .lineSpacing(12)
                                .multilineTextAlignment(.center)
                                .frame(maxWidth: .infinity)
                                .environment(\.layoutDirection, .rightToLeft)
                        } else {
                            ForEach(run.verses, id: \.id) { verse in
                                VStack(spacing: 12) {
                                    VerseMark(number: verse.id)
                                    VerseLines(verse: verse, state: appState.state)
                                }
                                .frame(maxWidth: .infinity)
                                .background(RoundedRectangle(cornerRadius: 12).fill(
                                    isCurrent(verse, in: run) ? DesignTokens.accentTint : .clear
                                ))
                            }
                        }
                    }
                    Text("\(page)")
                        .font(.system(size: 12))
                        .foregroundColor(DesignTokens.muted)
                    Text(tr("juz.reader_note"))
                        .font(.system(size: 12))
                        .foregroundColor(DesignTokens.muted)
                        .multilineTextAlignment(.center)
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 8)
            }
            .id(page)

            Button(tr("juz.mark_read")) {
                appState.markPageRead(page)
                if page < Mushaf.pageCount {
                    reading = page + 1
                    marked = page
                } else {
                    reading = nil
                }
            }
            .buttonStyle(PrimaryButtonStyle(height: 52))
            .padding(.horizontal, 20)
            .padding(.vertical, 12)
        }
    }

    private func pageAudioControls(page: Int) -> some View {
        let refs = Mushaf.refs(onPage: page, quran: quran)
        return HStack {
            Button {
                recitation.toggleSequence(refs)
            } label: {
                Label(tr(recitation.wantsPlayback ? "audio.pause" : "audio.listen_page"),
                      systemImage: recitation.wantsPlayback ? "pause.fill" : "play.fill")
            }
            .buttonStyle(TextButtonStyle())
            .disabled(refs.isEmpty)
            Spacer(minLength: 8)
            if let ref = recitation.current {
                Text(tr("today.ayah", ref.ayah))
                    .font(DesignTokens.caption)
                    .foregroundColor(DesignTokens.muted)
            }
        }
        .padding(.horizontal, 20)
    }

    private func isCurrent(_ verse: Verse, in run: Run) -> Bool {
        recitation.current == Mushaf.Ref(surah: run.surah.id, ayah: verse.id)
    }

    private func arabicPassage(_ run: Run) -> AttributedString {
        var passage = AttributedString()
        for verse in run.verses {
            var ayah = AttributedString(verse.text + " \u{FD3F}" + Mushaf.arabicNumber(verse.id) + "\u{FD3E} ")
            if isCurrent(verse, in: run) { ayah.backgroundColor = DesignTokens.accentTint }
            passage += ayah
        }
        return passage
    }

    private func circleButton(_ icon: String, _ label: String, enabled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 16, weight: .semibold))
                .foregroundColor(enabled ? DesignTokens.accent : DesignTokens.muted)
                .frame(width: 40, height: 40)
                .background(Circle().fill(enabled ? DesignTokens.accentTint : DesignTokens.track))
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
        .accessibilityLabel(label)
    }
}

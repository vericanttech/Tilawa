import SwiftUI

/// The daily moment: shown when the person opens Tilawa from a paused app (or taps "Read now").
/// Reading (Get familiar / Read with meaning) or recall (Muraja'ah), then the "Done" screen.
struct GateView: View {
    @ObservedObject var appState: AppStateStore
    @ObservedObject var shield: ShieldService

    @State private var done: DoneInfo?
    /// The wird this pause reads, fixed when it opens (outer nil = not decided yet).
    @State private var wirdId: Int??

    var body: some View {
        let wird = wirdId ?? appState.resolveGateWird()
        Group {
            if let done {
                DoneView(info: done, streakDays: appState.state.streakDays, unlockText: unlockText) {
                    shield.showingCompletion = false
                    self.done = nil
                }
            } else if appState.state.goal == .review && wird == nil {
                RecallView(appState: appState, onClose: close, onFinish: finish)
            } else {
                // A wird is read, even when the goal is Muraja'ah.
                ReadingView(appState: appState, wirdId: wird, onClose: close, onFinish: finish)
            }
        }
        .transition(.opacity)
        .animation(.easeInOut(duration: 0.25), value: done != nil)
        .onAppear { if wirdId == nil { wirdId = .some(appState.resolveGateWird()) } }
    }

    private var unlockText: String {
        guard Features.appPausing else { return tr("done.well_done") }
        switch shield.nextSessionDelay {
        case .m15: return tr("unlock.m15")
        case .m30: return tr("unlock.m30")
        case .m60: return tr("unlock.m60")
        case .h2: return tr("unlock.h2")
        case .none: return tr("unlock.none")
        }
    }

    private func close() {
        appState.gateWird = .auto
        shield.userRequestedReadingGate = false
    }

    private func finish(_ info: DoneInfo) {
        appState.gateWird = .auto
        shield.showingCompletion = true
        shield.userRequestedReadingGate = false
        if Features.appPausing { shield.completeGateAndScheduleNextLock() }
        // Just read: the next reminder comes a full interval from now, and the one showing is cleared.
        Reminders.clearDelivered()
        appState.rescheduleReminders()
        done = info
    }
}

// MARK: - Done screen content

struct DoneInfo: Equatable {
    var headline: String
    var chip: String
    var cardLabel: String
    var cardText: String
    var cardTextIsArabic: Bool = false
    var cardRef: String
}

// MARK: - Reading (Get familiar / Read with meaning / a wird)

/// A reading session, one page at a time. "Keep reading" turns to the next one
/// (the rest of a wird, the next wird due today, then the main surah), and every page read counts.
struct ReadingView: View {
    @ObservedObject var appState: AppStateStore
    @ObservedObject private var recitation = RecitationPlayer.shared
    let wirdId: Int?
    let onClose: () -> Void
    let onFinish: (DoneInfo) -> Void

    @State private var page: ReadingSegment?
    /// Pages already counted in this session, and surahs finished along the way.
    @State private var read: [ReadingSegment] = []
    @State private var finished: [String] = []
    @State private var showingTextSettings = false
    @State private var showingRecitationPlayer = false
    @State private var showingReciters = false
    @State private var followsRecitation = true
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// The verse at the top of the screen (for the page thumbnail), the full page, and a verse to scroll to.
    @State private var topVerse: Int?
    @State private var showingMushaf = false
    @AppStorage("hint.mushafThumbnailSeen") private var mushafHintSeen = false
    /// Whether the end of this page has been on screen (the page's key). Done before that asks how far
    /// they read, so only what was read is counted (they may have read on the Mushaf page, or stopped partway).
    @State private var reachedEndOf: String?
    @State private var endY: CGFloat = .infinity
    @State private var viewportHeight: CGFloat = 0
    @State private var askingHowFar = false
    /// What to do once they say how far: keep reading (true) or finish (false).
    @State private var keepReadingAfterHowFar = false

    private var verses: [Verse] { page?.verses ?? [] }

    private var nowRef: Mushaf.Ref? {
        guard let surah, let id = topVerse ?? verses.first?.id else { return nil }
        return Mushaf.Ref(surah: surah.id, ayah: id)
    }

    private var recitationRefs: [Mushaf.Ref] {
        guard let surah else { return [] }
        return verses.map { Mushaf.Ref(surah: surah.id, ayah: $0.id) }
    }

    private var sessionRefs: Set<Mushaf.Ref> { Set(recitationRefs) }

    private var mushafPage: Int? { nowRef.map { Mushaf.page(surah: $0.surah, ayah: $0.ayah) } }
    private var surah: Surah? { page?.surah }
    private var sessionCount: Int { read.reduce(0) { $0 + $1.verses.count } }

    var body: some View {
        VStack(spacing: 0) {
            GateHeader(title: tr("gate.surah", surah?.title ?? ""), onClose: onClose) { textMenu }
            if recitation.failed { RecitationError() }

            ScrollViewReader { proxy in
                ZStack(alignment: .topTrailing) {
                ScrollView(showsIndicators: false) {
                    VStack(spacing: 0) {
                        Color.clear.frame(height: 0).id("top")
                        // Room for the page thumbnail, so it doesn't cover the first verse.
                        Color.clear.frame(height: mushafPage == nil ? 0 : 78)
                        if let id = page?.wirdId, id != Khatm.segmentId, id != Mushaf.readHereId, verses.first?.id == 1 {
                            Text(tr("gate.todays_wird_caps"))
                                .font(.system(size: 11, weight: .semibold))
                                .tracking(1.5)
                                .foregroundColor(DesignTokens.muted)
                                .padding(.bottom, 16)
                        }
                        if appState.state.readIn == .english, verses.contains(where: { $0.translation == nil }) {
                            Text(tr("gate.no_english"))
                                .font(DesignTokens.caption)
                                .foregroundColor(DesignTokens.muted)
                                .multilineTextAlignment(.center)
                                .padding(.bottom, 16)
                        }
                        ForEach(Array(verses.enumerated()), id: \.element.id) { index, verse in
                            if index > 0 { VerseDivider() }
                            verseBlock(verse)
                                .id("v\(verse.id)")
                                .background(GeometryReader { geo in
                                    Color.clear.preference(key: VerseOffsetKey.self, value: [
                                        verse.id: geo.frame(in: .named("reading")).minY
                                    ])
                                })
                        }
                        Color.clear.frame(height: 1)
                            .background(GeometryReader { geo in
                                Color.clear.preference(key: EndOffsetKey.self, value: geo.frame(in: .named("reading")).minY)
                            })
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.horizontal, 28)
                    .padding(.top, 16)
                    .padding(.bottom, 24)
                }
                .simultaneousGesture(DragGesture(minimumDistance: 12).onChanged { _ in
                    if recitation.current != nil { followsRecitation = false }
                })
                .coordinateSpace(name: "reading")
                .background(GeometryReader { geo in
                    Color.clear
                        .onAppear { viewportHeight = geo.size.height; checkEnd() }
                        .onChange(of: geo.size.height) { viewportHeight = $0; checkEnd() }
                })
                .onPreferenceChange(EndOffsetKey.self) { y in
                    endY = y
                    checkEnd()
                }
                .onPreferenceChange(VerseOffsetKey.self) { offsets in
                    // The last verse whose top has passed the upper part of the screen.
                    let passed = offsets.filter { $0.value <= 160 }
                    topVerse = passed.max { $0.value < $1.value }?.key ?? offsets.min { $0.value < $1.value }?.key
                }
                .onChange(of: read.count) { _ in
                    topVerse = nil
                    proxy.scrollTo("top", anchor: .top)
                }

                if let mushafPage {
                    VStack(alignment: .trailing, spacing: 4) {
                        Button {
                            recitation.stop()
                            mushafHintSeen = true
                            showingMushaf = true
                        } label: {
                            MushafThumbnail(page: mushafPage, lines: Mushaf.lines(onPage: mushafPage, quran: QuranService.shared),
                                            session: sessionRefs, now: nowRef, language: appState.state.language)
                        }
                        .buttonStyle(.plain)
                        // Explained once, the first time someone sees it.
                        if !mushafHintSeen {
                            MushafHint(text: Localization.L("mushaf.hint", appState.state.language)) {
                                withAnimation(.easeOut(duration: 0.2)) { mushafHintSeen = true }
                            }
                            .transition(.opacity)
                        }
                    }
                    .padding(.top, 4)
                    .padding(.trailing, 14)
                    .sheet(isPresented: $showingMushaf) {
                        MushafPageSheet(page: mushafPage, session: sessionRefs, now: nowRef)
                    }
                }
                }
                .safeAreaInset(edge: .bottom, spacing: 0) {
                    if !recitationRefs.isEmpty {
                        readingAudioControls { ref in scrollToRecitation(ref, using: proxy) }
                    }
                }
                .onChange(of: recitation.current) { ref in
                    if let ref, followsRecitation { scrollToRecitation(ref, using: proxy) }
                }
            }

            if let page {
                GateBottomBar(label: barLabel, detail: rangeText) {
                    ReadingSessionProgress(length: appState.state.readingSessionLength, language: appState.state.language)
                    bottomButtons(for: page)
                }
            }
        }
        .background(DesignTokens.paper.ignoresSafeArea())
        .overlay(alignment: .topTrailing) { ZStack(alignment: .topTrailing) { textSettingsOverlay } }
        .onDisappear { recitation.stop() }
        .onChange(of: page?.key) { _ in recitation.stop() }
        .sheet(isPresented: $showingReciters) { ReciterSheet() }
        .onAppear {
            if page == nil {
                page = appState.firstSegment(wirdId: wirdId)
                appState.trackSessionStart(wirdId: page?.wirdId ?? wirdId)
            }
        }
        .sheet(isPresented: $askingHowFar) {
            if let page, let first = page.verses.first?.id, let last = page.verses.last?.id {
                HowFarSheet(first: first, last: last, start: min(max(topVerse ?? first, first), last)) { upTo in
                    askingHowFar = false
                    finishOrContinue(keepReading: keepReadingAfterHowFar, upTo: upTo)
                }
                .presentationDetents([.height(330)])
                .presentationDragIndicator(.visible)
            }
        }
    }

    private func checkEnd() {
        if viewportHeight > 0, endY <= viewportHeight + 24 { reachedEndOf = page?.key }
    }

    /// Done or Keep reading before the end of the page has been on screen: ask how far they read first.
    private func leave(keepReading: Bool) {
        recitation.stop()
        if reachedEndOf != page?.key, verses.count > 1 {
            keepReadingAfterHowFar = keepReading
            askingHowFar = true
        } else {
            finishOrContinue(keepReading: keepReading)
        }
    }

    private func done() { leave(keepReading: false) }

    private func finishOrContinue(keepReading: Bool, upTo: Int? = nil) {
        guard let current = page else { return }
        recordCurrent(upTo: upTo)
        guard keepReading else { end(); return }
        // After a partial page, the next one starts right after the last verse they read.
        let partial = upTo.map { $0 < (current.verses.last?.id ?? 0) } ?? false
        let readPart = upTo.map { n in ReadingSegment(surah: current.surah, wirdId: current.wirdId, verses: current.verses.filter { $0.id <= n }) } ?? current
        if let following = appState.nextSegment(after: readPart, partial: partial) {
            page = following
        } else {
            end()
        }
    }

    private var barLabel: String {
        if sessionCount > 0 { return trp("done.verses_read", sessionCount) }
        if page?.wirdId == Khatm.segmentId { return tr("khatm.title") }
        if let page, page.wirdId == Mushaf.readHereId {
            return tr("khatm.juz", Mushaf.juz(page: Mushaf.page(surah: page.surah.id, ayah: page.verses.first?.id ?? 1)))
        }
        return page?.wirdId != nil ? tr("gate.todays_wird") : tr("gate.moment")
    }

    @ViewBuilder
    private func bottomButtons(for page: ReadingSegment) -> some View {
        if let next = appState.nextSegment(after: page) {
            HStack(spacing: 10) {
                Button(next.surah.id != page.surah.id ? tr("gate.next_surah", next.surah.title) : tr("gate.keep_reading")) {
                    leave(keepReading: true)
                }
                .buttonStyle(SoftButtonStyle())
                Button(tr("common.done")) { done() }
                    .buttonStyle(PrimaryButtonStyle())
            }
        } else {
            Button(read.isEmpty ? tr("gate.done_reading") : tr("common.done")) { done() }
                .buttonStyle(PrimaryButtonStyle())
        }
    }

    private var textMenu: some View {
        Button {
            withAnimation(.easeOut(duration: 0.18)) { showingTextSettings.toggle() }
        } label: {
            Text("Aa")
                .font(.system(size: 15, weight: .semibold))
                .foregroundColor(DesignTokens.muted)
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .accessibilityLabel(tr("gate.text_settings"))
    }

    /// Text settings in the reading style (the system menu looked out of place on the paper).
    @ViewBuilder
    private var textSettingsOverlay: some View {
        if showingTextSettings {
            Color.black.opacity(0.001)
                .ignoresSafeArea()
                .onTapGesture { withAnimation(.easeOut(duration: 0.18)) { showingTextSettings = false } }
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 0) {
                MenuLabel(text: tr("aa.recitation"))
                Button {
                    withAnimation(.easeOut(duration: 0.18)) { showingTextSettings = false }
                    showingReciters = true
                } label: {
                    HStack(spacing: 10) {
                        ReciterAvatar(reciter: recitation.reciter, size: 36)
                        VStack(alignment: .leading, spacing: 1) {
                            Text(recitation.reciter.name)
                                .font(.system(size: 15, weight: .medium))
                                .foregroundColor(DesignTokens.ink)
                            Text(tr("reciter.title"))
                                .font(.system(size: 12))
                                .foregroundColor(DesignTokens.muted)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(.vertical, 10)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                MenuLabel(text: tr("aa.read_in"))
                    .padding(.top, 10)
                ReadInPicker(selection: Binding(get: { appState.state.readIn }, set: { appState.state.readIn = $0 }))
                    .padding(.top, 8)
                MenuLabel(text: tr("aa.also_show"))
                    .padding(.top, 16)
                ForEach(Array(ReadIn.allCases.filter { $0 != appState.state.readIn }.enumerated()), id: \.element) { index, other in
                    if index > 0 { Rectangle().fill(DesignTokens.paperLine).frame(height: 1) }
                    switch other {
                    case .arabic:
                        TextSettingRow(title: tr("aa.arabic"), detail: tr("aa.arabic_detail"),
                                       isOn: Binding(get: { appState.state.showArabic }, set: { appState.state.showArabic = $0 }))
                    case .transliteration:
                        TextSettingRow(title: tr("aa.translit"), detail: tr("aa.translit_detail"),
                                       isOn: Binding(get: { appState.state.showTransliteration }, set: { appState.state.showTransliteration = $0 }))
                    case .english:
                        TextSettingRow(title: tr("aa.meaning"), detail: tr("aa.meaning_detail"),
                                       isOn: Binding(get: { appState.state.showMeaning }, set: { appState.state.showMeaning = $0 }))
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 10)
            .frame(width: 300)
            .background(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .fill(DesignTokens.surface)
                    .shadow(color: .black.opacity(0.10), radius: 16, y: 6)
            )
            .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).stroke(DesignTokens.paperLine, lineWidth: 1))
            .padding(.top, 52)
            .padding(.trailing, 16)
            .transition(.opacity.combined(with: .scale(scale: 0.96, anchor: .topTrailing)))
        }
    }

    private func verseBlock(_ verse: Verse) -> some View {
        let ref = surah.map { Mushaf.Ref(surah: $0.id, ayah: verse.id) }
        let isCurrent = ref != nil && recitation.current == ref
        return VStack(spacing: 14) {
            VerseMark(number: verse.id)
            VerseLines(verse: verse, state: appState.state)
                .frame(maxWidth: .infinity)
                .padding(10)
                .background(RoundedRectangle(cornerRadius: 12).fill(isCurrent ? DesignTokens.accentTint : .clear))
                .padding(-10)
        }
        .frame(maxWidth: .infinity)
    }

    private func scrollToRecitation(_ ref: Mushaf.Ref, using proxy: ScrollViewProxy) {
        guard sessionRefs.contains(ref) else { return }
        withAnimation(reduceMotion ? nil : .easeInOut(duration: 0.3)) {
            proxy.scrollTo("v\(ref.ayah)", anchor: .center)
        }
    }

    private func readingAudioControls(onFollow: @escaping (Mushaf.Ref) -> Void) -> some View {
        let refs = recitationRefs
        let currentIndex = recitation.current.flatMap { refs.firstIndex(of: $0) }
        let visibleIndex = nowRef.flatMap { refs.firstIndex(of: $0) } ?? 0
        let index = currentIndex ?? visibleIndex
        return Group {
            if showingRecitationPlayer {
                HStack(spacing: 4) {
                    Button {
                        guard let ref = recitation.current else { return }
                        followsRecitation = true
                        onFollow(ref)
                    } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(recitation.reciter.name)
                                .font(.caption.weight(.semibold))
                                .foregroundColor(DesignTokens.muted)
                            Text(tr("today.ayah", refs[index].ayah))
                                .font(.subheadline.weight(.semibold))
                                .foregroundColor(DesignTokens.ink)
                        }
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .disabled(currentIndex == nil)
                    .accessibilityHint(tr("audio.follow_ayah"))

                    CircleIconButton(systemName: "backward.end.fill",
                                     accessibilityLabel: tr("audio.previous_ayah"), background: DesignTokens.accentTint) {
                        followsRecitation = true
                        recitation.selectSequence(refs, startingAt: index - 1, autoplay: recitation.wantsPlayback)
                    }
                    .disabled(index == 0)
                    .opacity(index == 0 ? 0.35 : 1)

                    audioButton(
                        recitation.wantsPlayback ? "pause.fill" : "play.fill",
                        label: tr(recitation.wantsPlayback ? "audio.pause" : "audio.resume"),
                        size: 44
                    ) {
                        if !recitation.wantsPlayback {
                            followsRecitation = true
                            if let ref = recitation.current { onFollow(ref) }
                        }
                        recitation.toggleSequence(refs, startingAt: visibleIndex)
                    }

                    CircleIconButton(systemName: "forward.end.fill",
                                     accessibilityLabel: tr("audio.next_ayah"), background: DesignTokens.accentTint) {
                        followsRecitation = true
                        recitation.selectSequence(refs, startingAt: index + 1, autoplay: recitation.wantsPlayback)
                    }
                    .disabled(index == refs.count - 1)
                    .opacity(index == refs.count - 1 ? 0.35 : 1)

                    CircleIconButton(systemName: "chevron.down", accessibilityLabel: tr("audio.minimize"),
                                     background: DesignTokens.surface) {
                        toggleRecitationBar()
                    }
                }
                .padding(.leading, 14)
                .padding(.trailing, 6)
                .padding(.vertical, 7)
                .background(RoundedRectangle(cornerRadius: 20).fill(DesignTokens.surface))
                .overlay(RoundedRectangle(cornerRadius: 20).strokeBorder(DesignTokens.outline, lineWidth: 1))
            } else {
                audioButton(recitation.wantsPlayback ? "waveform" : "headphones",
                            label: tr("audio.open_player"), size: 48) { toggleRecitationBar() }
                    .frame(maxWidth: .infinity, alignment: .trailing)
            }
        }
        .shadow(color: DesignTokens.ink.opacity(0.12), radius: 8, y: 3)
        .padding(.horizontal, 20)
        .padding(.vertical, 8)
        .background(alignment: .bottom) {
            LinearGradient(colors: [.clear, DesignTokens.paper], startPoint: .top, endPoint: .bottom)
                .allowsHitTesting(false)
        }
    }

    private func audioButton(_ icon: String, label: String, size: CGFloat, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 17, weight: .semibold))
                .foregroundColor(.white)
                .frame(width: size, height: size)
                .background(Circle().fill(DesignTokens.accent))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }

    private func toggleRecitationBar() {
        withAnimation(reduceMotion ? nil : .easeInOut(duration: 0.2)) {
            showingRecitationPlayer.toggle()
        }
    }

    private var rangeText: String {
        guard let surah, let first = verses.first?.id, let last = verses.last?.id else { return "" }
        return first == last
            ? tr("gate.range_one", first, surah.totalVerses)
            : tr("gate.range", first, last, surah.totalVerses)
    }

    /// Counts this page as read, or only up to ayah `upTo`.
    private func recordCurrent(upTo: Int? = nil) {
        guard let page else { return }
        let segment = upTo.map { n in ReadingSegment(surah: page.surah, wirdId: page.wirdId, verses: page.verses.filter { $0.id <= n }) } ?? page
        guard !segment.verses.isEmpty else { return }
        if let name = appState.recordSegment(segment) { finished.append(name) }
        read.append(segment)
    }

    private func end() {
        appState.trackSessionDone(read: read, finished: finished)
        if let info = appState.doneInfo(read: read, finished: finished) {
            onFinish(info)
        } else {
            onClose()
        }
    }
}

// MARK: - Mushaf page

/// Where the verse at the top of the screen sits, so the page thumbnail can follow the reading.
/// Where the end of the page sits, to tell when it has been on screen.
private struct EndOffsetKey: PreferenceKey {
    static var defaultValue: CGFloat = .infinity
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value = min(value, nextValue()) }
}

/// Done before the end of the page: how far they read, so the record and their place match. Starts at the
/// verse they were on; "All of it" is there for anyone who read the rest on the Mushaf page.
private struct HowFarSheet: View {
    let first: Int
    let last: Int
    let save: (Int) -> Void
    @State private var upTo: Int

    init(first: Int, last: Int, start: Int, save: @escaping (Int) -> Void) {
        self.first = first
        self.last = last
        self.save = save
        _upTo = State(initialValue: start)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(tr("howfar.title"))
                .font(.system(size: 22, weight: .bold))
                .foregroundColor(DesignTokens.ink)
            Text(tr("howfar.sub"))
                .font(.system(size: 15))
                .foregroundColor(DesignTokens.muted)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.top, 6)
            HStack(spacing: 0) {
                Text(tr("howfar.up_to"))
                    .font(.system(size: 15))
                    .foregroundColor(DesignTokens.muted)
                Spacer()
                stepButton("minus", tr("howfar.less"), enabled: upTo > first) { upTo -= 1 }
                Text("\(upTo)")
                    .font(.system(size: 22, weight: .bold))
                    .foregroundColor(DesignTokens.ink)
                    .monospacedDigit()
                    .frame(width: 56)
                    .accessibilityLabel(tr("howfar.up_to_n", upTo))
                stepButton("plus", tr("howfar.more"), enabled: upTo < last) { upTo += 1 }
            }
            .padding(.horizontal, 18)
            .padding(.vertical, 12)
            .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(DesignTokens.surface))
            .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(DesignTokens.paperLine, lineWidth: 1))
            .padding(.top, 20)
            HStack(spacing: 10) {
                Button(tr("howfar.up_to_n", upTo)) { save(upTo) }
                    .buttonStyle(SoftButtonStyle())
                Button(tr("howfar.all")) { save(last) }
                    .buttonStyle(PrimaryButtonStyle())
            }
            .padding(.top, 20)
        }
        .padding(.horizontal, 24)
        .padding(.top, 28)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .background(DesignTokens.paper.ignoresSafeArea())
    }

    private func stepButton(_ symbol: String, _ label: String, enabled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: symbol)
                .font(.system(size: 17, weight: .semibold))
                .foregroundColor(enabled ? DesignTokens.accent : DesignTokens.muted)
                .frame(width: 40, height: 40)
                .background(Circle().fill(enabled ? DesignTokens.accentTint : DesignTokens.track))
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
        .accessibilityLabel(label)
    }
}

private struct VerseOffsetKey: PreferenceKey {
    static var defaultValue: [Int: CGFloat] = [:]
    static func reduce(value: inout [Int: CGFloat], nextValue: () -> [Int: CGFloat]) {
        value.merge(nextValue(), uniquingKeysWith: { $1 })
    }
}

/// A small Mushaf page in the corner of the reading: its lines, with the verse being read (dark)
/// and the rest of this session's verses (light) marked.
struct MushafThumbnail: View {
    let page: Int
    let lines: [Mushaf.Line]
    let session: Set<Mushaf.Ref>
    let now: Mushaf.Ref?
    let language: Language

    var body: some View {
        VStack(spacing: 2.5) {
            ForEach(lines) { line in
                if line.isHeader {
                    RoundedRectangle(cornerRadius: 1.5)
                        .stroke(DesignTokens.outline, lineWidth: 1)
                        .frame(height: 4)
                        .padding(.horizontal, 5)
                } else {
                    Capsule().fill(color(line)).frame(height: 3)
                }
            }
            VStack(spacing: 0) {
                Text(Localization.L("mushaf.page", language).uppercased())
                    .font(.system(size: 7, weight: .semibold))
                    .tracking(0.6)
                Text("\(page)")
                    .font(.system(size: 10, weight: .semibold))
            }
            .foregroundColor(DesignTokens.muted)
            .padding(.top, 3)
        }
        .padding(.horizontal, 8)
        .padding(.vertical, 8)
        .frame(width: 56)
        .background(RoundedRectangle(cornerRadius: 8, style: .continuous).fill(DesignTokens.paper))
        // A double frame, like a printed Mushaf page.
        .overlay(RoundedRectangle(cornerRadius: 8, style: .continuous).stroke(DesignTokens.paperLine, lineWidth: 1))
        .overlay(RoundedRectangle(cornerRadius: 5, style: .continuous)
            .stroke(DesignTokens.accent.opacity(0.3), lineWidth: 0.75)
            .padding(3))
        .animation(.easeInOut(duration: 0.25), value: now)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr("mushaf.thumb_desc", page))
    }

    private func color(_ line: Mushaf.Line) -> Color {
        if let now, line.refs.contains(now) { return DesignTokens.accent }
        if !line.refs.isDisjoint(with: session) { return DesignTokens.accent.opacity(0.35) }
        return DesignTokens.outline
    }
}

/// A one-time bubble under the page thumbnail saying what it is.
struct MushafHint: View {
    let text: String
    let dismiss: () -> Void

    var body: some View {
        VStack(alignment: .trailing, spacing: 0) {
            HintArrow()
                .fill(DesignTokens.accent)
                .frame(width: 14, height: 7)
                .padding(.trailing, 21)
            Text(text)
                .font(.system(size: 13, weight: .medium))
                .foregroundColor(.white)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .frame(width: 210, alignment: .leading)
                .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(DesignTokens.accent))
        }
        .shadow(color: .black.opacity(0.12), radius: 6, y: 2)
        .contentShape(Rectangle())
        .onTapGesture(perform: dismiss)
        .accessibilityAddTraits(.isButton)
    }
}

private struct HintArrow: Shape {
    func path(in rect: CGRect) -> Path {
        var path = Path()
        path.move(to: CGPoint(x: rect.midX, y: rect.minY))
        path.addLine(to: CGPoint(x: rect.maxX, y: rect.maxY))
        path.addLine(to: CGPoint(x: rect.minX, y: rect.maxY))
        path.closeSubpath()
        return path
    }
}

/// The whole Mushaf page, in our Uthmanic text, with this session's verses marked. For seeing where you
/// are only: it doesn't move the reading, and verses outside this session are blurred so they're read
/// in the reading itself, where they're tracked.
struct MushafPageSheet: View {
    let page: Int
    let session: Set<Mushaf.Ref>
    let now: Mushaf.Ref?

    @Environment(\.dismiss) private var dismiss
    @State private var shown: Int?
    private let quran = QuranService.shared

    /// The page on screen: the reading's page, or another of this session's pages.
    private var current: Int { shown ?? page }

    /// The pages this session's verses are on.
    private var sessionPages: ClosedRange<Int> {
        guard let first = session.min(), let last = session.max() else { return page...page }
        return Mushaf.page(surah: first.surah, ayah: first.ayah)...Mushaf.page(surah: last.surah, ayah: last.ayah)
    }

    private struct Run: Identifiable {
        let id: Int
        let surah: Surah
        let refs: [Mushaf.Ref]
    }

    /// Consecutive verses of a run that are all in this session, or all outside it.
    private struct Segment: Identifiable {
        let id: Int
        let refs: [Mushaf.Ref]
        let inSession: Bool
    }

    var body: some View {
        let runs = makeRuns()
        VStack(spacing: 0) {
            HStack {
                Text(tr("mushaf.page_juz", current, Mushaf.juz(page: current)))
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(DesignTokens.ink)
                Spacer()
                Button(tr("common.done")) { dismiss() }
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(DesignTokens.accent)
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 14)

            ScrollView(showsIndicators: false) {
                VStack(spacing: 14) {
                    ForEach(runs) { run in
                        if run.refs.first?.ayah == 1 {
                            Text(run.surah.nameArabic)
                                .font(DesignTokens.arabic(20))
                                .foregroundColor(DesignTokens.accent)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 6)
                                .overlay(RoundedRectangle(cornerRadius: 8).stroke(DesignTokens.paperLine, lineWidth: 1))
                        }
                        ForEach(segments(of: run)) { segment in
                            Text(text(for: segment.refs, in: run.surah))
                                .font(DesignTokens.readingArabic(26))
                                .foregroundColor(DesignTokens.ink)
                                .lineSpacing(10)
                                .multilineTextAlignment(.center)
                                .frame(maxWidth: .infinity)
                                .environment(\.layoutDirection, .rightToLeft)
                                .opacity(segment.inSession ? 1 : 0.4)
                                .blur(radius: segment.inSession ? 0 : 4)
                                .accessibilityHidden(!segment.inSession)
                        }
                    }
                    Text("\(current)")
                        .font(.system(size: 12))
                        .foregroundColor(DesignTokens.muted)
                    // The session goes on to another page: turn to it.
                    if sessionPages.count > 1 {
                        HStack(spacing: 10) {
                            if current > sessionPages.lowerBound {
                                Button(tr("mushaf.prev")) { shown = current - 1 }
                                    .buttonStyle(SoftButtonStyle(height: 46))
                            }
                            if current < sessionPages.upperBound {
                                Button(tr("mushaf.next", current + 1)) { shown = current + 1 }
                                    .buttonStyle(PrimaryButtonStyle(height: 46))
                            }
                        }
                        .padding(.top, 4)
                    }
                    Text(tr("mushaf.sheet_note"))
                        .font(.system(size: 12))
                        .foregroundColor(DesignTokens.muted)
                        .multilineTextAlignment(.center)
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 24)
            }
            .id(current)
        }
        .background(DesignTokens.paper.ignoresSafeArea())
    }

    private func makeRuns() -> [Run] {
        var runs: [Run] = []
        for ref in Mushaf.refs(onPage: current, quran: quran) {
            if let last = runs.last, last.surah.id == ref.surah {
                runs[runs.count - 1] = Run(id: last.id, surah: last.surah, refs: last.refs + [ref])
            } else if let surah = quran.surah(id: ref.surah) {
                runs.append(Run(id: runs.count, surah: surah, refs: [ref]))
            }
        }
        return runs
    }

    private func segments(of run: Run) -> [Segment] {
        var result: [Segment] = []
        for ref in run.refs {
            let inSession = session.contains(ref)
            if let last = result.last, last.inSession == inSession {
                result[result.count - 1] = Segment(id: last.id, refs: last.refs + [ref], inSession: inSession)
            } else {
                result.append(Segment(id: run.id * 100 + result.count, refs: [ref], inSession: inSession))
            }
        }
        return result
    }

    private func text(for refs: [Mushaf.Ref], in surah: Surah) -> AttributedString {
        var result = AttributedString()
        for ref in refs {
            guard let verse = surah.verses.first(where: { $0.id == ref.ayah }) else { continue }
            var part = AttributedString(verse.text + " \u{FD3F}" + Mushaf.arabicNumber(ref.ayah) + "\u{FD3E} ")
            part.foregroundColor = DesignTokens.ink
            if ref == now {
                part.backgroundColor = DesignTokens.accent.opacity(0.22)
            } else if session.contains(ref) {
                part.backgroundColor = DesignTokens.accentTint
            }
            result += part
        }
        return result
    }
}

// MARK: - Reading surface pieces

/// Quiet header on the paper: a small letterspaced title, with close and text settings kept faint.
struct GateHeader<Trailing: View>: View {
    let title: String
    let onClose: () -> Void
    @ViewBuilder let trailing: () -> Trailing

    var body: some View {
        HStack(spacing: 0) {
            Button(action: onClose) {
                Image(systemName: "xmark")
                    .font(.system(size: 17, weight: .regular))
                    .foregroundColor(DesignTokens.muted)
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel(tr("common.close"))
            Text(title.uppercased())
                .font(.system(size: 11, weight: .semibold))
                .tracking(2)
                .foregroundColor(DesignTokens.accent)
                .lineLimit(1)
                .frame(maxWidth: .infinity)
            trailing()
        }
        .padding(.horizontal, 8)
        .padding(.vertical, 4)
    }
}

/// The one place to act, set apart from the reading surface by a hairline.
struct GateBottomBar<Content: View>: View {
    let label: String
    let detail: String
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(spacing: 10) {
            HStack {
                Text(label.uppercased())
                    .font(.system(size: 11, weight: .semibold))
                    .tracking(1.5)
                    .foregroundColor(DesignTokens.muted)
                Spacer()
                Text(detail)
                    .font(.system(size: 12))
                    .foregroundColor(DesignTokens.muted)
                    .monospacedDigit()
            }
            content()
        }
        .padding(.horizontal, 24)
        .padding(.top, 14)
        .padding(.bottom, 12)
        .background(DesignTokens.paper.overlay(Rectangle().fill(DesignTokens.paperLine).frame(height: 1), alignment: .top))
    }
}

struct ThinProgress: View {
    let value: Double
    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Rectangle().fill(DesignTokens.paperLine)
                Rectangle().fill(DesignTokens.accent)
                    .frame(width: geo.size.width * min(max(value, 0), 1))
                    .animation(.linear(duration: 1), value: value)
            }
        }
        .frame(height: 2)
        .accessibilityHidden(true)
    }
}

private struct ReadingSessionProgress: View {
    let length: ReadingSessionLength
    let language: Language
    @Environment(\.scenePhase) private var scenePhase
    @State private var elapsed: TimeInterval = 0
    @State private var resumedAt: TimeInterval?

    var body: some View {
        TimelineView(.periodic(from: .now, by: 1)) { _ in
            let spent = elapsed + (resumedAt.map { ProcessInfo.processInfo.systemUptime - $0 } ?? 0)
            let remaining = max(0, length.seconds - Int(spent))
            let time = String(format: "%d:%02d", remaining / 60, remaining % 60)

            VStack(alignment: .leading, spacing: 5) {
                Text(remaining == 0
                     ? Localization.L("reading.session_goal_reached", language)
                     : String(format: Localization.L("reading.session_remaining", language), time))
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(remaining == 0 ? DesignTokens.accent : DesignTokens.muted)
                    .monospacedDigit()
                ThinProgress(value: spent / Double(length.seconds))
            }
        }
        .onAppear { setRunning(scenePhase == .active) }
        .onChange(of: scenePhase) { setRunning($0 == .active) }
        .onDisappear { setRunning(false) }
    }

    private func setRunning(_ running: Bool) {
        let now = ProcessInfo.processInfo.systemUptime
        if running {
            if resumedAt == nil { resumedAt = now }
        } else if let start = resumedAt {
            elapsed += now - start
            resumedAt = nil
        }
    }
}

/// One verse: the text the person reads, large; the others smaller underneath.
struct VerseLines: View {
    let verse: Verse
    let state: AppState

    /// Without a translation, an English reader still gets the Arabic.
    private var main: ReadIn {
        state.readIn == .english && verse.translation == nil ? .arabic : state.readIn
    }

    var body: some View {
        VStack(spacing: 14) {
            switch main {
            case .arabic:
                ReadingArabic(text: verse.text, size: 44, color: DesignTokens.ink)
            case .transliteration:
                Text(verse.transliteration)
                    .font(DesignTokens.serif(28))
                    .foregroundColor(DesignTokens.ink)
                    .lineSpacing(6)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            case .english:
                TranslationText.make(verse.translation ?? "")
                    .font(DesignTokens.serif(23))
                    .foregroundColor(DesignTokens.ink)
                    .lineSpacing(5)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if main != .arabic, state.showArabic {
                ReadingArabic(text: verse.text, size: main == .transliteration ? 28 : 30, color: DesignTokens.mutedStrong)
            }
            if main != .transliteration, state.showTransliteration {
                ReadingTransliteration(text: verse.transliteration, size: main == .arabic ? 20 : 17)
            }
            if main != .english, state.showMeaning, let translation = verse.translation {
                TranslationText.make(translation)
                    .font(.system(size: 15))
                    .foregroundColor(DesignTokens.inkSoft)
                    .lineSpacing(4)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if verse.translation != nil, main == .english || state.showMeaning {
                FootnotesView(text: verse.footnotes)
            }
        }
    }
}

struct MenuLabel: View {
    let text: String
    var body: some View {
        Text(text.uppercased())
            .font(.system(size: 11, weight: .semibold))
            .tracking(1.5)
            .foregroundColor(DesignTokens.muted)
            .padding(.top, 6)
    }
}

/// Three-way "Read in" picker, styled like the rest of the app rather than the system segmented control.
struct ReadInPicker: View {
    @Binding var selection: ReadIn
    var long = false

    var body: some View {
        HStack(spacing: 4) {
            ForEach(ReadIn.allCases) { option in
                let on = option == selection
                Button { selection = option } label: {
                    Text(long ? option.label : option.shortLabel)
                        .font(.system(size: 14, weight: on ? .semibold : .regular))
                        .foregroundColor(on ? DesignTokens.ink : DesignTokens.muted)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                        .frame(maxWidth: .infinity)
                        .frame(height: 40)
                        .background(RoundedRectangle(cornerRadius: DesignTokens.radiusSm, style: .continuous)
                            .fill(on ? DesignTokens.surface : Color.clear))
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .padding(4)
        .background(RoundedRectangle(cornerRadius: DesignTokens.radiusMd, style: .continuous).fill(DesignTokens.track))
    }
}

/// One row of the text settings card: title, a short explanation, and a teal switch.
struct TextSettingRow: View {
    let title: String
    let detail: String
    @Binding var isOn: Bool
    @Environment(\.isEnabled) private var isEnabled

    var body: some View {
        Toggle(isOn: $isOn) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundColor(isEnabled ? DesignTokens.ink : DesignTokens.muted)
                Text(detail)
                    .font(.system(size: 12))
                    .foregroundColor(DesignTokens.muted)
            }
        }
        .tint(DesignTokens.accent)
        .padding(.vertical, 12)
    }
}

/// Small outlined verse number, centered above the verse.
struct VerseMark: View {
    let number: Int
    var body: some View {
        Text("\(number)")
            .font(.system(size: 11, weight: .semibold))
            .foregroundColor(DesignTokens.accent)
            .frame(width: 28, height: 28)
            .overlay(Circle().stroke(DesignTokens.accent.opacity(0.45), lineWidth: 1))
            .accessibilityLabel(tr("gate.ayah_mark", number))
    }
}

struct VerseDivider: View {
    var body: some View {
        Rectangle()
            .fill(DesignTokens.paperLine)
            .frame(width: 56, height: 1)
            .padding(.vertical, 22)
            .accessibilityHidden(true)
    }
}

/// Large centered Arabic for the reading surface.
struct ReadingArabic: View {
    let text: String
    let size: CGFloat
    let color: Color
    var body: some View {
        Text(text)
            .font(DesignTokens.readingArabic(size))
            .foregroundColor(color)
            .lineSpacing(size * 0.35)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            .environment(\.layoutDirection, .rightToLeft)
            .fixedSize(horizontal: false, vertical: true)
    }
}

struct ReadingTransliteration: View {
    let text: String
    let size: CGFloat
    var body: some View {
        Text(text)
            .font(DesignTokens.serifItalic(size))
            .foregroundColor(DesignTokens.muted)
            .lineSpacing(size * 0.2)
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
    }
}

// MARK: - Recall (Muraja'ah)

struct RecallView: View {
    @ObservedObject var appState: AppStateStore
    @ObservedObject private var recitation = RecitationPlayer.shared
    let onClose: () -> Void
    let onFinish: (DoneInfo) -> Void

    @State private var verse: Verse?
    @State private var stage = 0
    @State private var revealed = false
    /// Verses reviewed in this sitting (id, recalled), and whether the current one is already marked.
    @State private var reviewed: [(id: Int, recalled: Bool)] = []
    @State private var marked = false

    private let quran = QuranService.shared
    private var surah: Surah? { quran.surah(id: appState.state.selectedSurahId) }

    /// The verse "Next ayah" would show: the next one due, skipping the current one and those reviewed in this sitting.
    private var upcomingVerse: Verse? {
        guard let surah else { return nil }
        var state = appState.state
        var skip = reviewed.map { $0.id }
        if let verse { skip.append(verse.id) }
        for id in skip {
            state.reviewItems[id, default: ReviewItem(stage: StatsService.newVerseStage)].dueAt = .distantFuture
        }
        guard let next = StatsService.shared.nextReviewVerse(in: surah, state: state),
              !skip.contains(next.id) else { return nil }
        return next
    }

    var body: some View {
        VStack(spacing: 0) {
            GateHeader(title: tr("recall.header", surah?.title ?? ""), onClose: onClose) {
                Color.clear.frame(width: 44, height: 44)
            }
            if recitation.failed { RecitationError() }

            ScrollView(showsIndicators: false) {
                VStack(spacing: 20) {
                    if let verse {
                        HStack(spacing: 8) {
                            VerseMark(number: verse.id)
                            if let surah, stage == 0 || revealed {
                                VerseRecitationButton(player: recitation, ref: Mushaf.Ref(surah: surah.id, ayah: verse.id))
                            }
                        }
                    }
                    Text(caption)
                        .font(.system(size: 14))
                        .foregroundColor(DesignTokens.muted)
                        .multilineTextAlignment(.center)
                        .fixedSize(horizontal: false, vertical: true)

                    if let verse {
                        // People who don't read the Arabic script recall the transliteration instead.
                        let arabic = appState.state.readIn == .arabic
                        FadingVerse(words: arabic ? verse.words : verse.transliterationWords,
                                    stage: stage, revealed: revealed, arabic: arabic)

                        if stage == 0, arabic, appState.state.showTransliteration {
                            ReadingTransliteration(text: verse.transliteration, size: 20)
                        }
                        if stage == 0, !arabic, appState.state.showArabic {
                            ReadingArabic(text: verse.text, size: 28, color: DesignTokens.mutedStrong)
                        }

                        VerseDivider()
                        meaning(verse)
                    }
                }
                .frame(maxWidth: .infinity)
                .padding(.horizontal, 28)
                .padding(.top, 16)
                .padding(.bottom, 24)
            }

            GateBottomBar(label: barLabel, detail: verse.map { tr("gate.range_one", $0.id, surah?.totalVerses ?? 0) } ?? "") {
                ReadingSessionProgress(length: appState.state.readingSessionLength, language: appState.state.language)
                actions
                if Features.appPausing {
                    Text(tr("recall.opens_anyway"))
                        .font(.system(size: 12))
                        .foregroundColor(DesignTokens.muted)
                }
            }
        }
        .background(DesignTokens.paper.ignoresSafeArea())
        .onAppear(perform: start)
        .onDisappear { recitation.stop() }
        .onChange(of: verse?.id) { _ in recitation.stop() }
        .onChange(of: stage) { _ in recitation.stop() }
    }

    private var barLabel: String {
        reviewed.isEmpty ? tr("recall.review") : trp("done.ayahs_reviewed", reviewed.count)
    }

    private var caption: String {
        if marked { return tr("recall.noted") }
        if revealed { return stage == 3 ? tr("recall.green") : tr("recall.full") }
        switch stage {
        case 0: return tr("recall.stage0")
        case 1: return tr("recall.stage1")
        case 2: return tr("recall.stage2")
        default: return tr("recall.stage3")
        }
    }

    @ViewBuilder
    private func meaning(_ verse: Verse) -> some View {
        VStack(spacing: 14) {
            Overline(text: stage == 3 && !revealed ? tr("recall.means") : tr("recall.meaning"), color: DesignTokens.muted)
            if let translation = verse.translation {
                TranslationText.make(translation)
                    .font(DesignTokens.serif(20))
                    .foregroundColor(DesignTokens.inkSoft)
                    .lineSpacing(4)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                FootnotesView(text: revealed || stage < 3 ? verse.footnotes : nil)
            } else {
                Text(tr("recall.ayah_of", verse.id, surah?.title ?? ""))
                    .font(DesignTokens.serif(20))
                    .foregroundColor(DesignTokens.inkSoft)
            }
        }
    }

    @ViewBuilder
    private var actions: some View {
        if marked {
            nextOrDone(recalled: nil)
        } else if stage == 3 && !revealed {
            Button(tr("recall.tap_check")) { withAnimation { revealed = true } }
                .buttonStyle(PrimaryButtonStyle())
        } else if stage == 3 && revealed {
            HStack(spacing: 10) {
                Button(tr("recall.again_soon")) { mark(recalled: false) }
                    .buttonStyle(SoftButtonStyle())
                Button(tr("recall.knew")) { mark(recalled: true) }
                    .buttonStyle(PrimaryButtonStyle())
            }
        } else {
            VStack(spacing: 4) {
                nextOrDone(recalled: !revealed)
                if stage > 0 && !revealed {
                    Button(tr("recall.show_full")) { withAnimation { revealed = true } }
                        .buttonStyle(TextButtonStyle())
                }
            }
        }
    }

    /// "Next ayah" (when there's another to review) and "Done". `recalled` marks the current verse first; nil when it's marked already.
    @ViewBuilder
    private func nextOrDone(recalled: Bool?) -> some View {
        if let upcoming = upcomingVerse {
            HStack(spacing: 10) {
                Button(tr("recall.next")) {
                    if let recalled { record(recalled: recalled) }
                    show(upcoming)
                }
                .buttonStyle(SoftButtonStyle())
                Button(tr("common.done")) {
                    if let recalled { record(recalled: recalled) }
                    end()
                }
                .buttonStyle(PrimaryButtonStyle())
            }
        } else {
            Button(tr("common.done")) {
                if let recalled { record(recalled: recalled) }
                end()
            }
            .buttonStyle(PrimaryButtonStyle())
        }
    }

    private func start() {
        guard let surah, let next = StatsService.shared.nextReviewVerse(in: surah, state: appState.state) else { return }
        show(next)
    }

    private func show(_ next: Verse) {
        marked = false
        verse = next
        stage = StatsService.shared.reviewStage(for: next.id, state: appState.state)
        revealed = false
    }

    /// Records the current verse, once.
    private func record(recalled: Bool) {
        guard let verse, !marked else { return }
        appState.recordReview(verseId: verse.id, recalled: recalled)
        reviewed.append((verse.id, recalled))
        marked = true
    }

    /// Stage 3: the person said how it went. Offer the next ayah, or finish when there's none.
    private func mark(recalled: Bool) {
        if upcomingVerse == nil {
            record(recalled: recalled)
            end()
        } else {
            withAnimation { record(recalled: recalled) }
        }
    }

    private func end() {
        guard let surah, let last = reviewed.last else { onClose(); return }
        let strong = StatsService.shared.strongVerseCount(in: surah, state: appState.state)
        let upcoming = appState.state.reviewItems
            .filter { $0.value.dueAt > Date() }
            .sorted { $0.value.dueAt < $1.value.dueAt }
            .prefix(2)
            .map { tr("done.ayah_due", $0.key, RelativeDue.string(for: $0.value.dueAt)) }
            .joined(separator: "\n")
        let headline: String
        if reviewed.count > 1 {
            headline = trp("done.ayahs_reviewed", reviewed.count)
        } else {
            headline = last.recalled ? tr("done.ayah_reviewed", last.id) : tr("done.bring_back", last.id)
        }
        onFinish(DoneInfo(
            headline: headline,
            chip: tr("done.strong", strong, surah.totalVerses),
            cardLabel: tr("done.coming_up"),
            cardText: upcoming.isEmpty ? tr("done.ayah_soon", last.id) : upcoming,
            cardRef: tr("done.spaced")
        ))
    }
}

/// The verse word by word (Arabic right to left, or transliteration left to right), with words faded or hidden by stage.
struct FadingVerse: View {
    let words: [String]
    let stage: Int
    let revealed: Bool
    var arabic: Bool = true

    var body: some View {
        RightToLeftFlow(spacing: arabic ? 12 : 8, lineSpacing: 6, rightToLeft: arabic) {
            ForEach(Array(words.enumerated()), id: \.offset) { index, word in
                let look = wordStyle(index)
                Text(word)
                    .font(arabic ? DesignTokens.readingArabic(42) : DesignTokens.serif(28))
                    .foregroundColor(look.color)
                    .padding(.bottom, 2)
                    .overlay(
                        Rectangle()
                            .stroke(style: StrokeStyle(lineWidth: 2, dash: [2, 4]))
                            .foregroundColor(look.line)
                            .frame(height: 1),
                        alignment: .bottom
                    )
                    .animation(.easeInOut(duration: 0.3), value: revealed)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(accessibilityText)
    }

    private func wordStyle(_ index: Int) -> (color: Color, line: Color) {
        // Masked words are fully hidden (a dotted line keeps their place), so they have to be recalled.
        let hidden: Bool
        switch stage {
        case 1: hidden = index % 2 == 1
        case 2: hidden = index > 0
        case 3: hidden = true
        default: hidden = false
        }
        if revealed && hidden { return (DesignTokens.accent, .clear) }
        if hidden { return (.clear, DesignTokens.outline) }
        return (DesignTokens.ink, .clear)
    }

    private var accessibilityText: String {
        if revealed || stage == 0 { return words.joined(separator: " ") }
        if stage == 2, let first = words.first { return tr("recall.first_then", first) }
        return tr("recall.this_verse")
    }
}

/// Wrapping layout with centered lines; right to left for Arabic, left to right for transliteration.
struct RightToLeftFlow: Layout {
    var spacing: CGFloat = 8
    var lineSpacing: CGFloat = 4
    var rightToLeft = true

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? .infinity
        var lineWidth: CGFloat = 0
        var lineHeight: CGFloat = 0
        var totalHeight: CGFloat = 0
        var widest: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if lineWidth > 0 && lineWidth + spacing + size.width > maxWidth {
                totalHeight += lineHeight + lineSpacing
                widest = max(widest, lineWidth)
                lineWidth = 0
                lineHeight = 0
            }
            lineWidth += (lineWidth > 0 ? spacing : 0) + size.width
            lineHeight = max(lineHeight, size.height)
        }
        totalHeight += lineHeight
        widest = max(widest, lineWidth)
        return CGSize(width: proposal.width ?? widest, height: totalHeight)
    }

    /// Lines are centered, so a verse sits in the middle of the page like the reading view.
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        // Group words into lines first, then place each line centered, right to left.
        var lines: [[(index: Int, size: CGSize)]] = [[]]
        var lineWidth: CGFloat = 0
        for (index, view) in subviews.enumerated() {
            let size = view.sizeThatFits(.unspecified)
            if lineWidth > 0 && lineWidth + spacing + size.width > bounds.width {
                lines.append([])
                lineWidth = 0
            }
            lineWidth += (lineWidth > 0 ? spacing : 0) + size.width
            lines[lines.count - 1].append((index, size))
        }
        var y = bounds.minY
        for line in lines where !line.isEmpty {
            let width = line.reduce(0) { $0 + $1.size.width } + spacing * CGFloat(line.count - 1)
            let height = line.map(\.size.height).max() ?? 0
            if rightToLeft {
                var x = bounds.midX + width / 2
                for item in line {
                    subviews[item.index].place(at: CGPoint(x: x - item.size.width, y: y), proposal: ProposedViewSize(item.size))
                    x -= item.size.width + spacing
                }
            } else {
                var x = bounds.midX - width / 2
                for item in line {
                    subviews[item.index].place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(item.size))
                    x += item.size.width + spacing
                }
            }
            y += height + lineSpacing
        }
    }
}

// MARK: - Done

struct DoneView: View {
    let info: DoneInfo
    let streakDays: Int
    let unlockText: String
    let onDone: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            Spacer()
            VStack(spacing: 20) {
                Image(systemName: "checkmark")
                    .font(.system(size: 34, weight: .bold))
                    .foregroundColor(DesignTokens.accent)
                    .frame(width: 88, height: 88)
                    .background(Circle().fill(DesignTokens.accentTint))
                    .accessibilityHidden(true)
                VStack(spacing: 8) {
                    Text(info.headline)
                        .font(.system(size: 28, weight: .bold))
                        .foregroundColor(DesignTokens.ink)
                        .multilineTextAlignment(.center)
                    Text(unlockText)
                        .font(DesignTokens.body)
                        .foregroundColor(DesignTokens.muted)
                        .multilineTextAlignment(.center)
                }
                HStack(spacing: 10) {
                    StreakPill(text: trp("streak.days", streakDays))
                    InfoPill(text: info.chip)
                }
            }
            .padding(.horizontal, 24)
            Spacer()

            VStack(alignment: .leading, spacing: 8) {
                Overline(text: info.cardLabel)
                if info.cardTextIsArabic {
                    Text(info.cardText)
                        .font(DesignTokens.arabic(22))
                        .foregroundColor(DesignTokens.inkSoft)
                        .multilineTextAlignment(.trailing)
                        .frame(maxWidth: .infinity, alignment: .trailing)
                        .environment(\.layoutDirection, .rightToLeft)
                } else {
                    TranslationText.make(info.cardText)
                        .font(DesignTokens.body)
                        .foregroundColor(DesignTokens.inkSoft)
                        .lineSpacing(3)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Text(info.cardRef)
                    .font(DesignTokens.caption)
                    .foregroundColor(DesignTokens.muted)
            }
            .card(padding: 20, radius: DesignTokens.radiusXl)
            .padding(.horizontal, 24)
            .padding(.bottom, 24)

            Button(tr("common.done"), action: onDone)
                .buttonStyle(PrimaryButtonStyle())
                .padding(.horizontal, 24)
            if Features.appPausing {
                Text(tr("done.swipe_back"))
                    .font(DesignTokens.caption)
                    .foregroundColor(DesignTokens.muted)
                    .padding(.top, 14)
                    .padding(.bottom, 12)
            } else {
                Spacer().frame(height: 16)
            }
        }
        .background(DesignTokens.mist.ignoresSafeArea())
    }
}

// MARK: - Helpers

/// "1st", "1re", "1" in the app language.
enum Ordinal {
    static func string(_ n: Int) -> String { L10n.ordinal(n) }
}

enum RelativeDue {
    static func string(for date: Date, now: Date = Date()) -> String {
        let cal = Calendar.current
        let minutes = Int(date.timeIntervalSince(now) / 60)
        if minutes < 60 { return tr("due.in_minutes", max(1, minutes)) }
        if cal.isDateInToday(date) { return tr("due.later_today") }
        if cal.isDateInTomorrow(date) { return tr("due.tomorrow") }
        let days = cal.dateComponents([.day], from: cal.startOfDay(for: now), to: cal.startOfDay(for: date)).day ?? 2
        return trp("due.in_days", days)
    }
}

import SwiftUI
import FamilyControls
import ManagedSettings
struct SettingsView: View {
    @ObservedObject var appState: AppStateStore
    @ObservedObject var shield: ShieldService

    @State private var showAddAppSheet = false
    @State private var showResetConfirmation = false
    @State private var simulatorAlert = false
    @State private var languageSectionExpanded = false
    /// Wird, Reading and Reminders fold away, one open at a time, so all three fit on screen.
    private enum Fold { case wird, khatm, reading, reminders }
    @State private var openFold: Fold?
    @State private var showingKhatmSheet = false
    @State private var showingReciters = false
    @ObservedObject private var recitation = RecitationPlayer.shared
    @State private var shareUsage = Analytics.enabled
    @State private var noMailApp = false
    /// The wird sheet: nil = closed; `.some(nil)` = adding; `.some(item)` = editing it.
    @State private var wirdEditor: WirdEditorTarget?

    private let capsFont = Font.system(size: 13, weight: .semibold)
    private let sectionLabelFont = Font.system(size: 12, weight: .semibold)
    private var lang: Language { appState.state.language }

    var body: some View {
        VStack(spacing: 0) {
            pageTitle
                .background(DesignTokens.appBackground)

            Divider()
                .background(DesignTokens.cardBorder)
                .opacity(0)

            ScrollView {
                VStack(alignment: .leading, spacing: DesignTokens.spacing3xl) {
                    VStack(spacing: DesignTokens.spacingM) {
                        fold(.wird, tr("settings.wird"), wirdSummary) { wirdSection }
                        fold(.khatm, tr("khatm.title"), khatmSummary(appState.state.khatm)) {
                            KhatmPlanCard(appState: appState) { showingKhatmSheet = true }
                        }
                        fold(.reading, tr("settings.reading"), readingSummary) { readingSection }
                        fold(.reminders, tr("settings.reminders"),
                             appState.state.remindersOn ? reminderSummary(appState.state) : tr("remind.off_summary")) { remindersSection }
                    }
                    .padding(.top, DesignTokens.spacingL)
                    if Features.appPausing {
                        guardedAppsSection
                        lockScheduleSection
                    }
                    languageSection
                    improveSection
                    dataSection
                    aboutSection
                }
                .padding(.horizontal, DesignTokens.spacingXl)
                .padding(.bottom, 32)
            }
            .clipped()
        }
        .background(DesignTokens.appBackground)
        .sheet(isPresented: $showAddAppSheet) {
            addAppSheetContent
        }
        .sheet(item: $wirdEditor) { target in
            WirdEditorSheet(appState: appState, editing: target.item)
        }
        .sheet(isPresented: $showingKhatmSheet) { KhatmSheet(appState: appState) }
        .sheet(isPresented: $showingReciters) { ReciterSheet() }
        .confirmationDialog(Localization.L("settings.reset_confirm_title", lang), isPresented: $showResetConfirmation, titleVisibility: .visible) {
            Button(role: .destructive) {
                StatsService.shared.resetProgress()
                appState.reloadFromStorage()
            } label: {
                Text(Localization.L("common.reset", lang))
            }
            Button(role: .cancel) { } label: {
                Text(Localization.L("common.cancel", lang))
            }
        } message: {
            Text(Localization.L("settings.reset_confirm_message", lang))
        }
        .alert(tr("feedback.no_mail", feedbackAddress), isPresented: $noMailApp) {
            Button(tr("common.ok")) { }
        }
        .alert(Localization.L("setup.simulator_alert_title", lang), isPresented: $simulatorAlert) {
            Button(role: .cancel) { } label: {
                Text(Localization.L("common.ok", lang))
            }
        } message: {
            Text(Localization.L("setup.simulator_alert_message", lang))
        }
    }

    // MARK: - Page title

    private var pageTitle: some View {
        Text(Localization.L("settings.settings", lang))
            .font(.system(size: 20))
            .foregroundColor(DesignTokens.topBarTitle)
            .frame(maxWidth: .infinity, alignment: .center)
            .padding(.horizontal, DesignTokens.spacingXl)
            .padding(.top, DesignTokens.spacing2xl)
            .padding(.bottom, DesignTokens.spacingS)
    }

    // MARK: - Section 2 — Language

    private var languageSection: some View {
        VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
            Text(Localization.L("settings.language", lang))
                .font(sectionLabelFont)
                .tracking(0.22)
                .textCase(.uppercase)
                .foregroundColor(DesignTokens.sectionLabel)

            VStack(spacing: 0) {
                // Collapsed: single row showing current language; tap to expand
                Button {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        languageSectionExpanded.toggle()
                    }
                } label: {
                    HStack(spacing: DesignTokens.spacingM) {
                        Text(lang.flag)
                            .font(.system(size: 24))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(lang.displayName)
                                .font(.system(size: 17))
                                .foregroundColor(DesignTokens.primaryText)
                            Text(lang.nativeName)
                                .font(Font.system(size: 13))
                                .foregroundColor(DesignTokens.secondaryText)
                        }
                        Spacer()
                        Image(systemName: languageSectionExpanded ? "chevron.up" : "chevron.down")
                            .font(.system(size: 15, weight: .medium))
                            .foregroundColor(DesignTokens.secondaryText)
                    }
                    .padding(DesignTokens.spacingL)
                }
                .buttonStyle(.plain)

                if languageSectionExpanded {
                    Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                    ForEach(Array(Language.allCases.enumerated()), id: \.element) { index, lang in
                        languageRow(lang)
                        if index < Language.allCases.count - 1 {
                            Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                        }
                    }
                }
            }
        }
    }

    private func languageRow(_ option: Language) -> some View {
        let isSelected = appState.state.language == option
        return Button {
            appState.state.language = option
            withAnimation(.easeInOut(duration: 0.2)) {
                languageSectionExpanded = false
            }
        } label: {
            HStack(spacing: DesignTokens.spacingM) {
                Text(option.flag)
                    .font(.system(size: 24))
                VStack(alignment: .leading, spacing: 2) {
                    Text(option.displayName)
                        .font(.system(size: 17))
                        .foregroundColor(DesignTokens.primaryText)
                    Text(option.nativeName)
                        .font(Font.system(size: 13))
                        .foregroundColor(DesignTokens.secondaryText)
                }
                Spacer()
                if isSelected {
                    Image(systemName: "checkmark.circle.fill")
                        .font(.system(size: 22))
                        .foregroundColor(DesignTokens.gold)
                } else {
                    Image(systemName: "circle")
                        .font(.system(size: 22))
                        .foregroundColor(DesignTokens.secondaryText)
                }
            }
            .padding(DesignTokens.spacingL)
        }
        .buttonStyle(.plain)
    }

    // MARK: - Folding groups

    private func fold<Content: View>(_ which: Fold, _ title: String, _ summary: String,
                                     @ViewBuilder content: () -> Content) -> some View {
        let open = openFold == which
        return VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
            Button {
                withAnimation(.easeInOut(duration: 0.2)) { openFold = open ? nil : which }
            } label: {
                HStack(spacing: DesignTokens.spacingM) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title)
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundColor(DesignTokens.primaryText)
                        Text(summary)
                            .font(.system(size: 13))
                            .foregroundColor(DesignTokens.secondaryText)
                            .lineLimit(1)
                    }
                    Spacer()
                    Image(systemName: "chevron.down")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundColor(DesignTokens.secondaryText)
                        .rotationEffect(.degrees(open ? 180 : 0))
                }
                .padding(DesignTokens.spacingL)
                .background(DesignTokens.cardBackground)
                .clipShape(RoundedRectangle(cornerRadius: DesignTokens.radiusLg))
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityValue(open ? tr("common.open") : tr("common.closed"))
            if open { content() }
        }
    }

    private var wirdSummary: String {
        let names = appState.state.wird.compactMap { QuranService.shared.surah(id: $0.surahId)?.title }
        return names.isEmpty ? tr("wird.add") : names.joined(separator: ", ")
    }

    private var readingSummary: String {
        let s = appState.state
        let minutes = String(format: Localization.L("reading.session_minutes", lang), s.readingSessionLength.rawValue)
        return [s.goal.title, s.readIn.label, minutes].joined(separator: " · ")
    }

    // MARK: - Reminders

    private var remindersSection: some View {
        VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
            VStack(spacing: 0) {
                settingToggle(tr("settings.reading_reminders"), tr("settings.reminders_detail"),
                              Binding(get: { appState.state.remindersOn }, set: { appState.state.remindersOn = $0 }))
                if appState.state.remindersOn {
                    Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                    ReminderOptions(appState: appState)
                        .padding(DesignTokens.spacingL)
                }
            }
            .background(DesignTokens.cardBackground)
            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.radiusLg))
        }
    }

    // MARK: - My wird

    private var wirdSection: some View {
        VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
            WirdSettingsList(appState: appState) { wirdEditor = WirdEditorTarget(item: $0) }
        }
    }

    // MARK: - Section 3 — Reading

    private var readingSection: some View {
        VStack(alignment: .leading, spacing: DesignTokens.spacingM) {

            VStack(spacing: 0) {
                goalRow
                Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                readInRows
                Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                reciterRow
                Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                readingSessionRow
            }
            .background(DesignTokens.cardBackground)
            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.radiusLg))
        }
    }

    /// "Reciter", with who it is now; opens the picker.
    private var reciterRow: some View {
        let reciter = recitation.reciter
        return Button { showingReciters = true } label: {
            HStack(spacing: DesignTokens.spacingM) {
                ReciterAvatar(reciter: reciter, size: 40)
                VStack(alignment: .leading, spacing: 2) {
                    Text(tr("settings.reciter"))
                        .font(.system(size: 17))
                        .foregroundColor(DesignTokens.primaryText)
                    Text(([reciter.name] + (reciter.style.map { [tr($0)] } ?? [])).joined(separator: " · "))
                        .font(.system(size: 13))
                        .foregroundColor(DesignTokens.muted)
                }
                Spacer()
                Image(systemName: "chevron.forward")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(DesignTokens.muted)
            }
            .padding(DesignTokens.spacingL)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private var goalRow: some View {
        VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
            Text(tr("settings.goal"))
                .font(.system(size: 17))
                .foregroundColor(DesignTokens.primaryText)
            ForEach(ReadingGoal.allCases) { goal in
                let on = appState.state.goal == goal
                Button { appState.setGoal(goal) } label: {
                    HStack(spacing: DesignTokens.spacingM) {
                        Image(systemName: goal.systemImage)
                            .font(.system(size: 16))
                            .foregroundColor(on ? .white : DesignTokens.accent)
                            .frame(width: 36, height: 36)
                            .background(RoundedRectangle(cornerRadius: DesignTokens.radiusSm).fill(on ? DesignTokens.accent : DesignTokens.accentTint))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(goal.title)
                                .font(.system(size: 16, weight: .semibold))
                                .foregroundColor(DesignTokens.ink)
                            Text(goal.summary)
                                .font(.system(size: 13))
                                .foregroundColor(DesignTokens.muted)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        Spacer()
                        if on {
                            Image(systemName: "checkmark")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundColor(DesignTokens.accent)
                        }
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .padding(DesignTokens.spacingL)
    }

    /// Which text is shown large, and which others go underneath.
    private var readInRows: some View {
        let readIn = appState.state.readIn
        return VStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 10) {
                Text(tr("settings.read_in"))
                    .font(.system(size: 17))
                    .foregroundColor(DesignTokens.primaryText)
                ReadInPicker(selection: Binding(get: { appState.state.readIn }, set: { appState.state.readIn = $0 }), long: true)
                readingPreview
            }
            .padding(DesignTokens.spacingL)
            if readIn != .arabic {
                Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                settingToggle(tr("settings.show_arabic"), tr("settings.show_arabic_detail"),
                              Binding(get: { appState.state.showArabic }, set: { appState.state.showArabic = $0 }))
            }
            if readIn != .transliteration {
                Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                settingToggle(tr("settings.show_translit"), tr("settings.show_translit_detail"),
                              Binding(get: { appState.state.showTransliteration }, set: { appState.state.showTransliteration = $0 }))
            }
            if readIn != .english {
                Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                settingToggle(tr("settings.show_meaning"), tr("settings.show_meaning_detail"),
                              Binding(get: { appState.state.showMeaning }, set: { appState.state.showMeaning = $0 }))
            }
        }
    }

    @ViewBuilder
    private var readingPreview: some View {
        if let surah = QuranService.shared.surah(id: 108),
           let verse = surah.verses.first(where: { $0.id == 2 }) {
            VStack(spacing: DesignTokens.spacingM) {
                HStack(spacing: DesignTokens.spacingS) {
                    Text(Localization.L("settings.reading_preview", lang))
                        .font(.caption.weight(.semibold))
                    Spacer(minLength: 0)
                    Text(surah.title)
                        .font(.caption)
                }
                .foregroundStyle(DesignTokens.muted)

                VerseMark(number: verse.id)
                VerseLines(verse: verse, state: appState.state)
            }
            .padding(DesignTokens.spacingL)
            .background(DesignTokens.paper, in: RoundedRectangle(cornerRadius: DesignTokens.radiusLg))
        }
    }

    private func settingToggle(_ title: String, _ detail: String, _ isOn: Binding<Bool>) -> some View {
        Toggle(isOn: isOn) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 17))
                    .foregroundColor(DesignTokens.primaryText)
                Text(detail)
                    .font(.system(size: 13))
                    .foregroundColor(DesignTokens.secondaryText)
            }
        }
        .tint(DesignTokens.accent)
        .padding(DesignTokens.spacingL)
    }

    // MARK: - Help improve Tilawa

    private var improveSection: some View {
        VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
            Text(tr("settings.improve"))
                .font(sectionLabelFont)
                .tracking(0.22)
                .textCase(.uppercase)
                .foregroundColor(DesignTokens.sectionLabel)
            VStack(spacing: 0) {
                Button(action: sendFeedback) {
                    HStack(spacing: DesignTokens.spacingM) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(tr("feedback.send"))
                                .font(.system(size: 17))
                                .foregroundColor(DesignTokens.primaryText)
                            Text(tr("feedback.send_detail"))
                                .font(.system(size: 13))
                                .foregroundColor(DesignTokens.secondaryText)
                        }
                        Spacer()
                        Image(systemName: "envelope")
                            .font(.system(size: 15, weight: .medium))
                            .foregroundColor(DesignTokens.accent)
                    }
                    .padding(DesignTokens.spacingL)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                settingToggle(tr("usage.share"), tr("usage.share_detail"), Binding(get: { shareUsage }, set: { on in
                    // Said once, before it stops: so we can tell how many people turn it off.
                    if !on { Analytics.track("usage_sharing_off") }
                    Analytics.enabled = on
                    shareUsage = on
                }))
            }
            .background(DesignTokens.cardBackground)
            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.radiusLg))
        }
    }

    /// Opens an email to us with the app version, phone and language filled in underneath.
    private func sendFeedback() {
        Analytics.track(AnalyticsEvent.feedbackOpened)
        var system = utsname()
        uname(&system)
        let model = withUnsafePointer(to: &system.machine) {
            $0.withMemoryRebound(to: CChar.self, capacity: 1) { String(cString: $0) }
        }
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? ""
        let body = "\n\n\n—\nTilawa \(version) · iOS \(UIDevice.current.systemVersion) · \(model) · \(L10n.language.localeCode)"
        var mail = URLComponents()
        mail.scheme = "mailto"
        mail.path = feedbackAddress
        mail.queryItems = [URLQueryItem(name: "subject", value: tr("feedback.subject")), URLQueryItem(name: "body", value: body)]
        guard let url = mail.url else { noMailApp = true; return }
        UIApplication.shared.open(url) { opened in
            if !opened { noMailApp = true }
        }
    }

    // MARK: - Lock schedule

    private var lockScheduleSection: some View {
        VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
            Text(tr("lock.title"))
                .font(sectionLabelFont)
                .tracking(0.22)
                .textCase(.uppercase)
                .foregroundColor(DesignTokens.sectionLabel)

            VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
                HStack(spacing: DesignTokens.spacingM) {
                    Image(systemName: "timer")
                        .font(.system(size: 18))
                        .foregroundColor(DesignTokens.ink)
                        .frame(width: 36, height: 36)
                        .background(DesignTokens.gold.opacity(0.25))
                        .clipShape(RoundedRectangle(cornerRadius: DesignTokens.radiusMd))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(tr("lock.after"))
                            .font(.system(size: 17))
                            .foregroundColor(DesignTokens.primaryText)
                        Text(tr("lock.detail"))
                            .font(Font.system(size: 13))
                            .foregroundColor(DesignTokens.secondaryText)
                    }
                    Spacer(minLength: 0)
                }

                Picker("", selection: $shield.nextSessionDelay) {
                    Text(tr("lock.m15")).tag(ShieldService.NextSessionDelay.m15)
                    Text(tr("lock.m30")).tag(ShieldService.NextSessionDelay.m30)
                    Text(tr("lock.m60")).tag(ShieldService.NextSessionDelay.m60)
                    Text(tr("lock.h2")).tag(ShieldService.NextSessionDelay.h2)
                    Text(tr("lock.none")).tag(ShieldService.NextSessionDelay.none)
                }
                .pickerStyle(.segmented)
            }
            .padding(DesignTokens.spacingL)
            .background(DesignTokens.cardBackground)
            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.radiusLg))
            .overlay(
                RoundedRectangle(cornerRadius: DesignTokens.radiusLg)
                    .stroke(DesignTokens.cardBorder, lineWidth: 1)
            )
        }
    }

    private var readingSessionRow: some View {
        let title = Localization.L("reading.session_length", lang)

        return VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
            HStack(spacing: DesignTokens.spacingM) {
                Image(systemName: "timer")
                    .font(.system(size: 18))
                    .foregroundColor(DesignTokens.accent)
                    .frame(width: 36, height: 36)
                    .background(DesignTokens.accentTint)
                    .clipShape(RoundedRectangle(cornerRadius: DesignTokens.radiusSm))
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 17))
                        .foregroundColor(DesignTokens.primaryText)
                    Text(Localization.L("reading.session_length_subtitle", lang))
                        .font(Font.system(size: 13))
                        .foregroundColor(DesignTokens.secondaryText)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 0)
            }
            ReadingSessionLengthPicker(length: $appState.state.readingSessionLength, language: lang)
        }
        .padding(DesignTokens.spacingL)
    }

    // MARK: - Section 1 — Guarded apps (primary)

    private var guardedAppsSection: some View {
        VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
            HStack(spacing: DesignTokens.spacingS) {
                Image(systemName: "lock.shield.fill")
                    .font(.system(size: 18))
                    .foregroundColor(DesignTokens.gold)
                Text(Localization.L("settings.guarded_apps", lang))
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundColor(DesignTokens.primaryText)
            }
            Text(Localization.L("settings.guarded_apps_subtitle", lang))
                .font(Font.system(size: 14))
                .foregroundColor(DesignTokens.secondaryText)
                .fixedSize(horizontal: false, vertical: true)

            VStack(spacing: 0) {
                let appTokens = Array(shield.selection.applicationTokens)
                let catTokens = Array(shield.selection.categoryTokens)
                ForEach(Array(appTokens.enumerated()), id: \.offset) { index, token in
                    guardedAppRow(token: token)
                    let hasMoreApps = index < appTokens.count - 1
                    let hasCatsAfterApps = index == appTokens.count - 1 && !catTokens.isEmpty
                    if hasMoreApps || hasCatsAfterApps {
                        Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                    }
                }
                ForEach(Array(catTokens.enumerated()), id: \.offset) { index, token in
                    guardedCategoryRow(token: token)
                    if index < catTokens.count - 1 {
                        Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                    }
                }
                if !appTokens.isEmpty || !catTokens.isEmpty {
                    Rectangle().fill(DesignTokens.cardBorder).frame(height: 1)
                }
                addAppRow
            }
            .padding(.top, DesignTokens.spacingS)
        }
        .padding(DesignTokens.spacingL)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(DesignTokens.gold.opacity(0.06))
        .clipShape(RoundedRectangle(cornerRadius: DesignTokens.radiusLg))
        .overlay(
            RoundedRectangle(cornerRadius: DesignTokens.radiusLg)
                .stroke(DesignTokens.gold.opacity(0.2), lineWidth: 1)
        )
        .overlay(
            Rectangle()
                .fill(DesignTokens.gold)
                .frame(width: 3),
            alignment: .leading
        )
    }

    private func guardedAppRow(token: ApplicationToken) -> some View {
        let isOn = shield.isAppShieldEnabled(token)
        return HStack(spacing: DesignTokens.spacingM) {
            Label(token)
                .labelStyle(.titleAndIcon)
            Spacer()
            Toggle("", isOn: Binding(
                get: { isOn },
                set: { shield.setAppShieldEnabled(token, enabled: $0) }
            ))
            .labelsHidden()
            .tint(DesignTokens.gold)
        }
        .padding(DesignTokens.spacingL)
    }

    private func guardedCategoryRow(token: ActivityCategoryToken) -> some View {
        let isOn = shield.isCategoryShieldEnabled(token)
        return HStack(spacing: DesignTokens.spacingM) {
            Label(token)
                .labelStyle(.titleAndIcon)
            Spacer()
            Toggle("", isOn: Binding(
                get: { isOn },
                set: { shield.setCategoryShieldEnabled(token, enabled: $0) }
            ))
            .labelsHidden()
            .tint(DesignTokens.gold)
        }
        .padding(DesignTokens.spacingL)
    }

    private var addAppRow: some View {
        Button {
            if Device.isSimulator {
                simulatorAlert = true
            } else {
                showAddAppSheet = true
            }
        } label: {
            HStack(spacing: DesignTokens.spacingM) {
                Image(systemName: "plus.circle.fill")
                    .font(.system(size: 20))
                    .foregroundColor(DesignTokens.gold)
                Text(Localization.L("settings.add_app", lang))
                    .font(.system(size: 17, weight: .medium))
                    .foregroundColor(DesignTokens.primaryText)
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 14, weight: .medium))
                    .foregroundColor(DesignTokens.gold)
            }
            .padding(DesignTokens.spacingL)
            .background(DesignTokens.gold.opacity(0.12))
            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.radiusMd))
            .overlay(
                RoundedRectangle(cornerRadius: DesignTokens.radiusMd)
                    .stroke(DesignTokens.gold.opacity(0.3), lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
    }

    private var addAppSheetContent: some View {
        NavigationStack {
            VStack(spacing: 0) {
                RoundedRectangle(cornerRadius: 2.5)
                    .fill(DesignTokens.secondaryText.opacity(0.6))
                    .frame(width: 36, height: 5)
                    .padding(.top, DesignTokens.spacingM)

                Text(Localization.L("settings.choose_apps_to_guard", lang))
                    .font(capsFont)
                    .tracking(0.22)
                    .textCase(.uppercase)
                    .foregroundColor(DesignTokens.primaryText)
                    .padding(.top, DesignTokens.spacingL)
                    .padding(.bottom, DesignTokens.spacingM)

                FamilyActivityPicker(selection: $shield.selection)
                    .padding(.horizontal)

                Spacer()
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(DesignTokens.appBackground)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button {
                        print("[Tilawa] Settings Done: applyShield + startFullDayMonitoring (stay on TabView, no gate)")
                        shield.applyShield()
                        shield.startFullDayMonitoring()
                        shield.skipGateAfterAddingApps = true
                        showAddAppSheet = false
                    } label: {
                        Text(Localization.L("common.done", lang))
                    }
                    .buttonStyle(.plain)
                    .font(Font.system(size: 16, weight: .semibold))
                    .foregroundColor(DesignTokens.gold)
                }
            }
        }
    }

    // MARK: - Section 4 — Data

    private var dataSection: some View {
        VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
            Text(Localization.L("settings.data", lang))
                .font(sectionLabelFont)
                .tracking(0.22)
                .textCase(.uppercase)
                .foregroundColor(DesignTokens.sectionLabel)

            Button {
                showResetConfirmation = true
            } label: {
                HStack(spacing: DesignTokens.spacingM) {
                    Image(systemName: "arrow.clockwise")
                        .font(.system(size: 16))
                        .foregroundColor(DesignTokens.danger)
                        .frame(width: 36, height: 36)
                        .background(DesignTokens.dangerBg)
                        .clipShape(RoundedRectangle(cornerRadius: DesignTokens.radiusMd))
                        .overlay(RoundedRectangle(cornerRadius: DesignTokens.radiusMd).stroke(DesignTokens.dangerBorder, lineWidth: 1))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(Localization.L("settings.reset_progress", lang))
                            .font(.system(size: 17))
                            .foregroundColor(DesignTokens.danger)
                        Text(Localization.L("settings.reset_progress_subtitle", lang))
                            .font(Font.system(size: 13))
                            .foregroundColor(DesignTokens.secondaryText)
                    }
                    Spacer()
                    Image(systemName: "chevron.right")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(DesignTokens.danger)
                }
                .padding(DesignTokens.spacingL)
            }
            .buttonStyle(.plain)
        }
    }

    // MARK: - About

    private var aboutSection: some View {
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"
        return VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
            Text(Localization.L("settings.about", lang))
                .font(sectionLabelFont)
                .textCase(.uppercase)
                .foregroundStyle(DesignTokens.sectionLabel)
                .accessibilityAddTraits(.isHeader)

            VStack(alignment: .leading, spacing: 0) {
                VStack(alignment: .leading, spacing: DesignTokens.spacingXs) {
                    (Text("Tilaw").foregroundColor(DesignTokens.ink) + Text("a").foregroundColor(DesignTokens.accent))
                        .font(.title2.weight(.semibold))
                    Text(String(format: Localization.L("settings.version_format", lang), version))
                        .font(.caption)
                        .foregroundStyle(DesignTokens.muted)
                }
                .padding(DesignTokens.spacingL)

                Rectangle().fill(DesignTokens.hairline).frame(height: 1)

                VStack(alignment: .leading, spacing: DesignTokens.spacingM) {
                    attributionLink(
                        "settings.about_quran",
                        credit: String(format: Localization.L("settings.about_uthmanic", lang), "quran-json"),
                        destination: URL(string: "https://github.com/risan/quran-json")!
                    )
                    attributionLink(
                        "settings.about_transliteration",
                        credit: "tanzil.net",
                        destination: URL(string: "https://tanzil.net")!
                    )
                    attributionLink(
                        "settings.about_pages",
                        credit: "Tanzil Quran metadata · CC BY 3.0",
                        destination: URL(string: "https://tanzil.net/docs/quran_metadata")!
                    )
                    attributionLink(
                        "settings.about_translation",
                        credit: TranslationText.credit,
                        destination: URL(string: "https://quranenc.com/en/browse/english_saheeh")!
                    )
                    attributionLink(
                        "audio.credit",
                        credit: "\(RecitationPlayer.shared.reciter.name) · Quran Foundation",
                        destination: URL(string: "https://quran.foundation")!
                    )
                }
                .padding(DesignTokens.spacingL)

                Rectangle().fill(DesignTokens.hairline).frame(height: 1)

                Link(destination: URL(string: "https://tilawa.app/privacy")!) {
                    HStack(spacing: DesignTokens.spacingM) {
                        Text(Localization.L("settings.privacy_policy", lang))
                            .font(.subheadline.weight(.semibold))
                        Spacer(minLength: 0)
                        Image(systemName: "arrow.up.right")
                            .font(.footnote.weight(.semibold))
                            .accessibilityHidden(true)
                    }
                    .foregroundStyle(DesignTokens.accent)
                    .frame(minHeight: 48)
                    .padding(.horizontal, DesignTokens.spacingL)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
            .background(DesignTokens.surface)
            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.radiusLg))

            Text(Localization.L("settings.about_made_with", lang))
                .font(.caption)
                .foregroundStyle(DesignTokens.muted)
                .multilineTextAlignment(.leading)
        }
    }

    private func attributionLink(_ title: String, credit: String, destination: URL) -> some View {
        Link(destination: destination) {
            VStack(alignment: .leading, spacing: 3) {
                Text(Localization.L(title, lang))
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(DesignTokens.ink)
                Text(credit)
                    .font(.footnote)
                    .foregroundStyle(DesignTokens.accent)
            }
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Language display helpers

extension Language {
    var flag: String {
        switch self {
        case .english: return "🇬🇧"
        case .french: return "🇫🇷"
        case .arabic: return "🇸🇦"
        }
    }

    var displayName: String {
        switch self {
        case .english: return tr("lang.english")
        case .french: return tr("lang.french")
        case .arabic: return tr("lang.arabic")
        }
    }

    var nativeName: String {
        switch self {
        case .english: return "English"
        case .french: return "Français"
        case .arabic: return "العربية"
        }
    }
}

#Preview {
    SettingsView(appState: AppStateStore(), shield: ShieldService.shared)
}

/// Which wird item the Settings sheet edits (nil item = adding a new one).
struct WirdEditorTarget: Identifiable {
    let item: WirdItem?
    var id: Int { item?.id ?? -1 }
}

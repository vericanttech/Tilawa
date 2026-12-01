import Foundation
import UIKit
#if canImport(FirebaseAnalytics)
import FirebaseAnalytics
#endif

/// Anonymous usage counts, to learn how Tilawa is used: sessions finished, days read, plans started.
///
/// What is sent: the event name, a few plain numbers or choices (minutes, verse count, goal, language), the app
/// version and platform, and a random install ID that is not tied to anything else.
/// What is never sent: names, emails, contacts, location, or which surahs and verses someone reads.
///
/// The person can turn it off in Settings ("Share anonymous usage"); then nothing is sent at all.
/// Events go to Google Firebase Analytics (project "tilawa-reading"), and are also printed in debug builds.
/// The switch also turns off what Firebase collects by itself (first open, app updates, time in the app).
/// The event names match the Android app. Without the Firebase package in Xcode, events are only printed.
enum Analytics {
    struct Event {
        let name: String
        let props: [String: String]
        let installId: String
        let time: Date
    }

    /// Sends one event.
    static var sink: (Event) -> Void = { event in
        #if DEBUG
        print("[TilawaAnalytics] \(event.name) \(event.props)")
        #endif
        #if canImport(FirebaseAnalytics)
        var params: [String: Any] = [:]
        for (key, value) in event.props {
            // Firebase adds platform, versions and language itself.
            if ["platform", "app_version", "os_version", "language"].contains(key) { continue }
            if let number = Int(value) { params[key] = number } else { params[key] = String(value.prefix(100)) }
        }
        params["app_language"] = event.props["language"]
        FirebaseAnalytics.Analytics.logEvent(event.name, parameters: params)
        #endif
    }

    /// Called once at launch, after Firebase is set up: applies the Settings switch to Firebase.
    static func start() {
        #if canImport(FirebaseAnalytics)
        FirebaseAnalytics.Analytics.setAnalyticsCollectionEnabled(enabled)
        #endif
    }

    private static let defaults = UserDefaults.standard
    private static let enabledKey = "analytics.shareUsage"
    private static let idKey = "analytics.installId"
    private static let lastOpenKey = "analytics.lastOpenDay"

    /// "Share anonymous usage" in Settings. On by default; off sends nothing.
    static var enabled: Bool {
        get { defaults.object(forKey: enabledKey) as? Bool ?? true }
        set {
            defaults.set(newValue, forKey: enabledKey)
            #if canImport(FirebaseAnalytics)
            FirebaseAnalytics.Analytics.setAnalyticsCollectionEnabled(newValue)
            #endif
        }
    }

    private static var installId: String {
        if let id = defaults.string(forKey: idKey) { return id }
        let id = UUID().uuidString
        defaults.set(id, forKey: idKey)
        return id
    }

    private static let base: [String: String] = {
        var build = "release"
        #if DEBUG
        build = "debug"
        #endif
        return [
            "platform": "ios",
            "app_version": Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "",
            "os_version": UIDevice.current.systemVersion,
            "build": build,
        ]
    }()

    static func track(_ name: String, _ props: [String: Any?] = [:]) {
        guard enabled else { return }
        var all = base
        all["language"] = L10n.language.localeCode
        for (key, value) in props {
            if let value { all[key] = "\(value)" }
        }
        sink(Event(name: name, props: all, installId: installId, time: Date()))
    }

    /// Once a day, the first time the app comes to the front: how many days people come back.
    static func trackDailyOpen() {
        let today = Calendar.current.startOfDay(for: Date()).timeIntervalSince1970
        guard defaults.double(forKey: lastOpenKey) != today else { return }
        defaults.set(today, forKey: lastOpenKey)
        track(AnalyticsEvent.dailyOpen)
    }

    /// Where the next reading session is opened from ("today", "reminder" …); read when it starts.
    static var nextSource = "pause"
}

/// Every event the app sends, in one place (the same names on Android).
enum AnalyticsEvent {
    // Firebase keeps "app_open" and "session_start" for itself, hence these names.
    static let dailyOpen = "daily_open"
    static let onboardingDone = "onboarding_done"
    static let sessionStart = "reading_start"
    static let sessionDone = "reading_done"
    static let goalChanged = "goal_changed"
    static let wirdAdded = "wird_added"
    static let khatmStarted = "khatm_started"
    static let khatmDayDone = "khatm_day_done"
    static let khatmFinished = "khatm_finished"
    static let khatmStopped = "khatm_stopped"
    static let remindersChanged = "reminders_changed"
    static let feedbackOpened = "feedback_opened"
}

/// Where feedback goes.
let feedbackAddress = "feedback@tilawa.app"

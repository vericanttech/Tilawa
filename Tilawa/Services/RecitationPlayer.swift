import AVFoundation
import Combine
import UIKit

/// A recitation streamed ayah by ayah from Quran Foundation (same list and folders as Reciters.kt on Android).
/// `folder` is where its files are on verses.quran.foundation; `country` and `style` are catalog keys.
///
/// A photo is optional: add an image set named `reciter-<id>` to the asset catalog (square, at least 400 px),
/// with permission to use it, and the picker shows it in place of the initial.
struct Reciter: Identifiable, Equatable {
    let id: String
    let name: String
    let nameArabic: String
    let folder: String
    let country: String
    var style: String? = nil

    static let all: [Reciter] = [
        Reciter(id: "alafasy", name: "Mishary Rashid Alafasy", nameArabic: "مشاري راشد العفاسي", folder: "Alafasy/mp3", country: "country.kuwait"),
        Reciter(id: "abdulbaset_murattal", name: "Abdul Basit Abdus-Samad", nameArabic: "عبد الباسط عبد الصمد", folder: "AbdulBaset/Murattal/mp3", country: "country.egypt", style: "style.murattal"),
        Reciter(id: "abdulbaset_mujawwad", name: "Abdul Basit Abdus-Samad", nameArabic: "عبد الباسط عبد الصمد", folder: "AbdulBaset/Mujawwad/mp3", country: "country.egypt", style: "style.mujawwad"),
        Reciter(id: "minshawi_murattal", name: "Muhammad Siddiq al-Minshawi", nameArabic: "محمد صديق المنشاوي", folder: "Minshawi/Murattal/mp3", country: "country.egypt", style: "style.murattal"),
        Reciter(id: "minshawi_mujawwad", name: "Muhammad Siddiq al-Minshawi", nameArabic: "محمد صديق المنشاوي", folder: "Minshawi/Mujawwad/mp3", country: "country.egypt", style: "style.mujawwad"),
        Reciter(id: "sudais", name: "Abdur-Rahman as-Sudais", nameArabic: "عبد الرحمن السديس", folder: "Sudais/mp3", country: "country.saudi"),
        Reciter(id: "shuraym", name: "Sa'ud ash-Shuraym", nameArabic: "سعود الشريم", folder: "Shuraym/mp3", country: "country.saudi"),
        Reciter(id: "shatri", name: "Abu Bakr al-Shatri", nameArabic: "أبو بكر الشاطري", folder: "Shatri/mp3", country: "country.saudi"),
        Reciter(id: "rifai", name: "Hani ar-Rifai", nameArabic: "هاني الرفاعي", folder: "Rifai/mp3", country: "country.saudi"),
    ]

    static func byId(_ id: String?) -> Reciter { all.first { $0.id == id } ?? all[0] }

    /// Country and style, e.g. "Egypt · Murattal".
    var details: String { ([tr(country)] + (style.map { [tr($0)] } ?? [])).joined(separator: " · ") }
}

/// Streams the selected range in the chosen reciter's voice, with the next two ayahs queued ahead of playback.
@MainActor
final class RecitationPlayer: ObservableObject {
    static let shared = RecitationPlayer()
    /// The start of Al-Fatihah, played as a sample in the reciter picker.
    static let sample = (1...4).map { Mushaf.Ref(surah: 1, ayah: $0) }
    private static let reciterKey = "recitationReciter"

    /// Who recites everywhere the app plays the Quran. Kept on this device.
    @Published private(set) var reciter = Reciter.byId(UserDefaults.standard.string(forKey: RecitationPlayer.reciterKey))
    /// The reciter whose sample is playing in the picker, if any.
    @Published private(set) var previewing: Reciter?
    @Published private(set) var current: Mushaf.Ref?
    @Published private(set) var wantsPlayback = false
    @Published private(set) var failed = false

    private let player = AVQueuePlayer()
    private let audioSession = AVAudioSession.sharedInstance()
    private var remaining: ArraySlice<Mushaf.Ref> = []
    /// The whole range being played, and whose voice the queued items are in.
    private var sequence: [Mushaf.Ref] = []
    private var queueReciter = Reciter.all[0]
    private var queued: [(item: AVPlayerItem, ref: Mushaf.Ref)] = []
    private var itemStatusObserver: AnyCancellable?
    private var sessionObservers = Set<AnyCancellable>()
    private var sessionActive = false

    private init() {
        let center = NotificationCenter.default
        player.actionAtItemEnd = .advance
        player.publisher(for: \.currentItem, options: [.new])
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in self?.updateCurrentItem() }
            .store(in: &sessionObservers)
        center.publisher(for: .AVPlayerItemDidPlayToEndTime)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] notification in
                guard let self, let item = notification.object as? AVPlayerItem,
                      item === queued.last?.item, remaining.isEmpty else { return }
                stop()
            }
            .store(in: &sessionObservers)
        center.publisher(for: .AVPlayerItemFailedToPlayToEndTime)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] notification in self?.failIfCurrent(notification.object as? AVPlayerItem) }
            .store(in: &sessionObservers)
        center.publisher(for: AVAudioSession.interruptionNotification, object: audioSession)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] notification in
                guard let type = notification.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
                      type == AVAudioSession.InterruptionType.began.rawValue else { return }
                self?.pause()
            }
            .store(in: &sessionObservers)
        center.publisher(for: UIApplication.didEnterBackgroundNotification)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in self?.pause() }
            .store(in: &sessionObservers)
    }

    func toggleVerse(_ ref: Mushaf.Ref) {
        if previewing == nil, current == ref {
            toggle()
        } else {
            selectSequence([ref])
        }
    }

    func toggleSequence(_ refs: [Mushaf.Ref], startingAt index: Int = 0) {
        if previewing == nil, let current, refs.contains(current) {
            toggle()
        } else {
            selectSequence(refs, startingAt: index)
        }
    }

    func selectSequence(_ refs: [Mushaf.Ref], startingAt index: Int = 0, autoplay: Bool = true) {
        guard refs.indices.contains(index) else { return }
        stop()
        sequence = refs
        queueReciter = reciter
        remaining = refs[index...]
        fillQueue()
        updateCurrentItem()
        if autoplay { play() }
    }

    /// Plays the sample in `r`'s voice, or stops it if it's the sample playing.
    func togglePreview(_ r: Reciter) {
        if previewing == r {
            stop()
            return
        }
        stop()
        previewing = r
        queueReciter = r
        remaining = Self.sample[...]
        fillQueue()
        updateCurrentItem()
        play()
    }

    /// Chooses who recites from now on. What was playing carries on from the same ayah in the new voice.
    func choose(_ r: Reciter) {
        guard r != reciter else { return }
        reciter = r
        UserDefaults.standard.set(r.id, forKey: Self.reciterKey)
        if previewing == nil, let current, let index = sequence.firstIndex(of: current) {
            selectSequence(sequence, startingAt: index, autoplay: wantsPlayback)
        }
    }

    func stop() {
        pause()
        previewing = nil
        sequence = []
        itemStatusObserver = nil
        queued.removeAll()
        remaining = []
        player.removeAllItems()
        current = nil
        failed = false
    }

    private func toggle() {
        if wantsPlayback { pause() } else { play() }
    }

    private func fillQueue() {
        let folder = URL(string: "https://verses.quran.foundation/")!.appendingPathComponent(queueReciter.folder)
        while queued.count < 3, let ref = remaining.popFirst() {
            // The provider's ayah files use three digits each for surah and ayah.
            let filename = String(format: "%03d%03d.mp3", ref.surah, ref.ayah)
            let item = AVPlayerItem(url: folder.appendingPathComponent(filename))
            player.insert(item, after: queued.last?.item)
            queued.append((item, ref))
        }
    }

    private func updateCurrentItem() {
        guard let item = player.currentItem,
              let index = queued.firstIndex(where: { $0.item === item }) else { return }
        if index > 0 { queued.removeFirst(index) }
        current = queued[0].ref
        itemStatusObserver = item.publisher(for: \.status)
            .filter { $0 == .failed }
            .receive(on: DispatchQueue.main)
            .sink { [weak self, weak item] _ in self?.failIfCurrent(item) }
        fillQueue()
    }

    private func play() {
        do {
            if !sessionActive {
                try audioSession.setCategory(.playback, mode: .spokenAudio)
                try audioSession.setActive(true)
                sessionActive = true
            }
            wantsPlayback = true
            player.play()
        } catch {
            stop()
            failed = true
        }
    }

    private func pause() {
        player.pause()
        wantsPlayback = false
        if sessionActive {
            try? audioSession.setActive(false, options: .notifyOthersOnDeactivation)
            sessionActive = false
        }
    }

    private func failIfCurrent(_ item: AVPlayerItem?) {
        guard let item, player.currentItem === item else { return }
        stop()
        failed = true
    }
}

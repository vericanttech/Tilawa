import AVFoundation
import Combine
import UIKit

/// Streams the selected range, with the next two ayahs queued ahead of playback.
@MainActor
final class RecitationPlayer: ObservableObject {
    static let shared = RecitationPlayer()
    static let reciter = "Mishary Rashid Alafasy"

    @Published private(set) var current: Mushaf.Ref?
    @Published private(set) var wantsPlayback = false
    @Published private(set) var failed = false

    private let player = AVQueuePlayer()
    private let audioSession = AVAudioSession.sharedInstance()
    private var remaining: ArraySlice<Mushaf.Ref> = []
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
        if current == ref {
            toggle()
        } else {
            selectSequence([ref])
        }
    }

    func toggleSequence(_ refs: [Mushaf.Ref], startingAt index: Int = 0) {
        if let current, refs.contains(current) {
            toggle()
        } else {
            selectSequence(refs, startingAt: index)
        }
    }

    func selectSequence(_ refs: [Mushaf.Ref], startingAt index: Int = 0, autoplay: Bool = true) {
        guard refs.indices.contains(index) else { return }
        stop()
        remaining = refs[index...]
        fillQueue()
        updateCurrentItem()
        if autoplay { play() }
    }

    func stop() {
        pause()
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
        let folder = URL(string: "https://verses.quran.foundation/Alafasy/mp3/")!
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

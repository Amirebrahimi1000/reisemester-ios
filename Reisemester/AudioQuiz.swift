import SwiftUI
import AVFoundation
import UIKit

// MARK: - Sequencing (pure, tested), see docs/feature-spec.md §2

/// The audio quiz as a state machine. The view model only carries out the returned
/// steps and reports back when one is finished, tagged with the generation it was
/// started in. Every start/pause/next/repeat bumps the generation, so callbacks and
/// timers from an older generation are ignored.
nonisolated struct AudioQuizSequencer {
    enum Phase: Equatable { case idle, question, options, thinking, answer, gap, finished }
    enum Step: Equatable { case speak(String), wait(Int), none }
    struct Command: Equatable { let generation: Int; let step: Step }

    static let questionsPerRound = 10
    static let thinkSeconds = 8
    static let gapSeconds = 2

    private(set) var questions: [QuizQuestion]
    private(set) var index = 0
    private(set) var phase: Phase = .idle
    private(set) var generation = 0
    private(set) var isRunning = false

    init(questions: [QuizQuestion]) { self.questions = questions }

    /// Route-filtered quiz questions, shuffled, at most 10 (no duplicates).
    static func pickQuestions<R: RandomNumberGenerator>(from categories: [QuizCategory], using rng: inout R) -> [QuizQuestion] {
        var seen = Set<String>()
        let all = categories.flatMap(\.questions).filter { seen.insert($0.id).inserted }
        return Array(all.shuffled(using: &rng).prefix(questionsPerRound))
    }
    static func pickQuestions(from categories: [QuizCategory]) -> [QuizQuestion] {
        var rng = SystemRandomNumberGenerator()
        return pickQuestions(from: categories, using: &rng)
    }

    var current: QuizQuestion? { questions.indices.contains(index) ? questions[index] : nil }
    var isPaused: Bool { !isRunning && phase != .idle && phase != .finished }

    // Controls

    mutating func start() -> Command {
        index = 0
        return begin(questions.isEmpty ? .finished : .question)
    }
    mutating func pause() {
        generation += 1
        isRunning = false
    }
    /// Resumes by redoing the current part from its beginning.
    mutating func resume() -> Command { begin(phase == .idle ? .question : phase) }
    mutating func next() -> Command {
        if phase == .finished { return Command(generation: generation, step: .none) }
        index += 1
        return begin(index < questions.count ? .question : .finished)
    }
    mutating func repeatQuestion() -> Command {
        if current == nil { return Command(generation: generation, step: .none) }
        return begin(.question)
    }

    /// The step that was started in `generation` is done. Returns the next step,
    /// or nil if the callback is stale (an older generation, or paused).
    mutating func stepFinished(generation g: Int) -> Command? {
        guard g == generation, isRunning else { return nil }
        switch phase {
        case .idle: return nil
        case .question: phase = .options
        case .options: phase = .thinking
        case .thinking: phase = .answer
        case .answer: phase = .gap
        case .gap:
            index += 1
            phase = index < questions.count ? .question : .finished
        case .finished:
            isRunning = false
            return Command(generation: generation, step: .none)
        }
        return Command(generation: generation, step: step(for: phase))
    }

    private mutating func begin(_ p: Phase) -> Command {
        generation += 1
        isRunning = true
        phase = p
        return Command(generation: generation, step: step(for: p))
    }

    static func letter(_ i: Int) -> String { String(UnicodeScalar(UInt8(65 + i))) }

    func step(for p: Phase) -> Step {
        switch p {
        case .idle: return .none
        case .finished: return .speak(t("Det var siste spørsmål. Godt jobbet!", "That was the last question. Well done!"))
        case .thinking: return .wait(Self.thinkSeconds)
        case .gap: return .wait(Self.gapSeconds)
        case .question, .options, .answer:
            guard let q = current else { return .none }
            switch p {
            case .question: return .speak("\(t("Spørsmål", "Question")) \(index + 1). \(q.q)")
            case .options: return .speak(q.options.enumerated().map { "\(Self.letter($0.offset)): \($0.element)." }.joined(separator: " "))
            default:
                let answer = q.options.indices.contains(q.answer) ? q.options[q.answer] : ""
                return .speak("\(t("Svaret er", "The answer is")) \(Self.letter(q.answer)): \(answer). \(q.fact)")
            }
        }
    }
}

// MARK: - Speech and timers

@Observable
final class AudioQuizPlayer: NSObject, AVSpeechSynthesizerDelegate {
    private(set) var seq = AudioQuizSequencer(questions: [])
    private(set) var countdown = 0
    private(set) var voiceMissing = false

    /// Its own synthesizer, separate from the greetings in Countries.
    @ObservationIgnored private let synth = AVSpeechSynthesizer()
    @ObservationIgnored private var currentUtterance: AVSpeechUtterance?
    @ObservationIgnored private var utteranceGeneration = 0
    @ObservationIgnored private var timer: Task<Void, Never>?

    override init() {
        super.init()
        synth.delegate = self
    }

    func newRound(_ questions: [QuizQuestion]) {
        silence()
        seq = AudioQuizSequencer(questions: questions)
    }

    func startOrPause() {
        if seq.isRunning { silence(); seq.pause() }
        else if seq.isPaused { run(seq.resume()) }
        else { activateAudio(); run(seq.start()) }
    }
    func next() { silence(); activateAudio(); run(seq.next()) }
    func repeatQuestion() { silence(); activateAudio(); run(seq.repeatQuestion()) }

    /// Stops everything (leaving the screen).
    func stop() {
        silence()
        seq.pause()
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    private func silence() {
        timer?.cancel(); timer = nil
        currentUtterance = nil
        countdown = 0
        if synth.isSpeaking || synth.isPaused { synth.stopSpeaking(at: .immediate) }
    }

    private func activateAudio() {
        let s = AVAudioSession.sharedInstance()
        try? s.setCategory(.playback, mode: .spokenAudio, options: [.duckOthers])
        try? s.setActive(true)
    }

    private func run(_ cmd: AudioQuizSequencer.Command?) {
        guard let cmd else { return }
        switch cmd.step {
        case .none: break
        case .speak(let text): speak(text, generation: cmd.generation)
        case .wait(let seconds): wait(seconds, generation: cmd.generation)
        }
    }

    private func speak(_ text: String, generation: Int) {
        let u = AVSpeechUtterance(string: text)
        let voice = AVSpeechSynthesisVoice(language: Lang.isEnglish ? "en-GB" : "nb-NO")
        voiceMissing = voice == nil
        u.voice = voice ?? AVSpeechSynthesisVoice(language: AVSpeechSynthesisVoice.currentLanguageCode())
        u.rate = AVSpeechUtteranceDefaultSpeechRate * 0.9
        currentUtterance = u
        utteranceGeneration = generation
        synth.speak(u)
    }

    private func wait(_ seconds: Int, generation: Int) {
        countdown = seconds
        timer = Task { [weak self] in
            for remaining in stride(from: seconds - 1, through: 0, by: -1) {
                try? await Task.sleep(for: .seconds(1))
                guard let self, !Task.isCancelled, self.seq.generation == generation else { return }
                self.countdown = remaining
            }
            guard let self, !Task.isCancelled else { return }
            self.run(self.seq.stepFinished(generation: generation))
        }
    }

    private func utteranceFinished(_ id: ObjectIdentifier) {
        guard let u = currentUtterance, ObjectIdentifier(u) == id else { return }
        currentUtterance = nil
        run(seq.stepFinished(generation: utteranceGeneration))
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        let id = ObjectIdentifier(utterance)
        Task { @MainActor in self.utteranceFinished(id) }
    }
}

// MARK: - Screen

struct AudioQuizView: View {
    @Environment(GameStore.self) private var store
    @State private var player = AudioQuizPlayer()
    @State private var showText = false
    @State private var prepared = false
    @State private var idleTimerBefore = false

    private static let navy = Color(red: 0.06, green: 0.13, blue: 0.24)

    var body: some View {
        let seq = player.seq
        VStack(spacing: 20) {
            Text(t("Lydquizen gir ingen stjerner – bare moro!", "The audio quiz gives no stars – just for fun!"))
                .font(.subheadline).foregroundStyle(.white.opacity(0.7)).multilineTextAlignment(.center)
            if player.voiceMissing {
                Text(t("Fant ikke stemmen for valgt språk, så standardstemmen brukes. Du kan laste ned stemmer under Innstillinger › Tilgjengelighet › Opplest innhold.", "The voice for the chosen language wasn't found, so the default voice is used. You can download voices in Settings › Accessibility › Spoken Content."))
                    .font(.caption).foregroundStyle(.white.opacity(0.6)).multilineTextAlignment(.center)
            }
            Toggle(t("Vis teksten", "Show the text"), isOn: $showText).tint(Theme.sign)
            Spacer(minLength: 0)
            if seq.questions.isEmpty && prepared {
                Text(t("Ingen quizspørsmål for denne turen ennå.", "No quiz questions for this trip yet.")).font(.title3.weight(.bold))
            } else if seq.phase == .finished {
                Text("🎉").font(.system(size: 70))
                Text(t("Det var siste spørsmål. Godt jobbet!", "That was the last question. Well done!"))
                    .font(.title2.weight(.heavy)).multilineTextAlignment(.center)
                Button(t("Ny runde", "New round")) { newRound(); player.startOrPause() }
                    .buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.alpineDeep))
            } else {
                Text(t("Spørsmål \(min(seq.index + 1, max(seq.questions.count, 1))) av \(seq.questions.count)", "Question \(min(seq.index + 1, max(seq.questions.count, 1))) of \(seq.questions.count)"))
                    .font(.title2.weight(.heavy))
                Text(seq.phase == .thinking ? "\(player.countdown)" : " ")
                    .font(.system(size: 80, weight: .heavy, design: .rounded)).monospacedDigit()
                    .contentTransition(.numericText()).animation(.snappy, value: player.countdown)
                if showText, let q = seq.current, seq.phase != .idle {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(q.q).font(.headline).fixedSize(horizontal: false, vertical: true)
                        ForEach(Array(q.options.enumerated()), id: \.offset) { i, o in
                            Text("\(AudioQuizSequencer.letter(i)): \(o)").font(.subheadline)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading).padding(14)
                    .background(.white.opacity(0.1), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                }
            }
            Spacer(minLength: 0)
            if !seq.questions.isEmpty && seq.phase != .finished {
                Button { player.startOrPause() } label: {
                    Label(seq.isRunning ? t("Pause", "Pause") : seq.isPaused ? t("Fortsett", "Resume") : t("Start", "Start"),
                          systemImage: seq.isRunning ? "pause.fill" : "play.fill")
                        .font(.title.weight(.heavy)).frame(maxWidth: .infinity).padding(.vertical, 22)
                }
                .buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.alpineDeep))
                HStack(spacing: 12) {
                    Button(t("Gjenta", "Repeat"), systemImage: "arrow.counterclockwise") { player.repeatQuestion() }
                        .buttonStyle(SignButtonStyle()).disabled(seq.phase == .idle)
                    Button(t("Neste", "Next"), systemImage: "forward.fill") { player.next() }
                        .buttonStyle(SignButtonStyle()).disabled(seq.phase == .idle)
                }
            }
        }
        .foregroundStyle(.white)
        .padding(20)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Self.navy.ignoresSafeArea())
        .navigationTitle(t("Lydquiz", "Audio quiz"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbarColorScheme(.dark, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .onAppear {
            idleTimerBefore = UIApplication.shared.isIdleTimerDisabled
            if !prepared { prepared = true; newRound() }
        }
        .onChange(of: seq.isRunning) { _, running in
            UIApplication.shared.isIdleTimerDisabled = running || idleTimerBefore
        }
        .onDisappear {
            player.stop()
            UIApplication.shared.isIdleTimerDisabled = idleTimerBefore
        }
    }

    private func newRound() {
        player.newRound(AudioQuizSequencer.pickQuestions(from: store.quizCategories))
    }
}

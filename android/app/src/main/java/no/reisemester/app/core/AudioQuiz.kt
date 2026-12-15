package no.reisemester.app.core

import kotlin.random.Random

/*
 * Audio quiz (docs/feature-spec.md §2): questions are read aloud, nobody needs to look
 * at the screen. Pure Kotlin (no android.*): the speech engine and timers are behind
 * [AudioQuizDriver], so the sequencing runs in JVM tests.
 *
 * Threading: every method must be called on one thread (the main thread). The Android
 * driver posts TTS callbacks (which arrive on a binder thread) to the main thread first.
 *
 * Races: every start/pause/next/repeat bumps [AudioQuizMachine.generation]. Utterance ids
 * and scheduled timers carry the generation they were made in, and anything from an older
 * generation is ignored, so a late "done" callback or timer can never skip a step.
 */

/** Questions for one round: the route-filtered quiz questions, shuffled, [count] of them. */
fun audioQuizQuestions(categories: List<QuizCategory>, random: Random = Random.Default, count: Int = AudioQuizMachine.ROUND_SIZE): List<QuizQuestion> =
    categories.flatMap { it.questions }
        .filter { q -> q.options.size >= 2 && q.answer in q.options.indices }
        .distinctBy { it.id }
        .shuffled(random)
        .take(count)

interface AudioQuizDriver {
    fun speak(text: String, utteranceId: String)
    fun stopSpeaking()
    /** Runs [action] on the main thread after [delayMs]. */
    fun schedule(delayMs: Long, action: () -> Unit)
}

class AudioQuizMachine(questions: List<QuizQuestion>, private val driver: AudioQuizDriver) {
    enum class Phase { QUESTION, OPTIONS, THINKING, ANSWER, PAUSE, FINISHED }

    companion object {
        const val ROUND_SIZE = 10
        const val THINK_SECONDS = 8
        const val PAUSE_MS = 2_000L
        private const val TICK_MS = 1_000L
        private const val ID_PREFIX = "rmq"

        fun letter(i: Int): Char = 'A' + i
        fun questionText(n: Int, q: QuizQuestion) = "${t("Spørsmål", "Question")} $n. ${q.q}"
        fun optionsText(q: QuizQuestion) = q.options.mapIndexed { i, o -> "${letter(i)}: $o." }.joinToString(" ")
        fun answerText(q: QuizQuestion) =
            "${t("Svaret er", "The answer is")} ${letter(q.answer)}: ${q.options[q.answer]}. ${q.fact}"
        val endText: String get() = t("Det var siste spørsmål. Godt jobbet!", "That was the last question. Well done!")
    }

    var questions: List<QuizQuestion> = questions
        private set
    var index = 0
        private set
    var phase = if (questions.isEmpty()) Phase.FINISHED else Phase.QUESTION
        private set
    var running = false
        private set
    /** Seconds left of the thinking time (shown on screen). */
    var countdown = THINK_SECONDS
        private set
    var generation = 0
        private set
    private var disposed = false

    /** Called after every state change (the UI copies the state into Compose state). */
    var onChange: () -> Unit = {}

    val current: QuizQuestion? get() = questions.getOrNull(index)
    val total: Int get() = questions.size

    /** Starts, or resumes where it was paused. */
    fun start() {
        if (disposed || running || phase == Phase.FINISHED) return
        generation++
        running = true
        runPhase()
    }

    fun pause() {
        if (disposed || !running) return
        generation++
        running = false
        driver.stopSpeaking()
        onChange()
    }

    /** Skips to the next question (keeps playing if it was playing). */
    fun next() {
        if (disposed || phase == Phase.FINISHED) return
        generation++
        driver.stopSpeaking()
        advance()
    }

    /** Reads the current question again from the start, and plays. */
    fun repeat() {
        if (disposed || phase == Phase.FINISHED) return
        generation++
        driver.stopSpeaking()
        phase = Phase.QUESTION
        countdown = THINK_SECONDS
        running = true
        runPhase()
    }

    /** A fresh round with new questions, started at once. */
    fun newRound(newQuestions: List<QuizQuestion>) {
        if (disposed) return
        generation++
        driver.stopSpeaking()
        questions = newQuestions
        index = 0
        countdown = THINK_SECONDS
        phase = if (newQuestions.isEmpty()) Phase.FINISHED else Phase.QUESTION
        running = phase != Phase.FINISHED
        if (running) runPhase() else onChange()
    }

    /** Stops everything for good (screen left). Later callbacks are ignored. */
    fun dispose() {
        if (disposed) return
        generation++
        disposed = true
        running = false
        driver.stopSpeaking()
    }

    /** From the speech engine (already on the main thread): an utterance finished (or failed). */
    fun onUtteranceDone(utteranceId: String) {
        val parts = utteranceId.split(':')
        if (parts.size != 3 || parts[0] != ID_PREFIX) return
        val gen = parts[1].toIntOrNull() ?: return
        if (disposed || gen != generation) return
        val donePhase = runCatching { Phase.valueOf(parts[2]) }.getOrNull() ?: return
        if (donePhase != phase) return
        when (phase) {
            Phase.QUESTION -> { phase = Phase.OPTIONS; if (running) runPhase() }
            Phase.OPTIONS -> { phase = Phase.THINKING; countdown = THINK_SECONDS; if (running) runPhase() }
            Phase.ANSWER -> { phase = Phase.PAUSE; if (running) runPhase() }
            Phase.FINISHED -> { running = false; onChange() }
            Phase.THINKING, Phase.PAUSE -> Unit
        }
    }

    private fun id(p: Phase) = "$ID_PREFIX:$generation:${p.name}"

    /** Schedules [action] for the current generation only. */
    private fun later(delayMs: Long, action: () -> Unit) {
        val gen = generation
        driver.schedule(delayMs) { if (!disposed && running && gen == generation) action() }
    }

    private fun advance() {
        countdown = THINK_SECONDS
        if (index + 1 >= questions.size) {
            phase = Phase.FINISHED
            if (running) driver.speak(endText, id(Phase.FINISHED))
            onChange()
            return
        }
        index++
        phase = Phase.QUESTION
        if (running) runPhase() else onChange()
    }

    private fun runPhase() {
        val q = current
        if (q == null) { phase = Phase.FINISHED; running = false; onChange(); return }
        when (phase) {
            Phase.QUESTION -> driver.speak(questionText(index + 1, q), id(Phase.QUESTION))
            Phase.OPTIONS -> driver.speak(optionsText(q), id(Phase.OPTIONS))
            Phase.THINKING -> tick()
            Phase.ANSWER -> driver.speak(answerText(q), id(Phase.ANSWER))
            Phase.PAUSE -> later(PAUSE_MS) { advance() }
            Phase.FINISHED -> driver.speak(endText, id(Phase.FINISHED))
        }
        onChange()
    }

    private fun tick() {
        if (countdown <= 0) {
            phase = Phase.ANSWER
            runPhase()
            return
        }
        later(TICK_MS) {
            countdown--
            if (countdown <= 0) { phase = Phase.ANSWER; runPhase() } else { onChange(); tick() }
        }
    }
}

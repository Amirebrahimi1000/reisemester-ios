package no.reisemester.app.screens

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import no.reisemester.app.core.AudioQuizDriver
import no.reisemester.app.core.AudioQuizMachine
import no.reisemester.app.core.AudioQuizMachine.Phase
import no.reisemester.app.core.Lang
import no.reisemester.app.core.QuizQuestion
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalPageVisible
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Page

private val quizNavy = Color(0xFF0F2138)
private val quizNavyLight = Color(0xFF1C3657)
private val quizYellow = Color(0xFFF2B705)

/**
 * The quiz's own text-to-speech instance (not the one used for greetings in Countries).
 * All callbacks are posted to the main thread before they reach the state machine.
 */
private class AudioQuizTts(
    context: Context,
    private val onInit: (ok: Boolean, voiceFound: Boolean) -> Unit,
    private val onDone: (String) -> Unit,
) : AudioQuizDriver {
    private val main = Handler(Looper.getMainLooper())
    private var released = false
    private var ready = false
    // The init listener may run before the constructor returns, so it only posts.
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status -> main.post { initDone(status) } }

    private fun initDone(status: Int) {
        if (released) return
        if (status != TextToSpeech.SUCCESS) { onInit(false, false); return }
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finished(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finished(utteranceId)
            override fun onError(utteranceId: String?, errorCode: Int) = finished(utteranceId)
        })
        val locale = if (Lang.isEnglish) java.util.Locale.UK else java.util.Locale.forLanguageTag("nb-NO")
        val result = tts.setLanguage(locale)
        tts.setSpeechRate(0.9f)
        ready = true
        onInit(true, result >= TextToSpeech.LANG_AVAILABLE)
    }

    /** Called on a TTS binder thread: hop to the main thread before touching any state. */
    private fun finished(utteranceId: String?) {
        val id = utteranceId ?: return
        main.post { if (!released) onDone(id) }
    }

    override fun speak(text: String, utteranceId: String) {
        if (released || !ready) return
        val r = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        // If the engine refuses, carry on rather than hang (the machine ignores it if stale).
        if (r == TextToSpeech.ERROR) finished(utteranceId)
    }

    override fun stopSpeaking() { if (!released && ready) tts.stop() }

    override fun schedule(delayMs: Long, action: () -> Unit) {
        if (!released) main.postDelayed({ if (!released) action() }, delayMs)
    }

    fun release() {
        if (released) return
        released = true
        main.removeCallbacksAndMessages(null)
        runCatching { tts.stop() }
        runCatching { tts.shutdown() }
    }
}

/** Holds the machine and the speech engine for one screen, and mirrors the machine into Compose state. */
private class AudioQuizController(context: Context, questions: List<QuizQuestion>) {
    var ready by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var voiceMissing by mutableStateOf(false)
    var index by mutableIntStateOf(0)
    var total by mutableIntStateOf(0)
    var phase by mutableStateOf(Phase.QUESTION)
    var running by mutableStateOf(false)
    var countdown by mutableIntStateOf(AudioQuizMachine.THINK_SECONDS)
    var question by mutableStateOf<QuizQuestion?>(null)

    private lateinit var machineRef: AudioQuizMachine
    private val tts = AudioQuizTts(
        context,
        onInit = { ok, voice -> ready = ok; failed = !ok; voiceMissing = ok && !voice },
        onDone = { id -> machineRef.onUtteranceDone(id) },
    )
    val machine: AudioQuizMachine get() = machineRef

    init {
        machineRef = AudioQuizMachine(questions, tts)
        machineRef.onChange = ::sync
        sync()
    }

    private fun sync() {
        val m = machineRef
        index = m.index; total = m.total; phase = m.phase; running = m.running
        countdown = m.countdown; question = m.current
    }

    fun release() { machineRef.dispose(); tts.release() }
}

@Composable
fun AudioQuizScreen() {
    val store = LocalStore.current
    val context = LocalContext.current
    val view = LocalView.current
    val visible = LocalPageVisible.current
    val c = remember { AudioQuizController(context, store.audioQuizRound()) }
    var showText by remember { mutableStateOf(false) }

    DisposableEffect(c) { onDispose { c.release() } }
    // Stop talking when the screen is hidden (another tab or page) or the app goes to the background.
    LaunchedEffect(visible) { if (!visible) c.machine.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { c.machine.pause() }
    DisposableEffect(c.running) {
        view.keepScreenOn = c.running
        onDispose { view.keepScreenOn = false }
    }

    Page(t("Lydquiz", "Audio quiz")) {
        Column(
            Modifier.fillMaxSize().background(quizNavy).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (c.total == 0) {
                Text(
                    t("Ingen quizspørsmål for denne turen ennå.", "No quiz questions for this trip yet."),
                    color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center,
                )
                return@Column
            }
            val finished = c.phase == Phase.FINISHED
            Text(
                if (finished) t("Det var siste spørsmål. Godt jobbet!", "That was the last question. Well done!")
                else t("Spørsmål ${c.index + 1} av ${c.total}", "Question ${c.index + 1} of ${c.total}"),
                color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
            )
            Box(
                Modifier.size(150.dp).clip(CircleShape).background(quizNavyLight).border(4.dp, quizYellow, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val label = when {
                    finished -> "🏁"
                    c.phase == Phase.THINKING -> "${c.countdown}"
                    c.running -> "🔊"
                    else -> "🎧"
                }
                Text(label, color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Black)
            }

            if (finished) {
                AudioQuizButton(t("Ny runde", "New round"), big = true) { c.machine.newRound(store.audioQuizRound()) }
            } else {
                AudioQuizButton(
                    if (c.running) t("Pause", "Pause") else if (c.machine.generation > 0) t("Fortsett", "Resume") else t("Start", "Start"),
                    big = true, enabled = c.ready,
                ) { if (c.running) c.machine.pause() else c.machine.start() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) { AudioQuizButton(t("Gjenta", "Repeat"), enabled = c.ready) { c.machine.repeat() } }
                    Box(Modifier.weight(1f)) { AudioQuizButton(t("Neste", "Next"), enabled = c.ready) { c.machine.next() } }
                }
            }

            if (c.failed) {
                Text(t("Fant ingen talestemme på telefonen.", "No text-to-speech voice was found on this phone."),
                    color = quizYellow, fontSize = 14.sp, textAlign = TextAlign.Center)
            } else if (c.voiceMissing) {
                Text(t("Stemmen for valgt språk mangler – bruker standardstemmen.", "The voice for the chosen language is missing – using the default voice."),
                    color = quizYellow, fontSize = 14.sp, textAlign = TextAlign.Center)
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t("Vis teksten", "Show the text"), color = Color.White, fontSize = 17.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = showText, onCheckedChange = { showText = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = quizYellow, checkedThumbColor = quizNavy),
                )
            }
            val q = c.question
            if (showText && q != null && !finished) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(quizNavyLight).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(q.q, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    q.options.forEachIndexed { i, o ->
                        Text("${AudioQuizMachine.letter(i)}: $o", color = Color.White.copy(alpha = 0.9f), fontSize = 16.sp)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                t("Lydquizen gir ingen stjerner – bare moro!", "The audio quiz gives no stars – just for fun!"),
                color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AudioQuizButton(text: String, big: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (big) quizYellow else quizNavyLight, shape)
            .border(2.dp, if (big) quizYellow else Color.White.copy(alpha = 0.4f), shape)
            .gameClickable(enabled = enabled, onClick = onClick)
            .padding(vertical = if (big) 24.dp else 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, fontSize = if (big) 26.sp else 18.sp, fontWeight = FontWeight.ExtraBold,
            color = (if (big) quizNavy else Color.White).copy(alpha = if (enabled) 1f else 0.5f),
        )
    }
}

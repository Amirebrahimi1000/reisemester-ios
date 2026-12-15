package no.reisemester.app.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import no.reisemester.app.core.Country
import no.reisemester.app.core.Lang
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.SignButton
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign
import kotlin.random.Random

// MARK: - Shared text field

@Composable
private fun GameTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .background(Theme.canvas, shape)
            .border(2.dp, Theme.outline, shape)
            .padding(14.dp),
        singleLine = true,
        textStyle = TextStyle(color = Theme.ink, fontSize = 17.sp),
        cursorBrush = SolidColor(Theme.ink),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, color = Theme.muted, fontSize = 17.sp)
                inner()
            }
        },
    )
}

@Composable
private fun GameBanner(text: String) {
    Text(
        text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
            .background(Theme.sign.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(12.dp),
    )
}

// MARK: - Memory

private val memoryDeck = listOf(
    "🚗", "🏔️", "⛴️", "🧀", "🍕", "🥖", "🍫", "🐄", "🌬️", "🏰", "🚩", "🍦",
    "🌲", "🍇", "🛵", "🅿️", "⛽", "🗺️", "🚦", "🏖️", "🥨", "🧭", "☀️", "🌈",
)

private enum class MemoryLevel(val raw: String, val pairs: Int, val cols: Int) {
    LETT("lett", 6, 3),
    VANSKELIG("vanskelig", 8, 4);

    val label: String get() = if (this == LETT) t("Lett", "Easy") else t("Vanskelig", "Hard")
}

@Composable
fun MemoryGameScreen() {
    val store = LocalStore.current
    val scope = rememberCoroutineScope()
    var players by remember { mutableStateOf<Int?>(null) }
    var level by remember { mutableStateOf<MemoryLevel?>(null) }
    var cards by remember { mutableStateOf<List<String>>(emptyList()) }
    var flipped by remember { mutableStateOf<List<Int>>(emptyList()) }
    var matched by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var moves by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var current by remember { mutableIntStateOf(1) }
    var a by remember { mutableIntStateOf(0) }
    var b by remember { mutableIntStateOf(0) }
    val flipBack: MutableState<Job?> = remember { mutableStateOf(null) }

    val won = cards.isNotEmpty() && matched.size == cards.size

    fun start(l: MemoryLevel) {
        // A pending flip-back from the previous board must not touch the new one.
        flipBack.value?.cancel()
        level = l
        val chosen = memoryDeck.shuffled().take(l.pairs)
        cards = (chosen + chosen).shuffled()
        flipped = emptyList(); matched = emptySet(); moves = 0; busy = false; current = 1; a = 0; b = 0
    }

    fun tap(i: Int) {
        if (busy || i in flipped || i in matched || flipped.size >= 2) return
        flipped = flipped + i
        if (flipped.size != 2) return
        moves += 1
        val x = flipped[0]
        val y = flipped[1]
        if (cards[x] == cards[y]) {
            matched = matched + x + y
            flipped = emptyList()
            if (players == 2) { if (current == 1) a += 1 else b += 1 }
            // Same as .onChange(of: won) in the Swift: the board is cleared alone.
            if (matched.size == cards.size && players == 1) {
                level?.let { store.unlockAchievement("husk-${it.raw}") }
            }
        } else {
            busy = true
            flipBack.value = scope.launch {
                delay(900)
                flipped = emptyList(); busy = false
                if (players == 2) current = if (current == 1) 2 else 1
            }
        }
    }

    GameHapticOnChange(won) { if (won) GameHaptic.SUCCESS else null }

    GameScreenPage(t("Husk-spillet", "Memory game")) {
        val p = players
        val l = level
        if (p == null) {
            GameModePicker(
                "🧠", t("Husk-spillet", "Memory game"),
                t("Finn parene! Alene: klar hele brettet. To spillere: finner du et par, får du ett til. Flest par vinner.", "Find the pairs! Solo: clear the whole board. Two players: find a pair and you get another go. Most pairs wins."),
            ) { players = it }
        } else if (l == null) {
            GameBackChip(t("Antall spillere", "Number of players")) { players = null }
            Column(
                Modifier.fillMaxWidth().signCard().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("🧠", fontSize = 50.sp, lineHeight = 60.sp)
                Text(t("Velg vanskelighetsgrad", "Choose difficulty"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                MemoryLevel.entries.forEach { lv ->
                    val done = p == 1 && "husk-${lv.raw}" in store.progress.achievements
                    SignButton(t("${lv.label} (${lv.pairs} par)", "${lv.label} (${lv.pairs} pairs)") + (if (done) " ✅" else "")) { start(lv) }
                }
            }
        } else {
            GameBackChip(t("Nivåer", "Levels")) { level = null }
            Column(
                Modifier.fillMaxWidth().signCard().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (p == 1) t("Trekk: $moves", "Moves: $moves") else t("S1: $a – S2: $b", "P1: $a – P2: $b"),
                    fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink,
                )
                if (p == 2 && !won) {
                    Text(
                        t("Tur: Spiller $current", "Turn: Player $current") + (if (current == 1) " 🔵" else " 🔴"),
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.alpine,
                    )
                }
                if (won) {
                    GameBanner(if (p == 1) t("🎉 Du klarte det på $moves trekk!", "🎉 You did it in $moves moves!") else "${gameWinnerText(a, b)} $a–$b")
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    cards.indices.chunked(l.cols).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { i ->
                                key(i) {
                                    val show = i in flipped || i in matched
                                    val rot by animateFloatAsState(
                                        if (show) 0f else 180f,
                                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                                        label = "flip",
                                    )
                                    val shape = RoundedCornerShape(14.dp)
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .graphicsLayer { rotationY = rot; cameraDistance = 12f * density }
                                            .background(
                                                when {
                                                    i in matched -> Theme.good.copy(alpha = 0.3f)
                                                    show -> Theme.sign.copy(alpha = 0.4f)
                                                    else -> Theme.canvas
                                                },
                                                shape,
                                            )
                                            .border(2.dp, Theme.outline, shape)
                                            .gameClickable { tap(i) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(if (show) cards[i] else "❓", fontSize = 38.sp)
                                    }
                                }
                            }
                            repeat(l.cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                SignButton(if (won) t("🔁 Spill igjen", "🔁 Play again") else t("🔀 Stokk om på nytt", "🔀 Shuffle again")) { start(l) }
            }
        }
    }
}

// MARK: - Reaction

private enum class ReactionPhase { READY, WAITING, GO, DONE }

@Composable
fun ReactionGameScreen() {
    val store = LocalStore.current
    val scope = rememberCoroutineScope()
    var players by remember { mutableStateOf<Int?>(null) }
    var phase by remember { mutableStateOf(ReactionPhase.READY) }
    var result by remember { mutableStateOf("") }
    var best by remember { mutableStateOf<Int?>(null) }
    var goTime by remember { mutableLongStateOf(0L) }
    val timer: MutableState<Job?> = remember { mutableStateOf(null) }

    // .onDisappear { timer?.cancel() } (the coroutine scope is cancelled too when the page leaves).
    DisposableEffect(Unit) { onDispose { timer.value?.cancel() } }

    val zoneColor = when (phase) {
        ReactionPhase.GO -> Theme.good
        ReactionPhase.WAITING -> Theme.bad
        else -> Theme.alpineDeep
    }
    val label = when (phase) {
        ReactionPhase.READY -> t("Trykk «Start»", "Tap “Start”")
        ReactionPhase.WAITING -> t("Vent … 🚦", "Wait … 🚦")
        ReactionPhase.GO -> t("TRYKK NÅ! ⚡", "TAP NOW! ⚡")
        ReactionPhase.DONE -> result
    }
    val zoneEnabled = phase == ReactionPhase.WAITING || phase == ReactionPhase.GO

    fun arm() {
        result = ""; phase = ReactionPhase.WAITING
        timer.value?.cancel()
        timer.value = scope.launch {
            delay(Random.nextLong(1500L, 5001L))
            goTime = System.nanoTime(); phase = ReactionPhase.GO
        }
    }

    fun tap(p: Int) {
        if (phase == ReactionPhase.WAITING) {
            timer.value?.cancel(); phase = ReactionPhase.DONE
            result = if (players == 2) t("For tidlig! 🏆 Spiller ${if (p == 1) 2 else 1} vinner!", "Too early! 🏆 Player ${if (p == 1) 2 else 1} wins!") else t("For tidlig! Vent på grønt. 🚦", "Too early! Wait for green. 🚦")
        } else if (phase == ReactionPhase.GO) {
            if (players == 1) {
                val ms = ((System.nanoTime() - goTime) / 1_000_000L).toInt()
                result = "$ms ms ⚡"
                best = minOf(best ?: ms, ms)
                store.unlockAchievement("reaksjon")
            } else {
                result = t("🏆 Spiller $p vant!", "🏆 Player $p wins!")
            }
            phase = ReactionPhase.DONE
        }
    }

    GameHapticOnChange(phase) { GameHaptic.IMPACT }

    val shape = RoundedCornerShape(Theme.radius)

    GameScreenPage(t("Reaksjonstest", "Reaction test")) {
        val p = players
        if (p == null) {
            GameModePicker(
                "⚡", t("Reaksjonstest", "Reaction test"),
                t("Trykk så fort du kan når skjermen blir grønn – men ikke for tidlig! To spillere: hvem er raskest?", "Tap as fast as you can when the screen turns green – but not too early! Two players: who is fastest?"),
            ) { players = it }
        } else {
            GameBackChip(t("Antall spillere", "Number of players")) { timer.value?.cancel(); phase = ReactionPhase.READY; players = null }
            if (p == 1) {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 300.dp)
                            .clip(shape)
                            .background(zoneColor, shape)
                            .border(2.dp, Theme.outline, shape)
                            .gameClickable(enabled = zoneEnabled) { tap(1) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                            textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp),
                        )
                    }
                    best?.let { Text(t("Beste tid: $it ms", "Best time: $it ms"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink) }
                    if (phase == ReactionPhase.READY || phase == ReactionPhase.DONE) {
                        SignButton(if (phase == ReactionPhase.DONE) t("🔁 En gang til", "🔁 One more time") else "Start") { arm() }
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 1).forEach { who ->
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .then(if (who == 2) Modifier.rotate(180f) else Modifier)
                                    .heightIn(min = 150.dp)
                                    .clip(shape)
                                    .background(zoneColor, shape)
                                    .border(2.dp, Theme.outline, shape)
                                    .gameClickable(enabled = zoneEnabled) { tap(who) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(t("Spiller $who 👆", "Player $who 👆"), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                            }
                        }
                    }
                    Text(
                        if (phase == ReactionPhase.DONE) result else label,
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink,
                        textAlign = TextAlign.Center, modifier = Modifier.heightIn(min = 28.dp),
                    )
                    if (phase == ReactionPhase.READY || phase == ReactionPhase.DONE) {
                        SignButton(if (phase == ReactionPhase.DONE) t("🔁 En gang til", "🔁 One more time") else t("Start duell", "Start duel")) { arm() }
                    }
                }
            }
        }
    }
}

// MARK: - Distance guess

private data class DistanceQ(val q: String, val answer: Double, val unit: String)

private val distancePool: List<DistanceQ> get() = listOf(
    DistanceQ(t("Hvor høyt er Alpenes høyeste fjell, Mont Blanc?", "How high is Mont Blanc, the highest mountain in the Alps?"), 4808.0, "m"),
    DistanceQ(t("Hvor høyt er Eiffeltårnet i Paris?", "How tall is the Eiffel Tower in Paris?"), 330.0, "m"),
    DistanceQ(t("Hvor lang er togtunnelen gjennom Gotthard i Sveits?", "How long is the Gotthard train tunnel in Switzerland?"), 57.0, "km"),
    DistanceQ(t("Hvor mange øyer har Danmark omtrent?", "About how many islands does Denmark have?"), 400.0, t("stk", "islands")),
    DistanceQ(t("Hvor høyt er Danmarks høyeste punkt?", "How high is the highest point in Denmark?"), 171.0, "m"),
    DistanceQ(t("Hvor mange land er medlemmer i EU?", "How many countries are members of the EU?"), 27.0, t("stk", "countries")),
    DistanceQ(t("Hvor lang er Gardasjøen fra nord til sør?", "How long is Lake Garda from north to south?"), 52.0, "km"),
    DistanceQ(t("Hvor gammelt er Colosseum i Roma omtrent?", "About how old is the Colosseum in Rome?"), 1950.0, t("år", "years")),
    DistanceQ(t("Hvor høyt er Sveits sitt berømte fjell Matterhorn?", "How high is the Matterhorn, Switzerland's famous mountain?"), 4478.0, "m"),
    DistanceQ(t("Hvor mange innbyggere bor det i Luxembourg (hele landet)?", "How many people live in Luxembourg (the whole country)?"), 660000.0, t("stk", "people")),
    DistanceQ(t("Hvor gammelt er tårnet i Pisa omtrent?", "About how old is the Leaning Tower of Pisa?"), 850.0, t("år", "years")),
    DistanceQ(t("Hvor mange offisielle språk har Sveits?", "How many official languages does Switzerland have?"), 4.0, t("stk", "languages")),
    DistanceQ(t("Hvor lang er Norges lengste veitunnel (Lærdalstunnelen)?", "How long is Norway's longest road tunnel (the Lærdal Tunnel)?"), 24.0, "km"),
    DistanceQ(t("Hvor mange kilometer i timen er fartsgrensen på mange norske motorveier?", "What is the speed limit on many Norwegian motorways, in km per hour?"), 110.0, t("km/t", "km/h")),
    DistanceQ(t("Hvor dyp er Gardasjøen på det dypeste?", "How deep is Lake Garda at its deepest point?"), 346.0, "m"),
    DistanceQ(t("Hvor mange land i Europa bruker euro?", "How many countries in Europe use the euro?"), 20.0, t("stk", "countries")),
)

private fun distanceFmt(v: Double): String =
    NumberFormat.getNumberInstance(Lang.locale).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 2
    }.format(v)

// English uses "," as thousands separator (4,808); Norwegian uses "," as decimal comma.
private fun distanceNum(s: String): Double {
    val cleaned = s.replace(" ", "")
    return (if (Lang.isEnglish) cleaned.replace(",", "") else cleaned.replace(",", ".")).toDoubleOrNull() ?: 0.0
}

private fun distanceCloseness(g: Double, ans: Double): String {
    val off = abs(g - ans) / ans
    return when {
        off <= 0.1 -> t("Kjempenære! 🎯", "Super close! 🎯")
        off <= 0.3 -> t("Ganske nære! 👍", "Pretty close! 👍")
        off <= 0.6 -> t("Litt bom 😅", "A bit off 😅")
        else -> t("Langt unna 🙈", "Way off 🙈")
    }
}

@Composable
fun DistanceGameScreen() {
    val store = LocalStore.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    var players by remember { mutableStateOf<Int?>(null) }
    var list by remember { mutableStateOf<List<DistanceQ>>(emptyList()) }
    var idx by remember { mutableIntStateOf(0) }
    var g1 by remember { mutableStateOf("") }
    var g2 by remember { mutableStateOf("") }
    var secondTurn by remember { mutableStateOf(false) }
    var revealed by remember { mutableStateOf(false) }
    var a by remember { mutableIntStateOf(0) }
    var b by remember { mutableIntStateOf(0) }

    val last = idx == list.size - 1

    fun start(n: Int) {
        players = n; list = distancePool.shuffled().take(6); idx = 0; a = 0; b = 0
        g1 = ""; g2 = ""; secondTurn = false; revealed = false
    }
    fun revealOne() { revealed = true; focusManager.clearFocus(); store.unlockAchievement("avstand") }
    fun revealTwo(q: DistanceQ) {
        val d1 = abs(distanceNum(g1) - q.answer)
        val d2 = abs(distanceNum(g2) - q.answer)
        if (d1 < d2) a += 1 else if (d2 < d1) b += 1
        revealed = true; focusManager.clearFocus()
    }
    fun next() {
        if (last) { start(players ?: 1); return }
        idx += 1; g1 = ""; g2 = ""; secondTurn = false; revealed = false
    }
    fun result(q: DistanceQ): String {
        if (players == 1) return t("Du gjettet ${distanceFmt(distanceNum(g1))} – ${distanceCloseness(distanceNum(g1), q.answer)}", "You guessed ${distanceFmt(distanceNum(g1))} – ${distanceCloseness(distanceNum(g1), q.answer)}")
        val d1 = abs(distanceNum(g1) - q.answer)
        val d2 = abs(distanceNum(g2) - q.answer)
        val verdict = if (d1 < d2) t("🏆 Spiller 1 var nærmest!", "🏆 Player 1 was closest!") else if (d2 < d1) t("🏆 Spiller 2 var nærmest!", "🏆 Player 2 was closest!") else t("Like nære – uavgjort!", "Just as close – it's a tie!")
        return t("Spiller 1: ${distanceFmt(distanceNum(g1))} · Spiller 2: ${distanceFmt(distanceNum(g2))}", "Player 1: ${distanceFmt(distanceNum(g1))} · Player 2: ${distanceFmt(distanceNum(g2))}") + "\n$verdict"
    }

    // "Klar → spiller 2" moves the keyboard to player 2's field.
    LaunchedEffect(secondTurn) {
        if (secondTurn && !revealed) runCatching { focusRequester.requestFocus() }
    }

    val numberKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    GameScreenPage(t("Gjett avstanden", "Guess the distance")) {
        val p = players
        if (p == null) {
            GameModePicker(
                "📏", t("Gjett avstanden", "Guess the distance"),
                t("Gjett tallet! Alene ser du hvor nære du var. To spillere: den som er nærmest vinner runden.", "Guess the number! Solo: see how close you got. Two players: the closest one wins the round."),
            ) { start(it) }
        } else if (idx < list.size) {
            GameBackChip(t("Antall spillere", "Number of players")) { players = null }
            val q = list[idx]
            Column(
                Modifier.fillMaxWidth().signCard().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Spørsmål ${idx + 1}/${list.size}", "Question ${idx + 1}/${list.size}"), fontSize = 15.sp, color = Theme.muted)
                    Spacer(Modifier.weight(1f))
                    if (p == 2) Text(t("S1: $a – S2: $b", "P1: $a – P2: $b"), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Theme.muted)
                }
                Text(q.q, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Theme.ink, textAlign = TextAlign.Center)
                if (!revealed) {
                    if (p == 1) {
                        GameTextField(g1, { g1 = it }, t("Ditt tall (${q.unit})", "Your number (${q.unit})"), numberKeyboard, Modifier.focusRequester(focusRequester))
                        SignButton(t("Se svaret", "Show answer"), enabled = g1.isNotEmpty()) { revealOne() }
                    } else if (!secondTurn) {
                        Text(t("Spiller 1 gjetter (spiller 2 ser bort! 🙈)", "Player 1 guesses (player 2, look away! 🙈)"), fontSize = 15.sp, color = Theme.muted)
                        GameTextField(g1, { g1 = it }, t("Spiller 1 (${q.unit})", "Player 1 (${q.unit})"), numberKeyboard, Modifier.focusRequester(focusRequester))
                        SignButton(t("Klar → spiller 2", "Ready → player 2"), enabled = g1.isNotEmpty()) { secondTurn = true; g2 = "" }
                    } else {
                        Text(t("Spiller 2 gjetter nå! 👀", "Player 2, your turn to guess! 👀"), fontSize = 15.sp, color = Theme.muted)
                        GameTextField(g2, { g2 = it }, t("Spiller 2 (${q.unit})", "Player 2 (${q.unit})"), numberKeyboard, Modifier.focusRequester(focusRequester))
                        SignButton(t("Se svaret", "Show answer"), enabled = g2.isNotEmpty()) { revealTwo(q) }
                    }
                } else {
                    GameFactBox(
                        buildAnnotatedString {
                            append(t("Riktig svar: ", "Right answer: "))
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("${distanceFmt(q.answer)} ${q.unit}") }
                            append("\n")
                            append(result(q))
                        },
                    )
                    SignButton(if (last) t("🔁 Spill igjen", "🔁 Play again") else t("Neste →", "Next →")) { next() }
                }
            }
        }
    }
}

// MARK: - Anagram

private data class AnagramWord(val word: String, val hint: String)

private val anagramPool: List<AnagramWord> get() = if (Lang.isEnglish) anagramPoolEn else anagramPoolNo

private val anagramPoolEn = listOf(
    AnagramWord("PASSPORT", "You need it to cross borders"), AnagramWord("MOOSE", "King of the forest"),
    AnagramWord("PIZZA", "Italian dish with cheese and tomato"), AnagramWord("FERRY", "Carries the car across water"),
    AnagramWord("ALPS", "The highest mountains in central Europe"), AnagramWord("CHOCOLATE", "Switzerland is world-famous for this"),
    AnagramWord("TUNNEL", "A road through a mountain"), AnagramWord("WAFFLES", "Belgium is famous for these"),
    AnagramWord("GELATO", "Italian ice cream"), AnagramWord("AUTOBAHN", "German motorway with no speed limit in some places"),
    AnagramWord("COPENHAGEN", "The capital of Denmark"), AnagramWord("WINDMILL", "Makes power from the wind"),
    AnagramWord("BAGUETTE", "Long French bread"), AnagramWord("MATTERHORN", "Famous pointy mountain in Switzerland"),
    AnagramWord("CROISSANT", "Flaky French pastry"), AnagramWord("EIFFEL", "Famous iron tower in Paris"),
)

private val anagramPoolNo = listOf(
    AnagramWord("INNSJØ", "Mye ferskvann med land rundt"), AnagramWord("ELG", "Skogens konge"),
    AnagramWord("PIZZA", "Italiensk rett med ost og tomat"), AnagramWord("FERJE", "Frakter bilen over vann"),
    AnagramWord("ALPENE", "De høyeste fjellene midt i Europa"), AnagramWord("SJOKOLADE", "Sveits er verdenskjent for dette"),
    AnagramWord("TUNNEL", "Vei gjennom et fjell"), AnagramWord("VAFLER", "Belgia er kjent for disse"),
    AnagramWord("GELATO", "Italiensk is"), AnagramWord("AUTOBAHN", "Tysk motorvei uten fartsgrense enkelte steder"),
    AnagramWord("KØBENHAVN", "Danmarks hovedstad"), AnagramWord("VINDMØLLE", "Lager strøm av vind"),
    AnagramWord("BAGUETTE", "Langt fransk brød"), AnagramWord("MATTERHORN", "Berømt spisst fjell i Sveits"),
    AnagramWord("CROISSANT", "Flakete fransk bakverk"), AnagramWord("EIFFEL", "Berømt jerntårn i Paris"),
)

private fun anagramScramble(w: String): String {
    var letters = w.toList()
    for (i in 0 until 10) {
        letters = letters.shuffled()
        if (letters.joinToString("") != w) break
    }
    return letters.joinToString(" ")
}

@Composable
fun AnagramGameScreen() {
    val store = LocalStore.current
    val focusManager = LocalFocusManager.current
    var players by remember { mutableStateOf<Int?>(null) }
    var list by remember { mutableStateOf<List<AnagramWord>>(emptyList()) }
    var idx by remember { mutableIntStateOf(0) }
    var scrambled by remember { mutableStateOf("") }
    var guess by remember { mutableStateOf("") }
    var solved by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    var a by remember { mutableIntStateOf(0) }
    var b by remember { mutableIntStateOf(0) }

    val last = idx == list.size - 1
    val activePlayer = if (idx % 2 == 0) 1 else 2

    fun start(n: Int) {
        players = n; list = anagramPool.shuffled().take(6); idx = 0; a = 0; b = 0
        scrambled = anagramScramble(list[0].word); guess = ""; solved = false; shown = false
    }
    fun check(w: AnagramWord) {
        val g = guess.uppercase().filter { !it.isWhitespace() }
        if (g != w.word) return
        solved = true; focusManager.clearFocus()
        if (players == 2) { if (activePlayer == 1) a += 1 else b += 1 }
    }
    fun next() {
        if (last) {
            if (players == 1) store.unlockAchievement("anagram")
            start(players ?: 1); return
        }
        idx += 1; scrambled = anagramScramble(list[idx].word); guess = ""; solved = false; shown = false
    }

    GameHapticOnChange(solved) { if (solved) GameHaptic.SUCCESS else null }

    GameScreenPage(t("Vri på ordet", "Word scramble")) {
        val p = players
        if (p == null) {
            GameModePicker(
                "🔀", t("Vri på ordet", "Word scramble"),
                t("Bokstavene er stokket – hva blir ordet? Alene, eller to spillere som bytter på (flest riktige vinner).", "The letters are mixed up – what's the word? Solo, or two players taking turns (most right wins)."),
            ) { start(it) }
        } else if (idx < list.size) {
            GameBackChip(t("Antall spillere", "Number of players")) { players = null }
            val w = list[idx]
            Column(
                Modifier.fillMaxWidth().signCard().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Ord ${idx + 1}/${list.size}", "Word ${idx + 1}/${list.size}"), fontSize = 15.sp, color = Theme.muted)
                    Spacer(Modifier.weight(1f))
                    if (p == 2) Text(t("S1: $a – S2: $b", "P1: $a – P2: $b"), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Theme.muted)
                }
                if (p == 2) Text(t("Tur: Spiller $activePlayer", "Turn: Player $activePlayer"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.alpine)
                Text(
                    scrambled, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp,
                    color = Theme.ink, textAlign = TextAlign.Center, lineHeight = 42.sp,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                Text("💡 " + t("Hint", "Clue") + ": ${w.hint}", fontSize = 15.sp, color = Theme.muted, textAlign = TextAlign.Center)
                if (!solved && !shown) {
                    GameTextField(
                        guess, { guess = it }, t("Skriv ordet …", "Type the word …"),
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { check(w) }),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SignButton(t("Sjekk", "Check"), Modifier.weight(1f), enabled = guess.isNotBlank()) { check(w) }
                        SignButton(t("Vis svar", "Show answer"), Modifier.weight(1f), tint = Theme.sign, foreground = Theme.alpineDeep) {
                            shown = true; focusManager.clearFocus()
                        }
                    }
                } else {
                    GameFactBox(
                        buildAnnotatedString {
                            append(if (solved) t("✅ Riktig! ", "✅ Correct! ") else t("💡 Svaret var: ", "💡 The answer was: "))
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(w.word) }
                        },
                    )
                    if (p == 2 && last) Text(gameWinnerText(a, b), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                    SignButton(if (last) t("🔁 Nye ord", "🔁 New words") else t("Neste ord →", "Next word →")) { next() }
                }
            }
        }
    }
}

// MARK: - Word search

private const val WORD_SEARCH_SIZE = 10

private val wordSearchPool: List<String> get() = if (Lang.isEnglish) wordSearchPoolEn else wordSearchPoolNo

// English words: A–Z only, max 10 letters (grid size).
private val wordSearchPoolEn = listOf(
    "PIZZA", "ALPS", "FERRY", "MOUNTAIN", "MOOSE", "CHEESE", "TUNNEL", "WAFFLES",
    "ITALY", "NORWAY", "DENMARK", "GERMANY", "HOLIDAY", "CAMPER", "CHOCOLATE",
    "LAKE", "MOTORWAY", "SUMMER", "MAP", "PASSPORT", "BRIDGE", "GELATO",
    "FLAG", "BINGO", "CABIN", "PASTA", "WINDMILL", "BACKPACK",
    "PILLOW", "TRIP", "SPEED", "BORDER", "EURO", "SUITCASE",
)

private val wordSearchPoolNo = listOf(
    "PIZZA", "ALPENE", "FERJE", "FJELL", "ELG", "OST", "TUNNEL", "VAFLER",
    "SVEITS", "ITALIA", "NORGE", "DANMARK", "TYSKLAND", "FERIE", "BOBIL",
    "SJOKOLADE", "INNSJØ", "MOTORVEI", "SOMMER", "KART", "PASS", "BRO",
    "GELATO", "FLAGG", "BINGO", "KABIN", "PASTA", "VINDMØLLE",
    "SEKK", "PUTE", "REISE", "FART", "GRENSE", "KRONER",
)

private data class WordSearchPos(val r: Int, val c: Int)

private class WordSearchBoard(val grid: List<List<Char>>, val words: List<String>)

private fun makeWordSearchBoard(): WordSearchBoard {
    val n = WORD_SEARCH_SIZE
    val g = Array(n) { CharArray(n) { ' ' } }
    val placed = mutableListOf<String>()
    val dirs = listOf(0 to 1, 1 to 0, 1 to 1)
    for (w in wordSearchPool.filter { it.length <= n }.shuffled().take(8)) {
        val chars = w.toCharArray()
        for (attempt in 0 until 150) {
            val (dr, dc) = dirs.random()
            val maxR = if (dr != 0) n - chars.size else n - 1
            val maxC = if (dc != 0) n - chars.size else n - 1
            val r0 = (0..maxR).random()
            val c0 = (0..maxC).random()
            val ok = chars.indices.all { k ->
                val ch = g[r0 + dr * k][c0 + dc * k]
                ch == ' ' || ch == chars[k]
            }
            if (!ok) continue
            for (k in chars.indices) g[r0 + dr * k][c0 + dc * k] = chars[k]
            placed.add(w)
            break
        }
    }
    val alphabet = if (Lang.isEnglish) "ABCDEFGHIJKLMNOPQRSTUVWXYZ" else "ABCDEFGHIJKLMNOPRSTUVÆØÅ"
    for (r in 0 until n) for (c in 0 until n) if (g[r][c] == ' ') g[r][c] = alphabet.random()
    return WordSearchBoard(g.map { it.toList() }, placed)
}

@Composable
fun WordSearchGameScreen() {
    val store = LocalStore.current
    var board by remember { mutableStateOf(makeWordSearchBoard()) }
    var found by remember { mutableStateOf<Set<String>>(emptySet()) }
    var foundCells by remember { mutableStateOf<Set<WordSearchPos>>(emptySet()) }
    var sel by remember { mutableStateOf<WordSearchPos?>(null) }

    val grid = board.grid
    val words = board.words
    val done = words.isNotEmpty() && found.size == words.size

    fun newBoard() {
        board = makeWordSearchBoard(); found = emptySet(); foundCells = emptySet(); sel = null
    }

    fun tap(p: WordSearchPos) {
        val s = sel
        if (s == null) { sel = p; return }
        sel = null
        val dr = p.r - s.r
        val dc = p.c - s.c
        if (dr == 0 && dc == 0) return
        if (dr != 0 && dc != 0 && abs(dr) != abs(dc)) return
        val len = max(abs(dr), abs(dc))
        val cells = (0..len).map { WordSearchPos(s.r + dr.sign * it, s.c + dc.sign * it) }
        val str = cells.map { grid[it.r][it.c] }.joinToString("")
        val rev = str.reversed()
        val match = words.firstOrNull { (it == str || it == rev) && it !in found } ?: return
        found = found + match
        foundCells = foundCells + cells
        if (found.size == words.size) store.unlockAchievement("ordsok")
    }

    GameHapticOnChange(found.size) { GameHaptic.SUCCESS }

    GameScreenPage(t("Ordsøk", "Word search")) {
        Column(
            Modifier.fillMaxWidth().signCard().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                t("Trykk på første og siste bokstav i et ord. Ordene ligger bortover, nedover og på skrå. Funnet ${found.size}/${words.size}.", "Tap the first and last letter of a word. Words go across, down and diagonally. Found ${found.size}/${words.size}."),
                fontSize = 15.sp, color = Theme.muted, modifier = Modifier.fillMaxWidth(),
            )
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (r in grid.indices) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (c in grid[r].indices) {
                            val p = WordSearchPos(r, c)
                            val isFound = p in foundCells
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .background(
                                        when {
                                            isFound -> Theme.good
                                            sel == p -> Theme.sign
                                            else -> Theme.canvas
                                        },
                                        RoundedCornerShape(6.dp),
                                    )
                                    .gameClickable { tap(p) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    grid[r][c].toString(), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                    color = if (isFound) Color.White else Theme.ink,
                                )
                            }
                        }
                    }
                }
            }
            GameFlowWords(words, found)
            if (done) GameBanner(t("🎉 Alle ordene funnet! +4 ⭐", "🎉 You found all the words! +4 ⭐"))
            SignButton(t("🔀 Nytt brett", "🔀 New board")) { newBoard() }
        }
    }
}

/** Word chips in an adaptive grid (minimum 90 dp wide), struck through once found. */
@Composable
internal fun GameFlowWords(words: List<String>, found: Set<String>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = max(1, ((maxWidth + 6.dp) / (90.dp + 6.dp)).toInt())
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            words.chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { w ->
                        val isFound = w in found
                        Text(
                            w, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textDecoration = if (isFound) TextDecoration.LineThrough else null,
                            color = if (isFound) Theme.muted else Theme.ink,
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (isFound) Theme.good.copy(alpha = 0.25f) else Theme.sign.copy(alpha = 0.3f),
                                    CircleShape,
                                )
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// MARK: - Route order

@Composable
fun RouteOrderGameScreen() {
    val store = LocalStore.current
    val scope = rememberCoroutineScope()
    val order: List<Country> = store.routeCountries
    var placed by remember { mutableStateOf<List<String>>(emptyList()) }
    var pool by remember { mutableStateOf(order.shuffled()) }
    var wrongId by remember { mutableStateOf<String?>(null) }
    val wrongReset: MutableState<Job?> = remember { mutableStateOf(null) }

    val done = order.isNotEmpty() && placed.size == order.size

    fun tap(c: Country) {
        if (placed.size >= order.size) return
        if (c.id == order[placed.size].id) {
            placed = placed + c.id; wrongId = null
            if (placed.size == order.size) store.unlockAchievement("reiserute")
        } else {
            wrongId = c.id
            wrongReset.value?.cancel()
            wrongReset.value = scope.launch { delay(500); wrongId = null }
        }
    }
    fun restart() { placed = emptyList(); wrongId = null; pool = order.shuffled() }

    GameHapticOnChange(done) { if (done) GameHaptic.SUCCESS else null }
    GameHapticOnChange(wrongId) { if (wrongId != null) GameHaptic.ERROR else null }

    GameScreenPage(t("Reiseruta", "The route")) {
        Column(
            Modifier.fillMaxWidth().signCard().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                t("Trykk landene i riktig rekkefølge – slik dere kjører fra ${store.activeTrip.from.name} til ${store.activeTrip.to.name}!", "Tap the countries in the right order – the way you travel from ${store.activeTrip.from.name} to ${store.activeTrip.to.name}!"),
                fontSize = 15.sp, color = Theme.muted,
            )
            val trail = "🏁" + placed.mapNotNull { id -> order.firstOrNull { it.id == id }?.let { " → " + it.flag } }.joinToString("") +
                (if (done) " → 🏖️" else " → ?")
            Text(
                trail, fontSize = 20.sp, color = Theme.ink,
                modifier = Modifier.fillMaxWidth().background(Theme.canvas, RoundedCornerShape(14.dp)).padding(12.dp),
            )
            if (done) {
                GameBanner(t("🎉 Helt riktig rute! Du kan reisen! +4 ⭐", "🎉 Perfect route! You know the trip! +4 ⭐"))
                SignButton(t("🔁 Prøv igjen", "🔁 Try again")) { restart() }
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    pool.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { c ->
                                key(c.id) {
                                    val isPlaced = c.id in placed
                                    val isWrong = wrongId == c.id
                                    val shake by animateDpAsState(
                                        if (isWrong) 6.dp else 0.dp,
                                        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessHigh),
                                        label = "shake",
                                    )
                                    val fill by animateColorAsState(
                                        when {
                                            isWrong -> Theme.bad.copy(alpha = 0.5f)
                                            isPlaced -> Theme.good.copy(alpha = 0.3f)
                                            else -> Theme.surface
                                        },
                                        label = "routeFill",
                                    )
                                    val shape = RoundedCornerShape(14.dp)
                                    Row(
                                        Modifier
                                            .weight(1f)
                                            .offset(x = shake)
                                            .alpha(if (isPlaced) 0.4f else 1f)
                                            .background(fill, shape)
                                            .border(2.dp, Theme.outline, shape)
                                            .gameClickable(enabled = !isPlaced) { tap(c) }
                                            .padding(vertical = 12.dp, horizontal = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Text(c.flag, fontSize = 28.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            c.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.ink,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (row.size < 2) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

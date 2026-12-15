package no.reisemester.app.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.reisemester.app.core.AppData
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalNav
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.SignButton
import no.reisemester.app.ui.StarBadge
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard

// MARK: - Shared pieces

/** Scrolling game page (gamePage): canvas background, inline title, 20 dp padding, 14 dp spacing. */
@Composable
internal fun GameScreenPage(title: String, content: @Composable ColumnScope.() -> Unit) {
    Page(title) {
        CompositionLocalProvider(LocalContentColor provides Theme.ink) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}

/** Plain button tap without ripple (.buttonStyle(.plain)). */
@Composable
internal fun Modifier.gameClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    this.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null, enabled = enabled, role = Role.Button, onClick = onClick,
    )

internal enum class GameHaptic { SUCCESS, ERROR, IMPACT }

/**
 * Counterpart of .sensoryFeedback(trigger:): gives a haptic tick when [key] changes
 * (never on first composition). [kind] decides which (null = none).
 */
@Composable
internal fun GameHapticOnChange(key: Any?, kind: () -> GameHaptic?) {
    val haptics = LocalHapticFeedback.current
    val currentKind by rememberUpdatedState(kind)
    val last = remember { arrayOf(key) }
    LaunchedEffect(key) {
        if (last[0] != key) {
            last[0] = key
            when (currentKind()) {
                GameHaptic.SUCCESS -> haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                GameHaptic.ERROR, GameHaptic.IMPACT -> haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                null -> Unit
            }
        }
    }
}

internal fun gameWinnerText(a: Int, b: Int): String =
    if (a > b) t("🏆 Spiller 1 vant!", "🏆 Player 1 wins!") else if (b > a) t("🏆 Spiller 2 vant!", "🏆 Player 2 wins!") else t("Uavgjort! 🤝", "It's a tie! 🤝")

@Composable
internal fun GameModePicker(emoji: String, title: String, desc: String, onPick: (Int) -> Unit) {
    Column(
        Modifier.fillMaxWidth().signCard().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(emoji, fontSize = 60.sp, lineHeight = 72.sp)
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink, textAlign = TextAlign.Center)
        Text(desc, fontSize = 15.sp, color = Theme.muted, textAlign = TextAlign.Center)
        SignButton(t("👤  Alene", "👤  Solo")) { onPick(1) }
        SignButton(t("👥  To spillere", "👥  Two players"), tint = Theme.sign, foreground = Theme.alpineDeep) { onPick(2) }
    }
}

@Composable
internal fun GameBackChip(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        Row(Modifier.gameClickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Theme.alpine, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(2.dp))
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.alpine)
        }
    }
}

@Composable
internal fun GameFactBox(text: AnnotatedString) {
    Text(
        text, fontSize = 15.sp, color = Theme.ink,
        modifier = Modifier.fillMaxWidth()
            .background(Theme.sign.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
            .padding(12.dp),
    )
}

@Composable
internal fun GameFactBox(text: String) = GameFactBox(AnnotatedString(text))

@Composable
internal fun GameResultCard(message: String, again: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().signCard().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🏁", fontSize = 50.sp, lineHeight = 60.sp)
        Text(message, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink, textAlign = TextAlign.Center)
        SignButton(t("🔁 Spill igjen", "🔁 Play again"), onClick = again)
    }
}

internal enum class GameOptionState { IDLE, CORRECT, WRONG, DIM }

@Composable
internal fun GameOptionButton(text: String, state: GameOptionState, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val fill by animateColorAsState(
        when (state) {
            GameOptionState.CORRECT -> Theme.good
            GameOptionState.WRONG -> Theme.bad
            else -> Theme.surface
        },
        label = "optionFill",
    )
    val revealed = state == GameOptionState.CORRECT || state == GameOptionState.WRONG
    Box(
        Modifier
            .fillMaxWidth()
            .alpha(if (state == GameOptionState.DIM) 0.45f else 1f)
            .background(fill, shape)
            .border(2.dp, Theme.outline, shape)
            .gameClickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            color = if (revealed) Color.White else Theme.ink,
        )
    }
}

// MARK: - Game list

private class GameEntry(
    val id: String, val emoji: String, val title: String, val sub: String, val achievement: String?,
    val screen: @Composable () -> Unit,
)

private val gameEntries: List<GameEntry> get() = listOf(
    GameEntry("lydquiz", "🎧", t("Lydquiz", "Audio quiz"), t("Spørsmål leses høyt – ingen trenger å se på skjermen", "Questions are read aloud – nobody needs to look at the screen"), null) { AudioQuizScreen() },
    GameEntry("flagg", "🚩", t("Gjett landet", "Guess the country"), t("Hvilket flagg er dette?", "Whose flag is this?"), null) { FlagsGameScreen() },
    GameEntry("hovedstad", "🏛️", t("Hovedstad-spillet", "Capital game"), t("Hvilken by er hovedstaden?", "Which city is the capital?"), "hovedstad") { CapitalGameScreen() },
    GameEntry("husk", "🧠", t("Husk-spillet", "Memory game"), t("Finn parene", "Find the pairs"), "husk-lett") { MemoryGameScreen() },
    GameEntry("reaksjon", "⚡", t("Reaksjonstest", "Reaction test"), t("Trykk når det blir grønt", "Tap when it turns green"), "reaksjon") { ReactionGameScreen() },
    GameEntry("avstand", "📏", t("Gjett avstanden", "Guess the distance"), t("Hvor høyt? Hvor langt?", "How high? How far?"), "avstand") { DistanceGameScreen() },
    GameEntry("skiltmatte", "🔢", t("Skilt-matte", "Plate maths"), t("Regn ut bilskiltet", "Solve the number plate"), "skiltmatte") { PlateMathGameScreen() },
    GameEntry("anagram", "🔀", t("Vri på ordet", "Word scramble"), t("Stokkede bokstaver", "Mixed-up letters"), "anagram") { AnagramGameScreen() },
    GameEntry("ordsok", "🔤", t("Ordsøk", "Word search"), t("Finn ordene i brettet", "Find the words in the grid"), "ordsok") { WordSearchGameScreen() },
    GameEntry("reiserute", "🗺️", t("Reiseruta", "The route"), t("Landene i riktig rekkefølge", "Countries in the right order"), "reiserute") { RouteOrderGameScreen() },
)

/** The games hub: root of the "Spill" tab, also pushed from Home. */
@Composable
fun GamesScreen() {
    val store = LocalStore.current
    val nav = LocalNav.current
    Page(t("Spill", "Games"), actions = { StarBadge(store.stars); Spacer(Modifier.width(12.dp)) }) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                t("Spill alene eller to og to. Første gang du klarer et spill, får du 4 ⭐!", "Play solo or in pairs. The first time you beat a game, you get 4 ⭐!"),
                fontSize = 15.sp, color = Theme.muted, modifier = Modifier.fillMaxWidth(),
            )
            val achievements = store.progress.achievements
            gameEntries.forEach { e ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .signCard()
                        .gameClickable { nav.push(e.screen) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        Modifier.size(52.dp).background(Theme.sign, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Text(e.emoji, fontSize = 28.sp) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(e.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                        Text(e.sub, fontSize = 15.sp, color = Theme.muted)
                    }
                    if (e.achievement != null && e.achievement in achievements) {
                        Icon(Icons.Filled.CheckCircle, null, tint = Theme.good, modifier = Modifier.size(24.dp))
                    } else if (e.id == "flagg") {
                        Text(
                            "${store.progress.flags.size}/${AppData.plates.size}",
                            fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.muted,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Theme.muted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

// MARK: - Generic multiple-choice game (1 or 2 players)

internal enum class GameChoiceStyle { FLAG, PLATE, TEXT }

internal data class GameChoiceRound(
    val header: String,
    val style: GameChoiceStyle,
    val question: String = "",
    val options: List<String>,
    val correct: Int,
    val good: String,
    val bad: String,
    val id: String = "",
)

@Composable
internal fun GameChoiceGame(
    title: String,
    emoji: String,
    desc: String,
    rounds1P: Int? = null,
    rounds2P: Int = 8,
    make: (Int) -> GameChoiceRound,
    onAnswer: (GameChoiceRound, Boolean) -> Unit = { _, _ -> },
    onFinish1P: () -> Unit = {},
    status1P: () -> String = { "" },
) {
    var players by remember { mutableStateOf<Int?>(null) }
    var round by remember { mutableStateOf<GameChoiceRound?>(null) }
    var picked by remember { mutableStateOf<Int?>(null) }
    var turn by remember { mutableIntStateOf(0) }
    var a by remember { mutableIntStateOf(0) }
    var b by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    val total: Int? = if (players == 1) rounds1P else rounds2P
    val activePlayer = if (turn % 2 == 0) 1 else 2

    fun start(n: Int) {
        players = n; turn = 0; a = 0; b = 0; picked = null; finished = false
        round = make(n)
    }

    fun answer(i: Int, r: GameChoiceRound) {
        if (picked != null) return
        picked = i
        val ok = i == r.correct
        if (players == 1) {
            onAnswer(r, ok)
            if (ok) a += 1
        } else if (ok) {
            if (activePlayer == 1) a += 1 else b += 1
        }
    }

    fun next() {
        val nt = turn + 1
        val t = total
        if (t != null && nt >= t) {
            finished = true
            if (players == 1) onFinish1P()
            return
        }
        turn = nt; picked = null; round = make(players ?: 1)
    }

    GameHapticOnChange(picked) {
        val p = picked
        when {
            p == null -> null
            p == round?.correct -> GameHaptic.SUCCESS
            else -> GameHaptic.ERROR
        }
    }

    GameScreenPage(title) {
        val p = players
        if (p == null) {
            GameModePicker(emoji, title, desc) { start(it) }
        } else {
            GameBackChip(t("Antall spillere", "Number of players")) { players = null }
            val r = round
            if (finished) {
                GameResultCard(
                    if (p == 1) t("Du fikk $a av ${total ?: 0} riktige!", "You got $a out of ${total ?: 0} right!")
                    else t("Spiller 1: $a – Spiller 2: $b", "Player 1: $a – Player 2: $b") + "\n${gameWinnerText(a, b)}",
                ) { start(p) }
            } else if (r != null) {
                val chosen = picked
                val statusLine = if (p == 1) {
                    if (rounds1P != null) t("Spørsmål ${turn + 1}/$rounds1P · Riktige: $a", "Question ${turn + 1}/$rounds1P · Correct: $a") else status1P()
                } else {
                    t("Runde ${turn + 1}/$rounds2P · Tur: Spiller $activePlayer · S1 $a – S2 $b", "Round ${turn + 1}/$rounds2P · Turn: Player $activePlayer · P1 $a – P2 $b")
                }
                val nextLabel = if (total != null && turn + 1 >= total) t("Se resultat 🏁", "See result 🏁") else t("Neste →", "Next →")
                Column(
                    Modifier.fillMaxWidth().signCard().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(statusLine, fontSize = 15.sp, color = Theme.muted, textAlign = TextAlign.Center)
                    when (r.style) {
                        GameChoiceStyle.FLAG -> Text(r.header, fontSize = 110.sp, lineHeight = 128.sp)
                        GameChoiceStyle.PLATE -> Text(
                            r.header, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = Color.Black,
                            modifier = Modifier
                                .background(Color.White, RoundedCornerShape(10.dp))
                                .border(3.dp, Color.Black, RoundedCornerShape(10.dp))
                                .padding(horizontal = 22.dp, vertical = 12.dp),
                        )
                        GameChoiceStyle.TEXT -> Text(r.header, fontSize = 44.sp, lineHeight = 54.sp)
                    }
                    if (r.question.isNotEmpty()) {
                        Text(r.question, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Theme.ink, textAlign = TextAlign.Center)
                    }
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        r.options.forEachIndexed { i, opt ->
                            val state = when {
                                chosen == null -> GameOptionState.IDLE
                                i == r.correct -> GameOptionState.CORRECT
                                i == chosen -> GameOptionState.WRONG
                                else -> GameOptionState.DIM
                            }
                            GameOptionButton(opt, state, enabled = chosen == null) { answer(i, r) }
                        }
                    }
                    if (chosen != null) {
                        GameFactBox(if (chosen == r.correct) r.good else r.bad)
                        SignButton(nextLabel) { next() }
                    }
                }
            }
        }
    }
}

// MARK: - Flag, capital and plate-math games

@Composable
fun FlagsGameScreen() {
    val store = LocalStore.current
    GameChoiceGame(
        title = t("Gjett landet", "Guess the country"), emoji = "🚩",
        desc = t("Hvilket land hører flagget til? Alene: samle stjerner. To spillere: dere bytter på – flest riktige av 8 vinner.", "Which country does the flag belong to? Solo: collect stars. Two players: take turns – most right out of 8 wins."),
        make = { n ->
            val pool = AppData.plates
            if (pool.isEmpty()) {
                GameChoiceRound(header = "🚩", style = GameChoiceStyle.FLAG, options = listOf("–"), correct = 0, good = "", bad = "")
            } else {
                val seen = if (n == 1) store.progress.flags else emptyList()
                val unseen = pool.filter { it.code !in seen }
                val correct = unseen.ifEmpty { pool }.random()
                val options = (listOf(correct) + pool.filter { it.code != correct.code }.shuffled().take(3)).shuffled()
                GameChoiceRound(
                    header = correct.flag, style = GameChoiceStyle.FLAG,
                    options = options.map { it.country },
                    correct = options.indexOfFirst { it.code == correct.code },
                    good = t("✅ Riktig! Bilskilt-koden er «${correct.code}» – se om du finner en slik bil også!", "✅ Correct! The number plate code is “${correct.code}” – see if you can spot a car like that too!"),
                    bad = t("💡 Dette var flagget til ${correct.country}. Bilskilt-koden er «${correct.code}» – se om du finner en slik bil også!", "💡 That was the flag of ${correct.country}. The number plate code is “${correct.code}” – see if you can spot a car like that too!"),
                    id = correct.code,
                )
            }
        },
        onAnswer = { r, ok -> store.guessFlag(r.id, correct = ok) },
        status1P = { t("Gjettet riktig på ${store.progress.flags.size} av ${AppData.plates.size} flagg.", "Guessed ${store.progress.flags.size} of ${AppData.plates.size} flags right.") },
    )
}

@Composable
fun CapitalGameScreen() {
    val store = LocalStore.current
    GameChoiceGame(
        title = t("Hovedstad-spillet", "Capital game"), emoji = "🏛️",
        desc = t("Hvilken by er hovedstaden? Alene: samle stjerner. To spillere: dere bytter på – flest riktige av 8 vinner.", "Which city is the capital? Solo: collect stars. Two players: take turns – most right out of 8 wins."),
        make = { _ ->
            val countries = store.routeCountries
            val c = countries.randomOrNull()
            if (c == null) {
                GameChoiceRound(header = "🏛️", style = GameChoiceStyle.TEXT, options = listOf("–"), correct = 0, good = "", bad = "")
            } else {
                val wrong = countries.map { it.capital }.filter { it != c.capital }.shuffled().take(3)
                val options = (listOf(c.capital) + wrong).shuffled()
                GameChoiceRound(
                    header = c.flag, style = GameChoiceStyle.TEXT, question = t("Hva er hovedstaden i ${c.name}?", "What is the capital of ${c.name}?"),
                    options = options, correct = options.indexOf(c.capital),
                    good = t("✅ Riktig! Hovedstaden i ${c.name} er ${c.capital}.", "✅ Correct! The capital of ${c.name} is ${c.capital}."),
                    bad = t("💡 Hovedstaden i ${c.name} er ${c.capital}.", "💡 The capital of ${c.name} is ${c.capital}."),
                )
            }
        },
        onAnswer = { _, ok -> if (ok) store.unlockAchievement("hovedstad") },
        status1P = { t("Velg hovedstaden – riktig svar gir 4 ⭐ første gang.", "Pick the capital – a right answer gives 4 ⭐ the first time.") },
    )
}

@Composable
fun PlateMathGameScreen() {
    val store = LocalStore.current
    GameChoiceGame(
        title = t("Skilt-matte", "Plate maths"), emoji = "🔢",
        desc = t("Regn ut tallene på «bilskiltet»! Alene: hvor mange klarer du? To spillere: dere bytter på – flest riktige vinner.", "Solve the numbers on the “number plate”! Solo: how many can you get? Two players: take turns – most right wins."),
        rounds1P = 6, rounds2P = 6,
        make = { _ ->
            val op = listOf("+", "−", "×").random()
            val x: Int
            val y: Int
            val ans: Int
            when (op) {
                "×" -> { x = (2..11).random(); y = (2..11).random(); ans = x * y }
                "+" -> { x = (5..49).random(); y = (5..49).random(); ans = x + y }
                else -> { x = (20..79).random(); y = (1 until x).random(); ans = x - y }
            }
            val opts = linkedSetOf(ans)
            while (opts.size < 4) {
                val d = (-4..4).random()
                val cand = ans + (if (d == 0) 5 else d)
                if (cand >= 0) opts.add(cand)
            }
            val options = opts.toList().shuffled()
            GameChoiceRound(
                header = "🚗 $x $op $y = ?", style = GameChoiceStyle.PLATE,
                options = options.map { it.toString() }, correct = options.indexOf(ans),
                good = t("✅ Riktig! Svaret er $ans.", "✅ Correct! The answer is $ans."), bad = t("💡 Svaret er $ans.", "💡 The answer is $ans."),
            )
        },
        onFinish1P = { store.unlockAchievement("skiltmatte") },
    )
}

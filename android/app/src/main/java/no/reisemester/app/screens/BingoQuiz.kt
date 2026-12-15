package no.reisemester.app.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.reisemester.app.clickableNoRipple
import no.reisemester.app.core.Bingo
import no.reisemester.app.core.BingoCard
import no.reisemester.app.core.QuizCategory
import no.reisemester.app.core.QuizQuestion
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalNav
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.SignButton
import no.reisemester.app.ui.StarBadge
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard

// MARK: - Bingo

@Composable
fun BingoListScreen() {
    val store = LocalStore.current
    val nav = LocalNav.current
    Page(t("Reisebingo", "Travel bingo"), actions = { StarBadge(store.stars) }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            store.cards.forEach { card ->
                val done = store.marked(card.id).size
                Row(
                    Modifier.fillMaxWidth().signCard().clickableNoRipple { nav.push { BingoBoardScreen(card) } }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(card.flag, fontSize = 34.sp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(card.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                        Text(t("$done av 16 funnet", "$done of 16 found"), fontSize = 15.sp, color = Theme.muted)
                    }
                    LinearProgressIndicator(
                        progress = { (done / 16f).coerceIn(0f, 1f) },
                        modifier = Modifier.width(60.dp),
                        color = Theme.sign, trackColor = Theme.muted.copy(alpha = 0.25f),
                    )
                }
            }
        }
    }
}

@Composable
fun BingoBoardScreen(card: BingoCard) {
    val store = LocalStore.current
    val haptics = LocalHapticFeedback.current
    val marked = store.marked(card.id)
    val score = Bingo.score(card.id, marked)
    Page("${card.flag} ${card.title}") {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(t("${marked.size} av 16 funnet", "${marked.size} of 16 found"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                card.items.withIndex().chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (i, item) ->
                            val on = "${card.id}-$i" in marked
                            val inLine = i in score.lineCells
                            val pop by animateFloatAsState(
                                if (on) 1f else 0.98f,
                                spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "cell",
                            )
                            val shape = RoundedCornerShape(14.dp)
                            Box(
                                Modifier.weight(1f).height(84.dp).scale(pop)
                                    .clip(shape)
                                    .background(if (on) Theme.sign else Theme.surface, shape)
                                    .border(if (inLine) 4.dp else 2.dp, if (inLine) Theme.good else Theme.outline, shape)
                                    .clickableNoRipple {
                                        store.toggleBingo(card.id, i)
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    Modifier.padding(horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(item.icon, fontSize = 28.sp)
                                    Text(
                                        item.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 13.sp,
                                        color = if (on) Theme.alpineDeep else Theme.ink,
                                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (on) {
                                    Icon(
                                        Icons.Filled.Star, null, tint = Theme.alpineDeep,
                                        modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(11.dp),
                                    )
                                }
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Column(
                Modifier.fillMaxWidth().signCard().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(t("Bonusstjerner", "Bonus stars"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                BonusRow(Icons.Filled.SwapHoriz, t("Rad / kolonne", "Row / column"), t("3 ⭐ (${score.rows + score.cols} klart)", "3 ⭐ (${score.rows + score.cols} done)"))
                BonusRow(Icons.Filled.NorthEast, t("Diagonal", "Diagonal"), t("5 ⭐ (${score.diagonals} klart)", "5 ⭐ (${score.diagonals} done)"))
                BonusRow(Icons.Filled.GridOn, t("Fullt brett", "Full board"), "15 ⭐ ${if (score.fullBoard) "✓" else ""}")
                if (score.bonus > 0) {
                    Text(t("Du har ${score.bonus} bonusstjerner! 🎉", "You have ${score.bonus} bonus stars! 🎉"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.good)
                }
            }
        }
    }
}

@Composable
private fun BonusRow(icon: ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Theme.ink, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 15.sp, color = Theme.ink, modifier = Modifier.weight(1f))
        Text(value, fontSize = 15.sp, color = Theme.ink)
    }
}

// MARK: - Quiz

@Composable
fun QuizListScreen() {
    val store = LocalStore.current
    val nav = LocalNav.current
    Page("Quiz", actions = { StarBadge(store.stars) }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            store.quizCategories.forEach { cat ->
                val done = cat.questions.count { store.progress.quiz[it.id] != null }
                Row(
                    Modifier.fillMaxWidth().signCard().clickableNoRipple { nav.push { QuizSessionScreen(cat) } }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(cat.flag, fontSize = 34.sp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(cat.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                        Text(t("$done av ${cat.questions.size} besvart", "$done of ${cat.questions.size} answered"), fontSize = 15.sp, color = Theme.muted)
                    }
                    if (done == cat.questions.size) Icon(Icons.Filled.Verified, null, tint = Theme.good)
                }
            }
        }
    }
}

@Composable
fun QuizSessionScreen(category: QuizCategory) {
    val store = LocalStore.current
    val haptics = LocalHapticFeedback.current
    val questions = category.questions
    // Start at the first unanswered question (Swift: onAppear with `started` guard).
    var index by remember(category.id) {
        mutableIntStateOf(questions.indexOfFirst { store.progress.quiz[it.id] == null }.let { if (it < 0) 0 else it })
    }
    var picked by remember(category.id) { mutableStateOf<Int?>(null) }
    // Kept from the moment of answering, so the card sliding out never shows the next question's fact.
    var factText by remember(category.id) { mutableStateOf("") }
    var nextLabel by remember(category.id) { mutableStateOf("") }

    Page("${category.flag} ${category.title}") {
        if (questions.isEmpty()) return@Page
        val q = questions[minOf(index, questions.size - 1)]
        val finished = index >= questions.size

        fun choose(i: Int, question: QuizQuestion) {
            factText = question.fact
            nextLabel = if (index + 1 < questions.size) t("Neste", "Next") else t("Ferdig", "Done")
            picked = i
            store.answerQuiz(question.id, i == question.answer)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }

        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (finished) {
                Column(
                    Modifier.fillMaxWidth().signCard().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("🎉", fontSize = 64.sp)
                    val right = questions.count { store.progress.quiz[it.id] == true }
                    Text(t("$right av ${questions.size} riktige", "$right of ${questions.size} correct"), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink)
                    SignButton(t("Spill igjen", "Play again")) { index = 0; picked = null }
                }
            } else {
                LinearProgressIndicator(
                    progress = { index.toFloat() / questions.size.toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                    color = Theme.sign, trackColor = Theme.muted.copy(alpha = 0.25f),
                )
                Text(
                    t("Spørsmål ${index + 1} av ${questions.size}", "Question ${index + 1} of ${questions.size}"),
                    fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.muted,
                )
                Text(
                    q.q, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Theme.ink,
                    modifier = Modifier.fillMaxWidth().signCard().padding(18.dp),
                )
                q.options.forEachIndexed { i, opt ->
                    val p = picked
                    val (bg, fg) = when {
                        p == null -> Theme.surface to Theme.ink
                        i == q.answer -> Theme.good to Color.White
                        i == p -> Theme.bad to Color.White
                        else -> Theme.surface.copy(alpha = 0.6f) to Theme.muted
                    }
                    val shape = RoundedCornerShape(Theme.radius)
                    Row(
                        Modifier.fillMaxWidth().clip(shape).background(bg, shape).border(2.dp, Theme.outline, shape)
                            .then(if (p == null) Modifier.clickableNoRipple { choose(i, q) } else Modifier)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(opt, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = fg, modifier = Modifier.weight(1f))
                        if (p != null) {
                            if (i == q.answer) Icon(Icons.Filled.CheckCircle, null, tint = fg)
                            else if (i == p) Icon(Icons.Filled.Cancel, null, tint = fg)
                        }
                    }
                }
                AnimatedVisibility(
                    visible = picked != null,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    Column(
                        Modifier.fillMaxWidth().signCard(fill = Theme.sign.copy(alpha = 0.25f)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("💡 $factText", fontSize = 15.sp, color = Theme.ink)
                        SignButton(nextLabel) { if (picked != null) { index += 1; picked = null } }
                    }
                }
            }
        }
    }
}

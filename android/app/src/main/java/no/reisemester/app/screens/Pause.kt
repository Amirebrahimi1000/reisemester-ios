package no.reisemester.app.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Sheet
import no.reisemester.app.ui.SignButton
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard

data class PauseChallenge(val id: String, val emoji: String, val title: String, val detail: String)

object PauseData {
    /** Getter so the texts follow the chosen language. */
    val all: List<PauseChallenge> get() = listOf(
        PauseChallenge("strekke", "🙆", t("Strekk deg høyt!", "Stretch up high!"), t("Armene rett opp, pust inn og ut tre ganger. Hvem rekker lengst?", "Arms straight up, breathe in and out three times. Who can reach the highest?")),
        PauseChallenge("hoppe", "🐸", t("Hopp som en frosk", "Jump like a frog"), t("Ti froskehopp bortover og tilbake. Gjerne med kvakk-lyd.", "Ten frog jumps there and back. Croaking sounds welcome!")),
        PauseChallenge("loev", "🏃", t("Løp en liten runde", "Run a little lap"), t("Løp rundt nærmeste tre eller benk – og tilbake med et hopp.", "Run around the nearest tree or bench – and back with a jump.")),
        PauseChallenge("blade", "🍃", t("Finn tre ulike blader", "Find three different leaves"), t("Tre forskjellige blader på to minutter. Se, men ikke plukk mer enn nødvendig.", "Three different leaves in two minutes. Look, but don't pick more than you need.")),
        PauseChallenge("steiner", "🪨", t("Finn tre steiner", "Find three stones"), t("En glatt, en ru og en med fin farge.", "One smooth, one rough and one with a pretty colour.")),
        PauseChallenge("hils", "👋", t("Hils på det lokale språket", "Say hello in the local language"), t("Bruk hilsenen fra landets fakta. Si hei til noen i familien – eller til en butikkansatt sammen med en voksen.", "Use the greeting from the country facts. Say hi to someone in your family – or to a shop assistant, with a grown-up.")),
        PauseChallenge("fortelle", "🗣️", t("Fortell om dagens høydepunkt", "Share today's highlight"), t("Hver person forteller én ting som var best så langt.", "Everyone tells one thing that was the best so far.")),
        PauseChallenge("stafett", "🔁", t("Hinke-stafett", "Hopping relay"), t("Hink til nærmeste tre, bytt fot og hink tilbake.", "Hop on one foot to the nearest tree, switch feet and hop back.")),
        PauseChallenge("balansen", "🤸", t("Balansetest", "Balance test"), t("Stå på ett ben i ti sekunder. Klarer du med lukkede øyne?", "Stand on one leg for ten seconds. Can you do it with your eyes closed?")),
        PauseChallenge("samlestopp", "🎈", t("Hoppe fem ganger", "Jump five times"), t("Fem små hopp, én stor klappe til slutt.", "Five small jumps, then one big clap at the end.")),
        PauseChallenge("smaake", "👃", t("Lukt deg fram", "Follow your nose"), t("Lukk øynene: hva lukter her? Gress, bil, mat eller hav?", "Close your eyes: what can you smell? Grass, cars, food or the sea?")),
        PauseChallenge("sang", "🎤", t("Syng et vers", "Sing a verse"), t("Syng hele familiens favoritt-vers sammen. Høyt!", "Sing the family's favourite verse together. Loudly!")),
    )
}

@Composable
fun PauseSheet(onDismiss: () -> Unit) {
    val store = LocalStore.current
    var current by remember { mutableStateOf<PauseChallenge?>(null) }
    var rolled by remember { mutableIntStateOf(0) }

    fun roll() {
        rolled += 1
        val remaining = PauseData.all.filter { it.id != current?.id }
        current = remaining.randomOrNull() ?: PauseData.all[0]
    }
    LaunchedEffect(Unit) { if (current == null) roll() }

    Sheet(title = t("Vi tar pause", "Break time"), onDismiss = onDismiss, confirmLabel = t("Ferdig", "Done")) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                t("Tid for en pause! Velg en aktivitet, få frisk luft, og kom tilbake for flere stjerner.", "Time for a break! Pick an activity, get some fresh air, and come back for more stars."),
                fontSize = 15.sp, color = Theme.muted, textAlign = TextAlign.Center,
            )
            AnimatedContent(targetState = current, label = "pause") { c ->
                if (c != null) {
                    Column(
                        Modifier.fillMaxWidth().signCard().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(c.emoji, fontSize = 72.sp)
                        Text(c.title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink, textAlign = TextAlign.Center)
                        Text(c.detail, fontSize = 17.sp, color = Theme.muted, textAlign = TextAlign.Center)
                        val done = c.id in store.progress.pauses
                        SignButton(
                            if (done) t("Klart! ✓ (+3 ⭐)", "Done! ✓ (+3 ⭐)") else t("Vi gjorde det! (+3 ⭐)", "We did it! (+3 ⭐)"),
                            tint = if (done) Theme.good else Theme.alpineDeep,
                        ) {
                            store.completePause(c.id)
                            if (c.id in store.progress.pauses) roll()
                        }
                    }
                }
            }
            SignButton(
                if (rolled == 0) t("🔀 Gi meg en utfordring", "🔀 Give me a challenge") else t("🔀 Ny utfordring", "🔀 New challenge"),
                tint = Theme.sign, foreground = Theme.fixedInk,
            ) { roll() }
            if (store.progress.pauses.isNotEmpty()) {
                Text(t("${store.progress.pauses.size} pauser tatt på denne turen 🌿", "${store.progress.pauses.size} breaks taken on this trip 🌿"), fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, color = Theme.muted)
            }
        }
    }
}

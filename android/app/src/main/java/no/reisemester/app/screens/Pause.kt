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
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Sheet
import no.reisemester.app.ui.SignButton
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard

data class PauseChallenge(val id: String, val emoji: String, val title: String, val detail: String)

object PauseData {
    val all: List<PauseChallenge> = listOf(
        PauseChallenge("strekke", "🙆", "Strekk deg høyt!", "Armene rett opp, pust inn og ut tre ganger. Hvem rekker lengst?"),
        PauseChallenge("hoppe", "🐸", "Hopp som en frosk", "Ti froskehopp bortover og tilbake. Gjerne med kvakk-lyd."),
        PauseChallenge("loev", "🏃", "Løp en liten runde", "Løp rundt nærmeste tre eller benk – og tilbake med et hopp."),
        PauseChallenge("blade", "🍃", "Finn tre ulike blader", "Tre forskjellige blader på to minutter. Se, men ikke plukk mer enn nødvendig."),
        PauseChallenge("steiner", "🪨", "Finn tre steiner", "En glatt, en ru og en med fin farge."),
        PauseChallenge("hils", "👋", "Hils på det lokale språket", "Bruk hilsenen fra landets fakta. Si hei til en dekk-kamera eller en voksen."),
        PauseChallenge("fortelle", "🗣️", "Fortell om dagens høydepunkt", "Hver person forteller én ting som var best så langt."),
        PauseChallenge("stafett", "🔁", "Hinke-stafett", "Hink til nærmeste tre, bytt fot og hink tilbake."),
        PauseChallenge("balansen", "🤸", "Balansetest", "Stå på ett ben i ti sekunder. Klarer du med lukkede øyne?"),
        PauseChallenge("samlestopp", "🎈", "Hoppe fem ganger", "Fem små hopp, én stor klappe til slutt."),
        PauseChallenge("smaake", "👃", "Lukt deg fram", "Lukk øynene: hva lukter her? Gress, bil, mat eller hav?"),
        PauseChallenge("sang", "🎤", "Syng et vers", "Syng hele familiens favoritt-vers sammen. Høyt!"),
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

    Sheet(title = "Vi tar pause", onDismiss = onDismiss, confirmLabel = "Ferdig") {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                "Tid for en pause! Velg en aktivitet, få frisk luft, og kom tilbake for flere stjerner.",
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
                            if (done) "Klart! ✓ (+3 ⭐)" else "Vi gjorde det! (+3 ⭐)",
                            tint = if (done) Theme.good else Theme.alpineDeep,
                        ) {
                            store.completePause(c.id)
                            if (c.id in store.progress.pauses) roll()
                        }
                    }
                }
            }
            SignButton(
                if (rolled == 0) "🔀 Gi meg en utfordring" else "🔀 Ny utfordring",
                tint = Theme.sign, foreground = Theme.fixedInk,
            ) { roll() }
            if (store.progress.pauses.isNotEmpty()) {
                Text("${store.progress.pauses.size} pauser tatt på denne turen 🌿", fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, color = Theme.muted)
            }
        }
    }
}

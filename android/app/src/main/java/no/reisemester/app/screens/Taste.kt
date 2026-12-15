package no.reisemester.app.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.StarBadge
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard

data class Dish(val id: String, val emoji: String, val name: String, val note: String)

object TasteData {
    val dishes: Map<String, List<Dish>> = mapOf(
        "no" to listOf(
            Dish("no-vaffel", "🧇", "Vafler med brunost", "Søt og salt på en gang"),
            Dish("no-kjottkaker", "🍔", "Kjøttkaker", "Med brun saus og poteter"),
            Dish("no-lefse", "🥞", "Lefse", "Tynn og myk, med smør og sukker"),
            Dish("no-brunost", "🧀", "Brunost", "Karamellsmak av geitemelk"),
            Dish("no-polse", "🌭", "Pølse i lompe", "Norsk gatemat"),
        ),
        "dk" to listOf(
            Dish("dk-polser", "🌭", "Rød pølse", "Fra pølsevogna, med ristede løk"),
            Dish("dk-wiener", "🥐", "Wienerbrød", "Danskene kaller det «tebirkes» og «kanelsnurrer»"),
            Dish("dk-smorrebrod", "🥪", "Smørrebrød", "Pent pyntet brødskive"),
            Dish("dk-lakris", "🍬", "Lakris", "Salt eller søt, tør du?"),
            Dish("dk-is", "🍦", "Softis med chokolade", "Vaffel, krymmel og alt"),
        ),
        "de" to listOf(
            Dish("de-brezel", "🥨", "Brezel", "Salt og seig"),
            Dish("de-currywurst", "🌭", "Currywurst", "Pølse med krydret ketchup"),
            Dish("de-schnitzel", "🍖", "Schnitzel", "Panert og stekt"),
            Dish("de-apfel", "🥧", "Apfelstrudel", "Eplekake med vaniljesaus"),
            Dish("de-spezi", "🥤", "Spezi", "Cola og appelsinbrus"),
        ),
        "be" to listOf(
            Dish("be-pommes", "🍟", "Pommes frites", "Belgierne har funnet dem opp"),
            Dish("be-vaffel", "🧇", "Belgisk vaffel", "Stor, luftig, med sukker"),
            Dish("be-sjokolade", "🍫", "Belgisk sjokolade", "Praliner i fine esker"),
            Dish("be-moules", "🦪", "Moules-frites", "Blåskjell og pommes frites"),
        ),
        "lu" to listOf(
            Dish("lu-judd", "🥓", "Judd mat Gaardebounen", "Nasjonalretten, røkt svin med bønner"),
            Dish("lu-quetsch", "🍑", "Quetschentaart", "Plommekake"),
            Dish("lu-gromper", "🥔", "Gromperekichelcher", "Potetkaker"),
        ),
        "fr" to listOf(
            Dish("fr-croissant", "🥐", "Croissant", "Smørbakst til frokost"),
            Dish("fr-baguette", "🥖", "Baguette", "Lang og sprø"),
            Dish("fr-crepe", "🥞", "Crêpe", "Tynn pannekake med Nutella"),
            Dish("fr-ost", "🧀", "Fransk ost", "Camembert eller brie"),
            Dish("fr-macaron", "🍪", "Macaron", "Fargerik og søt"),
        ),
        "ch" to listOf(
            Dish("ch-fondue", "🫕", "Ostefondue", "Dypp brød i smeltet ost"),
            Dish("ch-sjokolade", "🍫", "Sveitsisk sjokolade", "Melkesjokolade fra fjellene"),
            Dish("ch-rosti", "🥔", "Rösti", "Sprø potetkake"),
            Dish("ch-raclette", "🧀", "Raclette", "Smeltet ost over poteter"),
        ),
        "li" to listOf(
            Dish("li-kaesknopfle", "🧀", "Käsknöpfle", "Osteknoppe-pasta"),
            Dish("li-ribel", "🌽", "Ribel", "Mais-gryn, tradisjonell"),
            Dish("li-hafalaab", "🍲", "Hafalaab", "Kjøttgryte i leirkrukke"),
        ),
        "it" to listOf(
            Dish("it-pizza", "🍕", "Pizza", "Margherita er klassikeren"),
            Dish("it-gelato", "🍦", "Gelato", "Italiensk is, velg to smaker"),
            Dish("it-pasta", "🍝", "Spaghetti", "Med tomatsaus"),
            Dish("it-tiramisu", "🍰", "Tiramisu", "Kaffe, kjeks og krem"),
            Dish("it-cappuccino", "☕️", "Varm sjokolade", "Tykk som pudding"),
        ),
    )
}

@Composable
fun TasteScreen() {
    val store = LocalStore.current
    val haptics = LocalHapticFeedback.current
    val countries = store.routeCountries.filter { TasteData.dishes[it.id] != null }

    Page(title = "Smak landet", actions = { StarBadge(store.stars) }) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                "Smak på lokal mat og drikke, og gi hver rett fra 1 til 5 stjerner. 2 ⭐ for hver rett dere har smakt!",
                fontSize = 15.sp, color = Theme.muted,
            )
            countries.forEach { c ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${c.flag} ${c.name}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink)
                    (TasteData.dishes[c.id] ?: emptyList()).forEach { d ->
                        val rating = store.progress.taste[d.id] ?: 0
                        Column(
                            Modifier.fillMaxWidth()
                                .signCard(fill = if (rating > 0) Theme.sign.copy(alpha = 0.18f) else Theme.surface)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(d.emoji, fontSize = 34.sp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(d.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                                    Text(d.note, fontSize = 12.sp, color = Theme.muted)
                                }
                                if (rating > 0) Icon(Icons.Filled.CheckCircle, null, tint = Theme.good)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (n in 1..5) {
                                    Box(
                                        Modifier.weight(1f).heightIn(min = 40.dp).clickable {
                                            store.rateDish(d.id, n)
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            if (n <= rating) Icons.Filled.Star else Icons.Filled.StarBorder,
                                            contentDescription = "$n",
                                            tint = if (n <= rating) Theme.sign else Theme.muted,
                                            modifier = Modifier.size(28.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (countries.isEmpty()) {
                Text("Ingen matretter for landene på denne turen ennå.", fontSize = 15.sp, color = Theme.muted)
            }
        }
    }
}

package no.reisemester.app.screens

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import no.reisemester.app.core.AppData
import no.reisemester.app.core.AppLanguage
import no.reisemester.app.core.Mission
import no.reisemester.app.core.Place
import no.reisemester.app.core.Plate
import no.reisemester.app.core.TravelMode
import no.reisemester.app.core.Trip
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalNav
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.Sheet
import no.reisemester.app.ui.StarBadge
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard
import kotlin.math.max

// MARK: - More

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen() {
    val store = LocalStore.current
    val nav = LocalNav.current
    var showTrips by remember { mutableStateOf(false) }

    Page(title = t("Mer", "More"), actions = { StarBadge(store.stars) }) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MoreRow(Icons.Filled.AutoStories, t("Reisen vår", "Our journey"), t("Oppsummering til å skrive ut eller dele", "A summary to print or share")) {
                nav.push { TripSummaryScreen() }
            }
            MoreRow(Icons.Filled.EmojiEvents, t("Poengtavle", "Leaderboard"), t("Familielag og dagens vinner", "Family teams and today's winner")) {
                nav.push { LeaderboardScreen() }
            }
            MoreRow(Icons.Filled.CardGiftcard, t("Belønninger", "Rewards"), t("Bytt stjerner mot noe digg", "Trade stars for something nice")) {
                nav.push { RewardsScreen() }
            }
            MoreRow(Icons.Filled.Restaurant, t("Smak landet", "Taste the country"), t("Lokal mat med stjerner", "Local food for stars")) {
                nav.push { TasteScreen() }
            }
            MoreRow(Icons.Filled.Public, t("Land", "Countries"), t("Kart, fakta og innsjekk med GPS", "Map, facts and GPS check-in")) {
                nav.push { CountriesScreen() }
            }
            val badges = store.badges
            MoreRow(
                Icons.Filled.MilitaryTech, t("Merker og diplom", "Badges and diploma"),
                "${badges.count { it.done }} ${t("av", "of")} ${badges.size} " + t("merker", "badges"),
            ) { nav.push { BadgesScreen() } }
            MoreRow(Icons.Filled.SportsScore, t("Oppdrag", "Missions"), t("Morsomme utfordringer", "Fun challenges")) {
                nav.push { MissionsScreen() }
            }
            if (store.activeTrip.displayMode.isCar) {
                MoreRow(Icons.Filled.DirectionsCar, t("Skiltjakt", "Sign hunt"), t("Samle bilskilt fra Europa", "Collect European number plates")) {
                    nav.push { PlatesScreen() }
                }
            } else {
                MoreRow(Icons.Filled.PhotoCamera, t("Finn-lista", "Spot list"), t("Fotojakt på turen", "Photo hunt on the trip")) {
                    nav.push { PhotoHuntScreen() }
                }
            }
            MoreRow(
                Icons.Filled.PhotoCamera, t("Fotojakt", "Photo hunt"),
                "${store.progress.photos.size} " + t("bilder i fotodagboka", "photos in the photo diary"),
            ) { nav.push { PhotoHuntScreen() } }
            MoreRow(Icons.Filled.Book, t("Reisedagbok", "Travel diary"), t("Skriv om turen din", "Write about your trip")) {
                nav.push { JournalScreen() }
            }
            MoreRow(Icons.Filled.Map, t("Bytt tur", "Switch trip"), store.activeTrip.name) { showTrips = true }
            Column(Modifier.fillMaxWidth().signCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("Språk · Language", "Language · Språk"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    AppLanguage.entries.forEachIndexed { i, l ->
                        SegmentedButton(
                            selected = store.language == l,
                            onClick = { store.language = l },
                            shape = SegmentedButtonDefaults.itemShape(i, AppLanguage.entries.size),
                        ) { Text(l.label) }
                    }
                }
            }
        }
    }

    if (showTrips) TripPickerSheet(onDismiss = { showTrips = false })
}

@Composable
private fun MoreRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().signCard().clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Theme.sign),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Theme.alpineDeep, modifier = Modifier.size(28.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
            Text(subtitle, fontSize = 15.sp, color = Theme.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Theme.muted)
    }
}

// MARK: - Missions

@Composable
fun MissionsScreen() {
    val store = LocalStore.current
    val haptics = LocalHapticFeedback.current
    var approving by remember { mutableStateOf<Mission?>(null) }
    val missions = AppData.missions

    Page(title = t("Oppdrag", "Missions"), actions = { StarBadge(store.stars) }) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    "${store.progress.missions.size} ${t("av", "of")} ${missions.size} " + t("oppdrag klare · 5 ⭐ hver", "missions done · 5 ⭐ each"),
                    fontSize = 15.sp, color = Theme.muted, modifier = Modifier.fillMaxWidth(),
                )
            }
            items(missions, key = { it.id }) { m ->
                val done = m.id in store.progress.missions
                Row(
                    Modifier.fillMaxWidth()
                        .signCard(fill = if (done) Theme.sign.copy(alpha = 0.3f) else Theme.surface)
                        .clickable {
                            // Completing a mission needs the parent code when approval is on and a code is set.
                            if (!done && store.requireApproval && store.pin.isNotEmpty()) {
                                approving = m
                            } else {
                                store.toggleMission(m.id)
                                if (!done) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(m.icon, fontSize = 28.sp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(m.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink,
                            textDecoration = if (done) TextDecoration.LineThrough else null)
                        Text(store.missionText(m), fontSize = 15.sp, color = Theme.muted)
                    }
                    Icon(
                        if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                        tint = if (done) Theme.good else Theme.muted, modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
    }

    approving?.let { m ->
        PinSheet(t("Godkjenn oppdrag", "Approve mission"), expected = store.pin, onDismiss = { approving = null }) {
            // Only ever marks the mission done (never un-does it) after a correct code.
            if (m.id !in store.progress.missions) {
                store.toggleMission(m.id)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }
}

// MARK: - Plates

@Composable
fun PlatesScreen() {
    val store = LocalStore.current
    val plates = AppData.plates
    val route = plates.filter { it.onRoute }
    val other = plates.filter { !it.onRoute }

    Page(title = t("Skiltjakt", "Sign hunt"), actions = { StarBadge(store.stars) }) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(t("Finn bilskilt fra disse landene. 2 ⭐ for hvert!", "Spot number plates from these countries. 2 ⭐ each!"),
                fontSize = 15.sp, color = Theme.muted)
            PlatesSection(t("På ruta vår", "On our route"), route)
            PlatesSection(t("Resten av Europa", "The rest of Europe"), other)
        }
    }
}

@Composable
private fun PlatesSection(title: String, plates: List<Plate>) {
    val store = LocalStore.current
    val haptics = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
        plates.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { p ->
                    val on = p.code in store.progress.plates
                    val fg = if (on) Theme.alpineDeep else Theme.ink
                    Column(
                        Modifier.weight(1f)
                            .signCard(fill = if (on) Theme.sign else Theme.surface)
                            .clickable {
                                store.togglePlate(p.code)
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(p.flag, fontSize = 34.sp)
                        Text(
                            p.code, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.Black,
                            modifier = Modifier.clip(CircleShape).background(Color.White, CircleShape)
                                .border(1.5.dp, Theme.outline, CircleShape).padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                        Text(p.country, fontSize = 11.sp, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// MARK: - Journal

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun JournalScreen() {
    val store = LocalStore.current
    val context = LocalContext.current
    var adding by remember { mutableStateOf(false) }
    val journal = store.progress.journal

    fun exportText(): String {
        val body = journal.reversed().joinToString("\n") {
            "${it.date}   ${it.country} ${it.mood}\n\n${it.text}\n\n----------------------------------------\n"
        }
        return t("Reisedagbok", "Travel diary") + " – Reisemester\n" + t("${store.playerName} sin reise til", "${store.playerName}'s trip to") +
            " ${store.activeTrip.to.name}\n========================================\n\n" + body
    }
    fun share() {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, exportText())
        }
        runCatching { context.startActivity(Intent.createChooser(send, null)) }
    }

    Page(
        title = t("Reisedagbok", "Travel diary"),
        actions = {
            if (journal.isNotEmpty()) {
                IconButton(onClick = { share() }) { Icon(Icons.Filled.Share, t("Del", "Share"), tint = Theme.alpine) }
            }
            IconButton(onClick = { adding = true }) { Icon(Icons.Filled.Edit, t("Ny side", "New page"), tint = Theme.alpine) }
        },
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (journal.isEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Book, null, tint = Theme.sign, modifier = Modifier.size(44.dp))
                        Text(t("Ingen sider ennå", "No pages yet"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                        Text(
                            t("Skriv om det morsomste du har sett i dag. 3 ⭐ per side!", "Write about the funniest thing you saw today. 3 ⭐ per page!"),
                            fontSize = 15.sp, color = Theme.muted, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            items(journal, key = { it.id }) { e ->
                var menu by remember { mutableStateOf(false) }
                Box {
                    Column(
                        Modifier.fillMaxWidth().signCard()
                            .combinedClickable(onClick = {}, onLongClick = { menu = true })
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${e.country} ${e.mood}", fontSize = 20.sp, color = Theme.ink, modifier = Modifier.weight(1f))
                            Text(e.date, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
                        }
                        Text(e.text, fontSize = 17.sp, color = Theme.ink)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(t("Slett", "Delete"), color = Theme.bad) },
                            leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Theme.bad) },
                            onClick = { menu = false; store.deleteJournal(e.id) },
                        )
                    }
                }
            }
        }
    }

    if (adding) NewJournalSheet(onDismiss = { adding = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewJournalSheet(onDismiss: () -> Unit) {
    val store = LocalStore.current
    val moods = listOf("😀", "😃", "😎", "🤩", "😴", "🤢", "🥱", "😍")
    val prompt = remember {
        listOf(
            t("Hva var det morsomste du så i dag?", "What was the funniest thing you saw today?"),
            t("Hvilket land likte du best så langt – og hvorfor?", "Which country have you liked best so far – and why?"),
            t("Hva spiste dere i dag?", "What did you eat today?"),
            t("Så du noe rart eller kult ut av vinduet?", "Did you see anything strange or cool out of the window?"),
            t("Hva gleder du deg mest til?", "What are you looking forward to most?"),
        ).random()
    }
    var text by remember { mutableStateOf("") }
    var mood by remember { mutableStateOf("😀") }
    var country by remember { mutableStateOf(store.routeCountries.firstOrNull()?.flag ?: "🇳🇴") }
    var countryMenu by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val trimmed = text.trim()

    Sheet(
        title = t("Ny side", "New page"),
        onDismiss = onDismiss,
        cancelLabel = t("Avbryt", "Cancel"),
        confirmLabel = t("Lagre", "Save"),
        confirmEnabled = trimmed.isNotEmpty(),
        onConfirm = {
            if (trimmed.isNotEmpty() && !saved) {
                saved = true
                store.addJournal(trimmed, mood, country)
                onDismiss()
            }
        },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MoreSectionHeader(t("Humør", "Mood"))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                moods.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = mood == m,
                        onClick = { mood = m },
                        shape = SegmentedButtonDefaults.itemShape(i, moods.size),
                        icon = {},
                    ) { Text(m, fontSize = 18.sp) }
                }
            }
            MoreSectionHeader(t("Land", "Country"))
            Box {
                val selected = store.routeCountries.firstOrNull { it.flag == country }
                Row(
                    Modifier.fillMaxWidth().signCard().clickable { countryMenu = true }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t("Land", "Country"), fontSize = 17.sp, color = Theme.ink, modifier = Modifier.weight(1f))
                    Text(selected?.let { "${it.flag} ${it.name}" } ?: country, fontSize = 17.sp, color = Theme.muted)
                    Icon(Icons.Filled.ArrowDropDown, null, tint = Theme.muted)
                }
                DropdownMenu(expanded = countryMenu, onDismissRequest = { countryMenu = false }) {
                    store.routeCountries.forEach { c ->
                        DropdownMenuItem(
                            text = { Text("${c.flag} ${c.name}") },
                            onClick = { country = c.flag; countryMenu = false },
                        )
                    }
                }
            }
            MoreSectionHeader(prompt)
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(Theme.radius),
                colors = parentFieldColors(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
            )
        }
    }
}

@Composable
private fun MoreSectionHeader(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp))
}

// MARK: - Trip picker

@Composable
fun TripPickerSheet(onDismiss: () -> Unit) {
    val store = LocalStore.current
    var building by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Trip?>(null) }

    Sheet(title = t("Bytt tur", "Switch trip"), onDismiss = onDismiss, confirmLabel = t("Lukk", "Close")) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { MoreSectionHeader(t("Velg tur", "Choose a trip").uppercase()) }
            items(store.trips, key = { it.id }) { trip ->
                Row(
                    Modifier.fillMaxWidth().signCard()
                        .clickable { store.setActiveTrip(trip.id); onDismiss() }
                        .padding(start = 14.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(trip.emoji, fontSize = 28.sp)
                    Column(Modifier.weight(1f)) {
                        Text(trip.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                        Text(trip.countryIds.mapNotNull { AppData.country(it)?.flag }.joinToString(""), fontSize = 15.sp, color = Theme.ink)
                    }
                    if (trip.id == store.activeTripId) Icon(Icons.Filled.CheckCircle, null, tint = Theme.good)
                    IconButton(onClick = { confirmDelete = trip }) {
                        Icon(Icons.Filled.Delete, t("Slett", "Delete"), tint = Theme.bad)
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).signCard().clickable { building = true }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.AddCircle, null, tint = Theme.alpine)
                    Text(t("Lag din egen tur", "Create your own trip"), fontSize = 17.sp, color = Theme.alpine)
                }
            }
        }
    }

    confirmDelete?.let { trip ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(t("Slett", "Delete") + " ${trip.emoji} ${trip.name}?") },
            confirmButton = {
                TextButton(onClick = { store.deleteTrip(trip.id); confirmDelete = null }) {
                    Text(t("Slett", "Delete"), color = Theme.bad, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(t("Avbryt", "Cancel"), color = Theme.alpine) }
            },
        )
    }

    if (building) {
        Dialog(
            onDismissRequest = { building = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            Box(Modifier.fillMaxSize().background(Theme.canvas).statusBarsPadding().imePadding()) {
                TripBuilderScreen(
                    isOnboarding = false,
                    onDone = { building = false; onDismiss() },
                    onCancel = { building = false },
                )
            }
        }
    }
}

// MARK: - Trip builder

/**
 * "Create trip" form. During onboarding there is no Cancel button. [onDone] runs after the
 * trip is saved; [onCancel] (defaults to [onDone]) runs when Cancel is tapped.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripBuilderScreen(isOnboarding: Boolean, onDone: () -> Unit, onCancel: () -> Unit = onDone) {
    val store = LocalStore.current
    val countries = remember { AppData.countries }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(listOf<String>()) }
    var mode by remember { mutableStateOf(TravelMode.CAR) }
    var modeMenu by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val valid = from.trim().isNotEmpty() && to.trim().isNotEmpty() && chosen.size >= 2

    fun save() {
        if (!valid || saved) return
        saved = true
        val f = from.trim()
        val dest = to.trim()
        val first = AppData.country(chosen.firstOrNull() ?: "")
        val last = AppData.country(chosen.lastOrNull() ?: "")
        val trip = Trip(
            id = "user-${System.currentTimeMillis() / 1000}",
            name = "$f → $dest",
            emoji = "🧭",
            from = Place(f, first?.centerLat ?: 0.0, first?.centerLon ?: 0.0),
            to = Place(dest, last?.centerLat ?: 0.0, last?.centerLon ?: 0.0),
            countryIds = chosen.toList(),
            goalStars = max(120, 140 + chosen.size * 20),
            builtIn = false,
            mode = mode,
        )
        store.addTrip(trip)
        onDone()
    }

    Column(Modifier.fillMaxSize().background(Theme.canvas)) {
        CenterAlignedTopAppBar(
            title = { Text(t("Lag tur", "Create trip"), fontWeight = FontWeight.Bold) },
            navigationIcon = {
                if (!isOnboarding) TextButton(onClick = onCancel) { Text(t("Avbryt", "Cancel"), color = Theme.alpine) }
            },
            actions = {
                TextButton(onClick = { save() }, enabled = valid) {
                    Text(t("Lagre", "Save"), fontWeight = FontWeight.Bold, color = if (valid) Theme.alpine else Theme.muted)
                }
            },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Theme.canvas, titleContentColor = Theme.ink),
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isOnboarding) {
                item {
                    Text(
                        t("Hvor skal dere? Lag din første tur – du kan legge til flere senere.", "Where are you headed? Create your first trip – you can add more later."),
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink,
                        modifier = Modifier.fillMaxWidth().signCard().padding(14.dp),
                    )
                }
            }
            item { MoreSectionHeader(t("Reisemåte", "How are you travelling?").uppercase()) }
            item {
                Box {
                    Row(
                        Modifier.fillMaxWidth().signCard().clickable { modeMenu = true }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(t("Reisemåte", "Travel mode"), fontSize = 17.sp, color = Theme.ink, modifier = Modifier.weight(1f))
                        Text("${mode.emoji} ${mode.label}", fontSize = 17.sp, color = Theme.muted)
                        Icon(Icons.Filled.ArrowDropDown, null, tint = Theme.muted)
                    }
                    DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                        TravelMode.entries.forEach { m ->
                            DropdownMenuItem(
                                text = { Text("${m.emoji} ${m.label}") },
                                trailingIcon = { if (m == mode) Icon(Icons.Filled.CheckCircle, null, tint = Theme.alpine) },
                                onClick = { mode = m; modeMenu = false },
                            )
                        }
                    }
                }
            }
            item { MoreSectionHeader(t("Reiserute", "Route").uppercase()) }
            item {
                OutlinedTextField(
                    value = from, onValueChange = { from = it },
                    placeholder = { Text(t("Fra (f.eks. Oslo)", "From (e.g. Oslo)")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(Theme.radius),
                    colors = parentFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                OutlinedTextField(
                    value = to, onValueChange = { to = it },
                    placeholder = { Text(t("Til (f.eks. Roma)", "To (e.g. Rome)")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(Theme.radius),
                    colors = parentFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item { MoreSectionHeader(t("Land i rekkefølge (trykk for å velge)", "Countries in order (tap to choose)").uppercase()) }
            items(countries, key = { it.id }) { c ->
                val index = chosen.indexOf(c.id)
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Theme.surface)
                        .clickable { chosen = if (index >= 0) chosen - c.id else chosen + c.id }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${c.flag} ${c.name}", fontSize = 17.sp, color = Theme.ink, modifier = Modifier.weight(1f))
                    if (index >= 0) {
                        Text("${index + 1}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.alpine,
                            modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
                    }
                }
            }
        }
    }
}

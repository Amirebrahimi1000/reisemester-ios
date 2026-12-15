package no.reisemester.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.reisemester.app.core.AppData
import no.reisemester.app.core.AppLanguage
import no.reisemester.app.core.GameStore
import no.reisemester.app.core.PrefsStore
import no.reisemester.app.core.Speaker
import no.reisemester.app.core.avatarChoices
import no.reisemester.app.core.t
import no.reisemester.app.screens.BadgeSeenStore
import no.reisemester.app.screens.BingoListScreen
import no.reisemester.app.screens.GamesScreen
import no.reisemester.app.screens.HomeScreen
import no.reisemester.app.screens.MoreScreen
import no.reisemester.app.screens.QuizListScreen
import no.reisemester.app.screens.TripBuilderScreen
import no.reisemester.app.ui.ConfettiOverlay
import no.reisemester.app.ui.LocalNav
import no.reisemester.app.ui.LocalPageVisible
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.MascotView
import no.reisemester.app.ui.Navigator
import no.reisemester.app.ui.ReisemesterTheme
import no.reisemester.app.ui.SignButton
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.ToastOverlay
import no.reisemester.app.ui.signCard

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppData.init(this)
        Speaker.init(this)
        BadgeSeenStore.init(this)
        val store = StoreHolder.get(this)
        setContent {
            ReisemesterTheme {
                CompositionLocalProvider(LocalStore provides store) { RootView() }
            }
        }
    }
}

/** One store per process, so a screen rotation never creates a second copy of the state. */
object StoreHolder {
    @Volatile private var store: GameStore? = null
    fun get(activity: ComponentActivity): GameStore = store ?: synchronized(this) {
        store ?: GameStore(PrefsStore(activity.applicationContext), activity.applicationContext.filesDir).also { store = it }
    }
}

@Composable
fun RootView() {
    val store = LocalStore.current
    Box(Modifier.fillMaxSize().background(Theme.canvas)) {
        key(store.language) {
            when {
                !store.hasSeenWelcome -> WelcomeView()
                store.playerName.isEmpty() -> IntroView()
                !store.hasTrips -> {
                    val nav = remember { Navigator() }
                    CompositionLocalProvider(LocalNav provides nav) {
                        Box(Modifier.safeDrawingPadding()) { TripBuilderScreen(isOnboarding = true, onDone = {}) }
                    }
                }
                else -> MainTabs()
            }
        }
        ConfettiOverlay(store.celebrateToken)
        ToastOverlay()
    }
}

private data class TabDef(val label: String, val icon: ImageVector, val root: @Composable () -> Unit)

@Composable
fun MainTabs() {
    val tabs = listOf(
        TabDef(t("Hjem", "Home"), Icons.Filled.Home) { HomeScreen() },
        TabDef("Bingo", Icons.Filled.ViewModule) { BingoListScreen() },
        TabDef("Quiz", Icons.Filled.Help) { QuizListScreen() },
        TabDef(t("Spill", "Games"), Icons.Filled.SportsEsports) { GamesScreen() },
        TabDef(t("Mer", "More"), Icons.Filled.MoreHoriz) { MoreScreen() },
    )
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val navs = remember { List(tabs.size) { Navigator() } }
    val nav = navs[selected]

    BackHandler(enabled = nav.canPop || selected != 0) {
        if (nav.canPop) nav.pop() else selected = 0
    }

    Column(Modifier.fillMaxSize().background(Theme.canvas)) {
        Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
            // Every tab and every page in its stack stays composed (like iOS), so a game
            // keeps its state when you switch tabs or open another page on top.
            // Only the top page of the selected tab is laid out and visible.
            tabs.forEachIndexed { i, tab ->
                val tabNav = navs[i]
                CompositionLocalProvider(LocalNav provides tabNav) {
                    KeepAlive(visible = i == selected && tabNav.stack.isEmpty()) { tab.root() }
                    tabNav.stack.forEachIndexed { depth, entry ->
                        key(entry) {
                            KeepAlive(visible = i == selected && depth == tabNav.stack.lastIndex) { entry.content() }
                        }
                    }
                }
            }
        }
        NavigationBar(containerColor = Theme.surface) {
            tabs.forEachIndexed { i, tab ->
                NavigationBarItem(
                    selected = i == selected,
                    onClick = { if (i == selected) navs[i].popToRoot() else selected = i },
                    icon = { Icon(tab.icon, null) },
                    label = { Text(tab.label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Theme.alpine, selectedTextColor = Theme.alpine,
                        indicatorColor = Theme.sign.copy(alpha = 0.35f),
                        unselectedIconColor = Theme.muted, unselectedTextColor = Theme.muted,
                    ),
                )
            }
        }
    }
}

/**
 * Keeps [content] composed (state and running effects survive) but only measures,
 * places and accepts touches when [visible].
 */
@Composable
private fun KeepAlive(visible: Boolean, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = { CompositionLocalProvider(LocalPageVisible provides visible, content = content) }, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        if (!visible) return@Layout layout(0, 0) {}
        val placeables = measurables.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) { placeables.forEach { it.place(0, 0) } }
    }
}

@Composable
fun IntroView() {
    val store = LocalStore.current
    var name by rememberSaveable { mutableStateOf("") }
    var avatar by rememberSaveable { mutableStateOf("🦊") }
    var age by rememberSaveable { mutableIntStateOf(9) }
    val valid = name.trim().isNotEmpty()
    fun start() {
        val n = name.trim()
        if (n.isNotEmpty()) {
            store.addMember(n, avatar, age)
            store.playerName = n
        }
    }
    Column(
        Modifier.fillMaxSize().background(Theme.canvas).safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.size(140.dp).clip(RoundedCornerShape(36.dp)).background(Theme.alpineDeep).padding(8.dp)
                .border(6.dp, Theme.sign, RoundedCornerShape(30.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.DirectionsCar, null, tint = Theme.sign, modifier = Modifier.size(72.dp)) }
        Text("Reisemester", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Theme.ink)
        Text(
            t("Spill og oppgaver for hele reisen – uansett hvor i Europa dere skal!", "Games and challenges for the whole journey – wherever in Europe you're heading!"),
            fontWeight = FontWeight.SemiBold, color = Theme.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 30.dp),
        )
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Hva heter du?", "What's your name?"), fontWeight = FontWeight.Bold, color = Theme.ink, fontSize = 17.sp)
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                placeholder = { Text(t("Navnet ditt", "Your name")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { start() }),
                shape = RoundedCornerShape(Theme.radius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Theme.surface, unfocusedContainerColor = Theme.surface,
                    focusedBorderColor = Theme.outline, unfocusedBorderColor = Theme.outline,
                    focusedTextColor = Theme.ink, unfocusedTextColor = Theme.ink,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp),
        ) {
            items(avatarChoices) { a ->
                val on = avatar == a
                Box(
                    Modifier.size(52.dp).clip(CircleShape)
                        .background(if (on) Theme.sign.copy(alpha = 0.6f) else Theme.surface, CircleShape)
                        .border(if (on) 3.dp else 1.5.dp, Theme.outline, CircleShape)
                        .clickableNoRipple { avatar = a },
                    contentAlignment = Alignment.Center,
                ) { Text(a, fontSize = 26.sp) }
            }
        }
        AgeStepper(age, onChange = { age = it }, modifier = Modifier.padding(horizontal = 24.dp))
        SignButton(t("Start reisen! 🎉", "Start the journey! 🎉"), enabled = valid, modifier = Modifier.padding(horizontal = 24.dp)) { start() }
        Spacer(Modifier.height(24.dp))
    }
}

/** "Alder: 9 år  [−][+]" (Stepper). Range 3…99. */
@Composable
fun AgeStepper(age: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier, range: IntRange = 3..99) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(t("Alder: $age år", "Age: $age years"), color = Theme.ink, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Row(Modifier.clip(CircleShape).background(Theme.muted.copy(alpha = 0.2f))) {
            IconButton(onClick = { if (age > range.first) onChange(age - 1) }, enabled = age > range.first) {
                Icon(Icons.Filled.Remove, t("Mindre", "Less"), tint = Theme.ink)
            }
            IconButton(onClick = { if (age < range.last) onChange(age + 1) }, enabled = age < range.last) {
                Icon(Icons.Filled.Add, t("Mer", "More"), tint = Theme.ink)
            }
        }
    }
}

@Composable
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(
        Modifier.clickable(
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            indication = null, onClick = onClick,
        )
    )

/** Landing page shown once, before the profile and the first "Create trip" screen. */
@Composable
fun WelcomeView() {
    val store = LocalStore.current
    Column(
        Modifier.fillMaxSize().background(Theme.canvas).safeDrawingPadding().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        MascotView(size = 120.dp)
        Text("Reisemester", fontSize = 42.sp, fontWeight = FontWeight.Black, color = Theme.ink)
        Text(
            t("Spill, quiz og oppdrag for hele familiens reise – helt uten nett.", "Games, quiz and challenges for the whole family's journey – completely offline."),
            fontWeight = FontWeight.SemiBold, color = Theme.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp),
        )
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Feature("🎯", t("Reisebingo og quiz", "Travel bingo and quiz"), t("Finn ting på veien og svar på spørsmål om Europa.", "Spot things on the way and answer questions about Europe."))
            Feature("⭐", t("Stjerner for hele familien", "Stars for the whole family"), t("Fotojakt, pauseaktiviteter og belønninger i appen.", "Photo hunts, break activities and rewards in the app."))
            Feature("🧭", t("Lag deres egen tur", "Create your own trip"), t("Velg reisemåte og land – appen fylles med innhold for akkurat deres rute.", "Pick how you travel and your countries – the app fills with content for your exact route."))
        }
        Column(Modifier.padding(horizontal = 24.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Språk · Language", "Language · Språk"), fontWeight = FontWeight.Bold, color = Theme.ink, fontSize = 17.sp)
            LanguagePicker(store.language) { store.language = it }
        }
        SignButton(t("Kom i gang", "Get started"), modifier = Modifier.padding(horizontal = 24.dp)) { store.hasSeenWelcome = true }
        Text(t("Ingen konto. Alt lagres på denne telefonen.", "No account needed. Everything is saved on this phone."),
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
        Spacer(Modifier.height(24.dp))
    }
}

/** Two-option segmented picker for the app language. */
@Composable
fun LanguagePicker(selected: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Theme.muted.copy(alpha = 0.18f)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        AppLanguage.entries.forEach { l ->
            val on = selected == l
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(if (on) Theme.surface else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { onSelect(l) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(l.label, color = Theme.ink, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
        }
    }
}

@Composable
private fun Feature(emoji: String, title: String, sub: String) {
    Row(
        Modifier.fillMaxWidth().signCard().padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Theme.sign.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 26.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, color = Theme.ink, fontSize = 17.sp)
            Text(sub, color = Theme.muted, fontSize = 15.sp)
        }
    }
}


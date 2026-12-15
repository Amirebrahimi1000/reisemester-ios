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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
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
import no.reisemester.app.ui.DraftAvatarBubble
import no.reisemester.app.ui.ProfileDraft
import no.reisemester.app.ui.ProfilePhotoButtons
import no.reisemester.app.ui.writeDraftAsProfilePhoto
import no.reisemester.app.core.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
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
        // A fresh start (not a restore after the system closed the app): no start-page draft photo is in use.
        if (savedInstanceState == null) ProfileDraft.clearAll(this)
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
    // Lives above key(store.language), so switching language on the start page keeps what was typed.
    var draftName by rememberSaveable { mutableStateOf("") }
    var draftAvatar by rememberSaveable { mutableStateOf("🦊") }
    var draftAge by rememberSaveable { mutableIntStateOf(9) }
    // The chosen photo is kept as a file in the cache folder (already 512 × 512 JPEG) and only its
    // path is held here: bytes don't belong in a Bundle, but a path does, so the photo survives a
    // language switch, rotation and the system closing the app while the camera is open.
    var draftPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize().background(Theme.canvas)) {
        key(store.language) {
            when {
                store.playerName.isEmpty() -> StartView(
                    name = draftName, onName = { draftName = it },
                    avatar = draftAvatar, onAvatar = { draftAvatar = it },
                    age = draftAge, onAge = { draftAge = it },
                    photo = draftPhoto, onPhoto = { draftPhoto = it },
                )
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

/** The one page shown the first time the app opens: language, name, profile picture and age. */
@Composable
fun StartView(
    name: String, onName: (String) -> Unit,
    avatar: String, onAvatar: (String) -> Unit,
    age: Int, onAge: (Int) -> Unit,
    photo: String?, onPhoto: (String?) -> Unit,
) {
    val store = LocalStore.current
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val valid = name.trim().isNotEmpty() && !saving

    fun start() {
        if (saving) return
        val draft = photo
        if (draft == null) {
            store.completeOnboarding(name, avatar, age)
            return
        }
        saving = true
        scope.launch {
            val app = context.applicationContext
            val memberId = UUID.randomUUID().toString()
            var file: String? = null
            try {
                // Write the photo off the main thread, then create the player on the main thread.
                withContext(Dispatchers.IO) { file = writeDraftAsProfilePhoto(app, store, memberId, draft) }
                val ok = store.completeOnboardingWithPhotoFile(memberId, name, avatar, age, file)
                if (ok && file == null) {
                    store.toast = Toast(t("Klarte ikke å lagre bildet. Du kan legge det til senere.", "Couldn't save the photo. You can add it later."))
                }
                file = null // now owned by the player (or already discarded)
                if (ok) { ProfileDraft.delete(app, draft); onPhoto(null) }
            } finally {
                file?.let { store.discardProfilePhoto(it) }
                saving = false
            }
        }
    }
    Column(
        Modifier.fillMaxSize().background(Theme.canvas).safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        DraftAvatarBubble(avatar, photo, size = 110.dp)
        Text("Reisemester", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Theme.ink)
        Text(
            t("Spill, quiz og oppdrag for hele familiens reise – helt uten nett.", "Games, quiz and challenges for the whole family's journey – completely offline."),
            fontWeight = FontWeight.SemiBold, color = Theme.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp),
        )
        StartSection(t("Språk · Language", "Language · Språk")) {
            LanguagePicker(store.language) { store.language = it }
        }
        StartSection(t("Hva heter du?", "What's your name?")) {
            OutlinedTextField(
                value = name, onValueChange = onName,
                placeholder = { Text(t("Navnet ditt", "Your name")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                shape = RoundedCornerShape(Theme.radius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Theme.surface, unfocusedContainerColor = Theme.surface,
                    focusedBorderColor = Theme.outline, unfocusedBorderColor = Theme.outline,
                    focusedTextColor = Theme.ink, unfocusedTextColor = Theme.ink,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        StartSection(t("Velg profilbilde", "Choose your profile picture")) {
            avatarChoices.chunked(5).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { a ->
                        val on = avatar == a
                        Box(
                            Modifier.weight(1f).height(56.dp).clip(CircleShape)
                                .background(if (on) Theme.sign.copy(alpha = 0.6f) else Theme.surface, CircleShape)
                                .border(if (on) 3.dp else 1.5.dp, Theme.outline, CircleShape)
                                .selectable(selected = on, role = Role.RadioButton) { onAvatar(a) },
                            contentAlignment = Alignment.Center,
                        ) { Text(a, fontSize = 26.sp) }
                    }
                }
            }
            ProfilePhotoButtons(
                hasPhoto = photo != null,
                onPicked = { onPhoto(it) },
                onRemove = { ProfileDraft.delete(context.applicationContext, photo); onPhoto(null) },
            )
        }
        StartSection(t("Hvor gammel er du?", "How old are you?")) {
            AgeStepper(age, onChange = onAge)
            Text(t("Alderen gjør poengtavla rettferdig mellom store og små.", "Age keeps the leaderboard fair between big and small."),
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
        }
        SignButton(t("Start reisen! 🎉", "Start the journey! 🎉"), enabled = valid, modifier = Modifier.padding(horizontal = 24.dp)) {
            start()
        }
        Text(t("Ingen konto. Alt lagres på denne telefonen.", "No account needed. Everything is saved on this phone."),
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StartSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontWeight = FontWeight.Bold, color = Theme.ink, fontSize = 17.sp)
        content()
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

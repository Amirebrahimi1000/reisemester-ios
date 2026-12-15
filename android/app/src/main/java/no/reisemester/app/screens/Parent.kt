package no.reisemester.app.screens

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.reisemester.app.core.Reward
import no.reisemester.app.core.t
import no.reisemester.app.ui.AvatarBubble
import no.reisemester.app.ui.MemberAvatarInline
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.Sheet
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard
import java.util.UUID
import kotlin.math.PI
import kotlin.math.sin

// MARK: - PIN

/**
 * Four-digit parent code pad. [expected] == null means "choose a new PIN" (entered twice).
 * On success the sheet is dismissed first, then [onSuccess] is called with the code —
 * the same order as the iPhone app. [onSuccess] is never called without a matching code.
 */
@Composable
fun PinSheet(title: String, expected: String?, onDismiss: () -> Unit, onSuccess: (String) -> Unit) {
    var entry by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var shake by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    val shakeAnim = remember { Animatable(0f) }
    val view = LocalView.current

    LaunchedEffect(shake) {
        if (shake == 0) return@LaunchedEffect
        // Error haptic (.sensoryFeedback(.error)).
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT
        else HapticFeedbackConstants.LONG_PRESS
        view.performHapticFeedback(constant)
        shakeAnim.animateTo(shake.toFloat(), tween(350))
    }

    val prompt = when {
        expected != null -> t("Skriv inn foreldrekoden", "Enter the parent code")
        first.isEmpty() -> t("Velg en kode på 4 siffer", "Choose a 4-digit code")
        else -> t("Skriv koden en gang til", "Enter the code again")
    }

    fun succeed(code: String) {
        if (finished) return
        finished = true
        onDismiss()
        onSuccess(code)
    }

    fun press(k: String) {
        if (finished) return
        message = ""
        if (k == "⌫") {
            if (entry.isNotEmpty()) entry = entry.dropLast(1)
            return
        }
        if (entry.length >= 4) return
        entry += k
        if (entry.length != 4) return
        if (expected != null) {
            if (entry == expected) succeed(entry)
            else { entry = ""; message = t("Feil kode", "Wrong code"); shake += 1 }
        } else if (first.isEmpty()) {
            first = entry; entry = ""
        } else if (first == entry) {
            succeed(entry)
        } else {
            first = ""; entry = ""; message = t("Kodene var ikke like. Prøv igjen.", "The codes didn't match. Try again."); shake += 1
        }
    }

    Sheet(title = title, onDismiss = onDismiss, cancelLabel = t("Avbryt", "Cancel")) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Spacer(Modifier.height(16.dp))
            Icon(Icons.Filled.Lock, null, tint = Theme.alpine, modifier = Modifier.size(40.dp))
            Text(prompt, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Theme.ink, textAlign = TextAlign.Center)
            val dx = (10.0 * sin(shakeAnim.value * PI * 3)).toFloat()
            Row(Modifier.offset(x = dx.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { i ->
                    Box(
                        Modifier.size(18.dp).clip(CircleShape)
                            .background(if (i < entry.length) Theme.alpine else Color.Transparent, CircleShape)
                            .border(2.dp, Theme.outline, CircleShape)
                    )
                }
            }
            Text(message, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Theme.bad, modifier = Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "⌫")).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { k ->
                            if (k.isEmpty()) {
                                Spacer(Modifier.width(76.dp).height(56.dp))
                            } else {
                                Box(
                                    Modifier.width(76.dp).height(56.dp).signCard().clickable { press(k) },
                                    contentAlignment = Alignment.Center,
                                ) { Text(k, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Theme.ink) }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// MARK: - Rewards (kids)

@Composable
fun RewardsScreen() {
    val store = LocalStore.current
    var gate by remember { mutableStateOf(false) }
    var createPin by remember { mutableStateOf(false) }
    var showPanel by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Reward?>(null) }
    val m = store.activeMember

    fun confirm(r: Reward) {
        // With no PIN set, redeem straight away. store.redeem refuses if the balance is too low.
        if (store.pin.isEmpty()) store.activeMember?.let { store.redeem(r, it) } else pending = r
    }
    fun open() { if (store.pin.isEmpty()) createPin = true else gate = true }

    Page(
        title = t("Belønninger", "Rewards"),
        actions = {
            TextButton(onClick = { open() }) {
                Icon(Icons.Filled.Lock, null, tint = Theme.alpine, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(t("Foreldre", "Parents"), color = Theme.alpine, fontWeight = FontWeight.SemiBold)
            }
        },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (m != null) {
                Row(
                    Modifier.fillMaxWidth().signCard().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AvatarBubble(m, size = 60.dp)
                    Column {
                        Text(t("${m.name} har", "${m.name} has"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${store.balance(m)}", fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink)
                            Icon(Icons.Filled.Star, null, tint = Theme.sign)
                        }
                    }
                }
            }
            Text(t("Bytt stjerner mot belønninger. En voksen godkjenner med kode.", "Swap stars for rewards. A grown-up approves with a code."), fontSize = 15.sp, color = Theme.muted,
                modifier = Modifier.fillMaxWidth())
            if (store.rewards.isEmpty()) {
                Text(t("Ingen belønninger ennå. Be en voksen legge til noen i foreldrepanelet.", "No rewards yet. Ask a grown-up to add some in the parent panel."), fontSize = 15.sp, color = Theme.muted,
                    modifier = Modifier.padding(20.dp))
            }
            store.rewards.forEach { r ->
                val can = (m?.let { store.balance(it) } ?: 0) >= r.cost
                Row(
                    Modifier.fillMaxWidth().signCard().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(r.emoji, fontSize = 36.sp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(r.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${r.cost}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.muted)
                            Icon(Icons.Filled.Star, null, tint = Theme.sign, modifier = Modifier.size(16.dp))
                        }
                    }
                    Button(
                        onClick = { confirm(r) },
                        enabled = can,
                        colors = ButtonDefaults.buttonColors(containerColor = Theme.alpine, contentColor = Color.White),
                    ) { Text(if (can) t("Løs inn", "Redeem") else t("For få ⭐", "Not enough ⭐"), fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                }
            }
            if (store.redemptions.isNotEmpty()) {
                Text(t("Innløst", "Redeemed"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                store.redemptions.take(8).forEach { h ->
                    val who = store.members.firstOrNull { it.id == h.memberId }
                    Row(Modifier.fillMaxWidth().signCard().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${h.emoji} ${h.rewardTitle}", fontSize = 15.sp, color = Theme.ink, modifier = Modifier.weight(1f))
                        if (who != null) MemberAvatarInline(who, size = 22.dp, emojiSize = 15.sp)
                        Text(" −${h.cost} ⭐", fontSize = 15.sp, color = Theme.muted)
                    }
                }
            }
        }
    }

    if (gate) {
        PinSheet(t("Foreldrepanel", "Parent panel"), expected = store.pin, onDismiss = { gate = false }) { showPanel = true }
    }
    if (createPin) {
        PinSheet(t("Ny foreldrekode", "New parent code"), expected = null, onDismiss = { createPin = false }) { code ->
            store.pin = code
            showPanel = true
        }
    }
    if (showPanel) ParentPanelSheet(onDismiss = { showPanel = false })
    pending?.let { r ->
        PinSheet(t("Godkjenn", "Approve"), expected = store.pin, onDismiss = { pending = null }) {
            store.activeMember?.let { store.redeem(r, it) }
        }
    }
}

// MARK: - Parent panel

@Composable
fun ParentPanelSheet(onDismiss: () -> Unit) {
    val store = LocalStore.current
    var editing by remember { mutableStateOf<Reward?>(null) }
    var adding by remember { mutableStateOf(false) }
    var changePin by remember { mutableStateOf(false) }

    Sheet(title = t("Foreldrepanel", "Parent panel"), onDismiss = onDismiss, confirmLabel = t("Ferdig", "Done")) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.fillMaxWidth().signCard().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Oppdrag må godkjennes med kode", "Missions need approval with a code"), fontSize = 17.sp, color = Theme.ink, modifier = Modifier.weight(1f))
                    Switch(
                        checked = store.requireApproval,
                        onCheckedChange = { store.requireApproval = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Theme.good),
                    )
                }
            }
            Text(t("Når dette er på, må en voksen skrive koden før et oppdrag blir regnet som gjort.", "When this is on, a grown-up must enter the code before a mission counts as done."),
                fontSize = 13.sp, color = Theme.muted, modifier = Modifier.padding(horizontal = 4.dp))

            ParentSectionHeader(t("Stjernesaldo", "Star balance"))
            Column(Modifier.fillMaxWidth().signCard()) {
                store.members.forEach { m ->
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MemberAvatarInline(m, size = 26.dp, emojiSize = 17.sp)
                        Text(m.name, fontSize = 17.sp, color = Theme.ink, modifier = Modifier.weight(1f))
                        Text("${store.balance(m)} ⭐", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
                    }
                }
            }

            ParentSectionHeader(t("Belønninger", "Rewards"))
            Column(Modifier.fillMaxWidth().signCard()) {
                store.rewards.forEach { r ->
                    Row(
                        Modifier.fillMaxWidth().clickable { editing = r }.padding(start = 14.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${r.emoji} ${r.title}", fontSize = 17.sp, color = Theme.ink, modifier = Modifier.weight(1f))
                        Text("${r.cost} ⭐", fontSize = 17.sp, color = Theme.muted)
                        IconButton(onClick = { store.rewards = store.rewards.filterNot { it.id == r.id } }) {
                            Icon(Icons.Filled.Delete, t("Slett", "Delete"), tint = Theme.bad)
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clickable { adding = true }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.AddCircle, null, tint = Theme.alpine)
                    Text(t("Ny belønning", "New reward"), fontSize = 17.sp, color = Theme.alpine)
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().signCard().clickable { changePin = true }.padding(14.dp)) {
                Text(t("Bytt foreldrekode", "Change parent code"), fontSize = 17.sp, color = Theme.alpine)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (adding) RewardEditorSheet(reward = null, onDismiss = { adding = false })
    editing?.let { r -> RewardEditorSheet(reward = r, onDismiss = { editing = null }) }
    if (changePin) {
        PinSheet(t("Ny foreldrekode", "New parent code"), expected = null, onDismiss = { changePin = false }) { store.pin = it }
    }
}

@Composable
private fun ParentSectionHeader(text: String) {
    Text(text.uppercase(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp))
}

@Composable
fun RewardEditorSheet(reward: Reward?, onDismiss: () -> Unit) {
    val store = LocalStore.current
    var title by remember { mutableStateOf(reward?.title ?: "") }
    var emoji by remember { mutableStateOf(reward?.emoji ?: "🎁") }
    var cost by remember { mutableIntStateOf(reward?.cost ?: 30) }
    val emojis = listOf("🍦", "🎵", "🍬", "🎮", "🍕", "📺", "🎁", "⏰", "🧸", "🎈")
    val valid = title.trim().isNotEmpty()

    Sheet(
        title = if (reward == null) t("Ny belønning", "New reward") else t("Rediger", "Edit"),
        onDismiss = onDismiss,
        cancelLabel = t("Avbryt", "Cancel"),
        confirmLabel = t("Lagre", "Save"),
        confirmEnabled = valid,
        onConfirm = {
            val trimmed = title.trim()
            if (trimmed.isNotEmpty()) {
                val i = reward?.let { r -> store.rewards.indexOfFirst { it.id == r.id } } ?: -1
                store.rewards = if (reward != null && i >= 0) {
                    store.rewards.toMutableList().also { it[i] = Reward(reward.id, emoji, trimmed, cost) }
                } else {
                    store.rewards + Reward(UUID.randomUUID().toString(), emoji, trimmed, cost)
                }
                onDismiss()
            }
        },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ParentSectionHeader(t("Hva får de?", "What do they get?"))
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                placeholder = { Text(t("F.eks. Is ved neste stopp", "E.g. Ice cream at the next stop")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(Theme.radius),
                colors = parentFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            ParentSectionHeader(t("Symbol", "Symbol"))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                emojis.forEach { e ->
                    Box(
                        Modifier.clip(CircleShape)
                            .background(if (emoji == e) Theme.sign.copy(alpha = 0.5f) else Color.Transparent, CircleShape)
                            .clickable { emoji = e }
                            .padding(6.dp),
                    ) { Text(e, fontSize = 28.sp) }
                }
            }
            ParentSectionHeader(t("Pris", "Price"))
            Row(Modifier.fillMaxWidth().signCard().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("$cost stjerner", "$cost stars"), fontSize = 17.sp, color = Theme.ink, modifier = Modifier.weight(1f))
                Row(Modifier.clip(CircleShape).background(Theme.muted.copy(alpha = 0.2f))) {
                    IconButton(onClick = { if (cost > 5) cost = maxOf(5, cost - 5) }, enabled = cost > 5) {
                        Icon(Icons.Filled.Remove, t("Mindre", "Less"), tint = Theme.ink)
                    }
                    IconButton(onClick = { if (cost < 500) cost = minOf(500, cost + 5) }, enabled = cost < 500) {
                        Icon(Icons.Filled.Add, t("Mer", "More"), tint = Theme.ink)
                    }
                }
            }
        }
    }
}

@Composable
internal fun parentFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Theme.surface, unfocusedContainerColor = Theme.surface,
    focusedBorderColor = Theme.outline, unfocusedBorderColor = Theme.outline,
    focusedTextColor = Theme.ink, unfocusedTextColor = Theme.ink,
)

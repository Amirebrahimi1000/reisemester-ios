package no.reisemester.app.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.reisemester.app.AgeStepper
import no.reisemester.app.core.FamilyMember
import no.reisemester.app.core.Lang
import no.reisemester.app.core.Standing
import no.reisemester.app.core.avatarChoices
import no.reisemester.app.core.t
import no.reisemester.app.ui.AvatarBubble
import no.reisemester.app.ui.ProfileDraft
import no.reisemester.app.ui.ProfilePhotoButtons
import no.reisemester.app.ui.writeDraftAsProfilePhoto
import no.reisemester.app.core.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.MascotView
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.Sheet
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard
import java.text.NumberFormat
import kotlin.math.max

// MARK: - Who plays

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WhoPlaysSheet(onDismiss: () -> Unit) {
    val store = LocalStore.current
    var editing by remember { mutableStateOf<FamilyMember?>(null) }
    var adding by remember { mutableStateOf(false) }
    val palette = Theme.palette
    val outline = Theme.outline

    Sheet(title = t("Hvem spiller?", "Who's playing?"), onDismiss = onDismiss, confirmLabel = t("Ferdig", "Done")) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(100.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(t("Hvem spiller nå? Stjernene du tjener teller på ditt lag.", "Who's playing now? The stars you earn count for your team."),
                    fontSize = 15.sp, color = Theme.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp))
            }
            itemsIndexed(store.members, key = { _, m -> m.id }) { i, m ->
                val on = store.activeMember?.id == m.id
                var menu by remember { mutableStateOf(false) }
                Box {
                    Column(
                        Modifier.fillMaxWidth()
                            .signCard(fill = if (on) Theme.sign.copy(alpha = 0.3f) else Theme.surface)
                            .combinedClickable(
                                onClick = { store.activeMemberId = m.id; onDismiss() },
                                onLongClick = { menu = true },
                            )
                            .padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AvatarBubble(m, size = 68.dp, tint = palette[i % palette.size])
                        Text(m.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (m.isAdult) t("Voksen", "Grown-up") else t("${m.age} år", "${m.age} yrs"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(t("Rediger", "Edit")) },
                            leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { menu = false; editing = m },
                        )
                        if (store.members.size > 1) {
                            DropdownMenuItem(
                                text = { Text(t("Slett", "Delete"), color = Theme.bad) },
                                leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Theme.bad) },
                                onClick = { menu = false; store.deleteMember(m.id) },
                            )
                        }
                    }
                }
            }
            item {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Theme.radius)).clickable { adding = true }.padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.size(68.dp).clip(CircleShape).background(Theme.surface, CircleShape)
                            .drawBehind {
                                val w = 2.dp.toPx()
                                drawCircle(
                                    color = outline, radius = size.minDimension / 2 - w / 2,
                                    style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Add, null, tint = Theme.alpine, modifier = Modifier.size(32.dp)) }
                    Text(t("Ny spiller", "New player"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(t("Hold inne på en spiller for å endre eller slette.", "Press and hold a player to edit or delete."), fontSize = 12.sp, color = Theme.muted,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    if (adding) MemberEditorSheet(member = null, onDismiss = { adding = false })
    editing?.let { m -> MemberEditorSheet(member = m, onDismiss = { editing = null }) }
}

@Composable
fun MemberEditorSheet(member: FamilyMember?, onDismiss: () -> Unit) {
    val store = LocalStore.current
    var name by remember { mutableStateOf(member?.name ?: "") }
    var avatar by remember {
        mutableStateOf(member?.avatar ?: (avatarChoices.firstOrNull { a -> store.members.none { it.avatar == a } } ?: "🦊"))
    }
    var age by remember { mutableIntStateOf(member?.age ?: 9) }
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    // Photo choice, applied only on "Lagre": a new draft file (already 512 × 512), or removing the saved photo.
    var draftPhoto by remember { mutableStateOf<String?>(null) }
    var removePhoto by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val memberId = remember { member?.id ?: UUID.randomUUID().toString() }
    val live = store.members.firstOrNull { it.id == memberId }
    val savedPhoto = live?.let { store.photoFile(it) }?.takeIf { !removePhoto }
    val valid = name.trim().isNotEmpty() && !saving

    /** Main thread: saves name/avatar/age and the photo choice in one go. */
    fun commit(n: String, photoFile: String?) {
        if (member != null) store.updateMember(member.copy(name = n, avatar = avatar, age = age))
        else store.addMember(n, avatar, age, id = memberId)
        if (photoFile != null) store.applyMemberPhoto(memberId, photoFile)
        else if (removePhoto) store.removeMemberPhoto(memberId)
    }

    Sheet(
        title = if (member == null) t("Ny spiller", "New player") else t("Rediger", "Edit"),
        onDismiss = onDismiss,
        cancelLabel = t("Avbryt", "Cancel"),
        confirmLabel = t("Lagre", "Save"),
        confirmEnabled = valid,
        onConfirm = {
            val n = name.trim()
            val draft = draftPhoto
            if (n.isNotEmpty() && !saving) {
                if (draft == null) {
                    commit(n, null)
                    onDismiss()
                } else {
                    saving = true
                    scope.launch {
                        var file: String? = null
                        try {
                            // Write the file off the main thread; apply it on the main thread.
                            withContext(Dispatchers.IO) { file = writeDraftAsProfilePhoto(app, store, memberId, draft) }
                            if (file == null) {
                                store.toast = Toast(t("Klarte ikke å lagre bildet. Du kan legge det til senere.", "Couldn't save the photo. You can add it later."))
                            }
                            commit(n, file)
                            file = null // owned by the player now (or discarded by the store)
                            ProfileDraft.delete(app, draft)
                            onDismiss()
                        } finally {
                            // Cancelled (sheet closed) before the player was updated: leave nothing behind.
                            file?.let { store.discardProfilePhoto(it) }
                            saving = false
                        }
                    }
                }
            }
        },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FamilySectionHeader(t("Navn", "Name"))
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                placeholder = { Text(t("Navn", "Name")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(Theme.radius),
                colors = parentFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            FamilySectionHeader(t("Figur", "Character"))
            Column(Modifier.fillMaxWidth().signCard().padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AvatarBubble(avatar, size = 84.dp, photo = draftPhoto?.let { File(it) } ?: savedPhoto)
                }
                avatarChoices.chunked(5).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { a ->
                            val on = avatar == a
                            Box(
                                Modifier.size(52.dp).clip(CircleShape)
                                    .background(if (on) Theme.sign.copy(alpha = 0.5f) else Color.Transparent, CircleShape)
                                    .border(2.dp, if (on) Theme.outline else Color.Transparent, CircleShape)
                                    .clickable { avatar = a },
                                contentAlignment = Alignment.Center,
                            ) { Text(a, fontSize = 28.sp) }
                        }
                    }
                }
                ProfilePhotoButtons(
                    hasPhoto = draftPhoto != null || savedPhoto != null,
                    onPicked = { path -> ProfileDraft.delete(app, draftPhoto); draftPhoto = path; removePhoto = false },
                    onRemove = { ProfileDraft.delete(app, draftPhoto); draftPhoto = null; removePhoto = true },
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().signCard().padding(horizontal = 14.dp, vertical = 6.dp)) {
                AgeStepper(age, onChange = { age = it })
            }
            Text(
                if (age >= 18) t("Spiller på de voksnes lag.", "Plays on the grown-ups' team.") else t("Spiller på barnas lag. Yngre spillere får litt bonuspoeng på poengtavla, så alle har like sjanse.", "Plays on the kids' team. Younger players get a few bonus points on the scoreboard, so everyone has a fair chance."),
                fontSize = 13.sp, color = Theme.muted, modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun FamilySectionHeader(text: String) {
    Text(text.uppercase(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp))
}

// MARK: - Scoreboard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardScreen() {
    val store = LocalStore.current
    var today by remember { mutableStateOf(true) }
    var showWho by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    val rows = store.standings(today)
    val top = rows.firstOrNull()
    val palette = Theme.palette
    fun tint(m: FamilyMember): Color {
        val i = store.members.indexOfFirst { it.id == m.id }.coerceAtLeast(0)
        return palette[i % palette.size]
    }
    val factorFormat = remember {
        NumberFormat.getNumberInstance(Lang.locale).apply { minimumFractionDigits = 0; maximumFractionDigits = 1 }
    }

    Page(
        title = t("Poengtavle", "Leaderboard"),
        actions = {
            IconButton(onClick = { showShare = true }) { Icon(Icons.Filled.Share, t("Del", "Share"), tint = Theme.alpine) }
            IconButton(onClick = { showWho = true }) { Icon(Icons.Filled.People, t("Spillere", "Players"), tint = Theme.alpine) }
        },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(true to t("I dag", "Today"), false to t("Totalt", "Total")).forEachIndexed { i, (value, label) ->
                    SegmentedButton(
                        selected = today == value,
                        onClick = { today = value },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                    ) { Text(label) }
                }
            }

            LeaderboardWinnerCard(top, today)
            LeaderboardTeamCard(today)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEachIndexed { i, r ->
                    Row(
                        Modifier.fillMaxWidth().signCard().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val medal = when {
                            i == 0 && r.fair > 0 -> "🥇"
                            i == 1 && r.fair > 0 -> "🥈"
                            i == 2 && r.fair > 0 -> "🥉"
                            else -> "${i + 1}"
                        }
                        Text(medal, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink,
                            textAlign = TextAlign.Center, modifier = Modifier.width(32.dp))
                        AvatarBubble(r.member, size = 44.dp, tint = tint(r.member))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(r.member.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                            val team = if (r.member.isAdult) t("Voksne", "Grown-ups") else t("Barna", "Kids")
                            Text(r.deviceName?.let { "$team · 📱 $it" } ?: team, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("${r.fair}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink)
                                Icon(Icons.Filled.Star, null, tint = Theme.sign, modifier = Modifier.size(18.dp))
                            }
                            if (r.member.factor > 1) {
                                Text("${r.raw} × ${factorFormat.format(r.member.factor)}", fontSize = 11.sp, color = Theme.muted)
                            }
                        }
                    }
                }
            }
            Text(
                t("Rettferdige poeng: under 7 år ×1,6 · 7–9 år ×1,3 · 10–12 år ×1,1. Lagene sammenlignes på snitt per spiller.", "Fair points: under 7 ×1.6 · ages 7–9 ×1.3 · ages 10–12 ×1.1. Teams are compared by average per player."),
                fontSize = 12.sp, color = Theme.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showWho) WhoPlaysSheet(onDismiss = { showWho = false })
    if (showShare) ShareLeaderboardSheet(onDismiss = { showShare = false })
}

@Composable
private fun LeaderboardWinnerCard(top: Standing?, today: Boolean) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(Theme.sign, Color(1f, 0.82f, 0.35f))), shape)
            .border(2.dp, Theme.fixedInk, shape)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (top != null && top.fair > 0) {
            Text(if (today) t("🏆 Dagens vinner", "🏆 Today's winner") else t("🏆 Størst totalt", "🏆 Top overall"), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Theme.fixedInk)
            AvatarBubble(top.member, size = 84.dp, tint = Color.White)
            Text(top.member.name, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Theme.fixedInk)
            Text("${top.fair} ⭐", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Theme.fixedInk)
        } else {
            MascotView(size = 64.dp)
            Text(t("Ingen poeng ennå", "No points yet"), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Theme.fixedInk)
            Text(if (today) t("Spill noe, så dukker dagens vinner opp her!", "Play something and today's winner will show up here!") else t("Spill noe sammen for å komme i gang!", "Play something together to get started!"),
                fontSize = 15.sp, color = Theme.fixedInk, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun LeaderboardTeamCard(today: Boolean) {
    val store = LocalStore.current
    val kids = store.teamAverage(adults = false, today = today)
    val adults = store.teamAverage(adults = true, today = today)
    if (kids.count == 0 || adults.count == 0) return
    val total = max(kids.avg + adults.avg, 1.0)
    val leader = when {
        kids.avg == adults.avg -> t("Uavgjort!", "It's a tie!")
        kids.avg > adults.avg -> t("Barna leder! 🎉", "The kids are winning! 🎉")
        else -> t("De voksne leder! 💪", "The grown-ups are winning! 💪")
    }
    val avgFormat = remember { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 0 } }
    Column(
        Modifier.fillMaxWidth().signCard().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(t("Barna mot de voksne", "Kids vs. grown-ups"), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink)
        BoxWithConstraints(Modifier.fillMaxWidth().height(22.dp)) {
            val kidsWidth = (maxWidth * (kids.avg / total).toFloat()).coerceAtLeast(24.dp).coerceAtMost(maxWidth)
            Row(
                Modifier.fillMaxSize().clip(CircleShape).border(2.dp, Theme.outline, CircleShape),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(Modifier.width(kidsWidth).fillMaxHeight().background(Theme.coral))
                Box(Modifier.weight(1f).fillMaxHeight().background(Theme.sky))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(t("🧒 Barna", "🧒 Kids"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
                Text(t("${avgFormat.format(kids.avg)} ⭐ i snitt", "${avgFormat.format(kids.avg)} ⭐ average"), fontSize = 12.sp, color = Theme.muted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(t("De voksne 🧑", "Grown-ups 🧑"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
                Text(t("${avgFormat.format(adults.avg)} ⭐ i snitt", "${avgFormat.format(adults.avg)} ⭐ average"), fontSize = 12.sp, color = Theme.muted)
            }
        }
        Text(leader, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Theme.alpine)
    }
}

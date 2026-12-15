package no.reisemester.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import no.reisemester.app.core.GameStore
import no.reisemester.app.core.t

val LocalStore = staticCompositionLocalOf<GameStore> { error("GameStore not provided") }
val LocalNav = staticCompositionLocalOf<Navigator> { error("Navigator not provided") }
/**
 * False while a page is kept composed but hidden (another tab or a page on top), so
 * screens that make sound or keep the screen on can pause.
 */
val LocalPageVisible = compositionLocalOf { true }

/**
 * A push/pop stack per tab, the Compose counterpart of SwiftUI's
 * NavigationStack + NavigationLink { SomeView() }:
 *     nav.push { GamesScreen() }
 */
class Navigator {
    class Entry(val content: @Composable () -> Unit)
    val stack = mutableStateListOf<Entry>()
    val canPop: Boolean get() = stack.isNotEmpty()
    fun push(content: @Composable () -> Unit) { stack.add(Entry(content)) }
    fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    fun popToRoot() { stack.clear() }
}

/**
 * A page with a title bar. Shows a back arrow when the page was pushed.
 * [actions] go on the right of the title bar (like .toolbar items).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val nav = LocalNav.current
    Column(Modifier.fillMaxSize().background(Theme.canvas)) {
        CenterAlignedTopAppBar(
            title = { Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                if (nav.canPop) IconButton(onClick = { nav.pop() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Tilbake", "Back"), tint = Theme.alpine)
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = Theme.canvas, titleContentColor = Theme.ink, actionIconContentColor = Theme.alpine,
            ),
        )
        Column(Modifier.fillMaxSize(), content = content)
    }
}

/**
 * Full-screen sheet (the counterpart of .sheet { … } with a NavigationStack and
 * Cancel/Done buttons). Pass null for a button you don't want.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(
    title: String,
    onDismiss: () -> Unit,
    cancelLabel: String? = null,
    onCancel: () -> Unit = onDismiss,
    confirmLabel: String? = null,
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit = onDismiss,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Theme.canvas).statusBarsPadding().imePadding()) {
            Column(Modifier.fillMaxSize()) {
                CenterAlignedTopAppBar(
                    title = { Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        if (cancelLabel != null) TextButton(onClick = onCancel) { Text(cancelLabel, color = Theme.alpine) }
                    },
                    actions = {
                        if (confirmLabel != null) TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                            Text(confirmLabel, fontWeight = FontWeight.Bold, color = if (confirmEnabled) Theme.alpine else Theme.muted)
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Theme.canvas, titleContentColor = Theme.ink),
                )
                Column(Modifier.fillMaxSize(), content = content)
            }
        }
    }
}

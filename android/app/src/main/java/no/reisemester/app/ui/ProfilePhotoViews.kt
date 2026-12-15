package no.reisemester.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.reisemester.app.core.FamilyMember
import no.reisemester.app.core.GameStore
import no.reisemester.app.core.Toast
import no.reisemester.app.core.t
import java.io.File
import java.util.UUID

// MARK: - Decoding and cache

/**
 * Decoded profile photos, keyed by file path. Every saved photo (and every draft) gets a new
 * random file name, so a cached entry never goes stale.
 */
private object ProfilePhotoCache {
    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    fun get(path: String): ImageBitmap? = cache.get(path)
    fun load(file: File): ImageBitmap? {
        cache.get(file.path)?.let { return it }
        val bmp = runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull() ?: return null
        cache.put(file.path, bmp)
        return bmp
    }
}

/** The decoded photo, loaded on a background thread (null while loading or if there is none). */
@Composable
private fun rememberProfilePhoto(file: File?): ImageBitmap? {
    val path = file?.path
    val image by produceState(path?.let { ProfilePhotoCache.get(it) }, path) {
        value = path?.let { p -> ProfilePhotoCache.get(p) ?: withContext(Dispatchers.IO) { ProfilePhotoCache.load(File(p)) } }
    }
    return image
}

// MARK: - Showing a player

/** Avatar circle for a local player: their photo if they have one, otherwise the emoji. */
@Composable
fun AvatarBubble(member: FamilyMember, size: Dp = 56.dp, tint: Color = Theme.sign) {
    val store = LocalStore.current
    AvatarBubble(member.avatar, size = size, tint = tint, photo = store.photoFile(member))
}

/** A saved or draft photo as a circle, cropped to fill; [fallback] while loading or if it can't be read. */
@Composable
internal fun ProfilePhotoImage(file: File, modifier: Modifier, fallback: @Composable () -> Unit) {
    val image = rememberProfilePhoto(file)
    if (image != null) {
        Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.clip(CircleShape))
    } else {
        fallback()
    }
}

/**
 * A player inline in a line of text (the "Hi, name" pill, balance rows): a small round photo
 * if they have one, otherwise the emoji as text.
 */
@Composable
fun MemberAvatarInline(member: FamilyMember?, size: Dp = 26.dp, emojiSize: TextUnit = 22.sp, fallbackEmoji: String = "") {
    val store = LocalStore.current
    val emoji: @Composable () -> Unit = { Text(member?.avatar ?: fallbackEmoji, fontSize = emojiSize) }
    val file = member?.let { store.photoFile(it) }
    if (file == null) {
        emoji()
    } else {
        ProfilePhotoImage(file, Modifier.size(size).border(1.5.dp, Color.White, CircleShape), fallback = emoji)
    }
}

// MARK: - Draft photos (chosen but not saved yet)

/**
 * A photo that was chosen on the start page or in the player editor but not saved yet, already
 * in the stored format (512 × 512 JPEG). Kept as a file in the cache folder so its *path* can live in
 * rememberSaveable (survives language switch, rotation and the camera app).
 */
object ProfileDraft {
    private const val DIR = "profile-draft"
    private fun dir(context: Context) = File(context.cacheDir, DIR)

    /** Writes a draft file; call off the main thread. */
    fun write(context: Context, bytes: ByteArray): String? = runCatching {
        val d = dir(context).apply { mkdirs() }
        val f = File(d, "draft-${UUID.randomUUID()}.jpg")
        f.writeBytes(bytes)
        f.path
    }.getOrNull()

    /** Reads a draft written by [write]; call off the main thread. Null if it is gone. */
    fun read(context: Context, path: String): ByteArray? = runCatching {
        File(path).takeIf { isDraft(context, it) && it.isFile }?.readBytes()
    }.getOrNull()

    fun delete(context: Context, path: String?) {
        val f = path?.let { File(it) } ?: return
        if (isDraft(context, f)) f.delete()
    }

    /** At a fresh app start no draft can be in use. */
    fun clearAll(context: Context) {
        runCatching { dir(context).listFiles()?.forEach { it.delete() } }
    }

    private fun isDraft(context: Context, f: File) = f.parentFile?.canonicalPath == dir(context).canonicalPath
}

/** Reads a picked or captured image, at most 40 MB. Off the main thread. */
private fun readImageBytes(context: Context, uri: Uri): ByteArray? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val limit = 40 * 1024 * 1024
        val bytes = input.readNBytesCompat(limit + 1)
        if (bytes.size > limit) null else bytes
    }
}.getOrNull()

private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (out.size() < max) {
        val n = read(buf, 0, minOf(buf.size, max - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

/** Turns a picked image into a draft file in the stored format. Off the main thread. */
private fun prepareDraft(context: Context, store: GameStore, uri: Uri): String? {
    val raw = readImageBytes(context, uri) ?: return null
    val jpeg = store.normalizeProfilePhoto(raw) ?: return null
    return ProfileDraft.write(context, jpeg)
}

/**
 * Saves a draft as [memberId]'s photo file (off the main thread) and returns the file name for
 * GameStore.applyMemberPhoto / completeOnboardingWithPhotoFile, or null if it failed.
 */
suspend fun writeDraftAsProfilePhoto(context: Context, store: GameStore, memberId: String, draftPath: String): String? =
    withContext(Dispatchers.IO) {
        ProfileDraft.read(context, draftPath)?.let { store.writeProfilePhoto(memberId, it) }
    }

// MARK: - Picker buttons

/**
 * "Ta bilde" (camera app, as in the photo hunt), "Velg fra bilder" (system Photo Picker, no
 * permission), "Fjern bilde" when a photo is chosen, and the privacy hint.
 *
 * Decoding happens in a coroutine; the result is applied on the main thread only if no newer
 * choice (another photo, or "Fjern bilde") was made in the meantime.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilePhotoButtons(hasPhoto: Boolean, onPicked: (draftPath: String) -> Unit, onRemove: () -> Unit) {
    val store = LocalStore.current
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    // Bumped by every new choice; a result from an older choice is ignored. Main thread only.
    val generation = remember { intArrayOf(0) }
    var busy by remember { mutableStateOf(false) }
    // Survives the activity being recreated while the camera app is open.
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }

    fun process(uri: Uri, cleanup: File?) {
        val gen = ++generation[0]
        busy = true
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                try { prepareDraft(app, store, uri) } finally { cleanup?.delete() }
            }
            if (gen != generation[0]) {
                ProfileDraft.delete(app, path)
                return@launch
            }
            busy = false
            if (path != null) onPicked(path)
            else store.toast = Toast(t("Klarte ikke å bruke bildet. Prøv et annet.", "Couldn't use that photo. Try another one."))
        }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = cameraPath?.let { File(it) }
        cameraPath = null
        if (ok && file != null && file.exists()) process(Uri.fromFile(file), file) else file?.delete()
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) process(uri, null)
    }

    fun shoot() {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "profile-${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        cameraPath = file.path
        try {
            takePicture.launch(uri)
        } catch (e: ActivityNotFoundException) {
            cameraPath = null
            store.toast = Toast(t("Fant ingen kamera-app. Bruk «Velg fra bilder» i stedet.", "No camera app found. Use “Choose from photos” instead."))
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { shoot() },
                colors = ButtonDefaults.buttonColors(containerColor = Theme.alpine, contentColor = Color.White),
            ) { Text(t("Ta bilde", "Take photo"), fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            TextButton(onClick = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text(t("Velg fra bilder", "Choose from photos"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.alpine)
            }
            if (hasPhoto) {
                TextButton(onClick = {
                    generation[0]++ // a photo still being prepared must not come back
                    busy = false
                    onRemove()
                }) {
                    Text(t("Fjern bilde", "Remove photo"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.bad)
                }
            }
            if (busy) {
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = Theme.alpine, strokeWidth = 2.dp)
                }
            }
        }
        Text(t("Bildet blir bare på denne telefonen. Deler dere poengtavla med QR, vises emojien.", "The photo stays on this phone. If you share the leaderboard by QR, the emoji is shown."),
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
    }
}

/** Avatar bubble showing a draft photo (start page, player editor) or the emoji. */
@Composable
fun DraftAvatarBubble(avatar: String, draftPath: String?, size: Dp, tint: Color = Theme.sign) {
    AvatarBubble(avatar, size = size, tint = tint, photo = draftPath?.let { File(it) })
}

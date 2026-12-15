package no.reisemester.app.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.core.graphics.scale
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * Turns any image into the stored profile photo format: centre square, 512 × 512 px, JPEG quality 80.
 * Returns null if the bytes can't be decoded. Must be safe to call from any thread.
 * Behind an interface so the JVM unit tests can run without android.graphics.
 */
fun interface ProfilePhotoEncoder {
    fun encode(bytes: ByteArray): ByteArray?

    companion object {
        const val SIZE = 512
        const val QUALITY = 80
    }
}

/** The real encoder: BitmapFactory + EXIF rotation. */
object AndroidProfilePhotoEncoder : ProfilePhotoEncoder {
    override fun encode(bytes: ByteArray): ByteArray? = runCatching {
        if (bytes.isEmpty()) return null
        val size = ProfilePhotoEncoder.SIZE
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        // Decode at the smallest power-of-two size that keeps the short side >= 512 px.
        var sample = 1
        while (min(w, h) / (sample * 2) >= size) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null

        // Already in the stored format (e.g. a draft prepared earlier): keep the bytes, no second JPEG pass.
        if (bmp.width == size && bmp.height == size && bounds.outMimeType == "image/jpeg" &&
            orientation == ExifInterface.ORIENTATION_NORMAL
        ) {
            bmp.recycle()
            return bytes
        }

        val side = min(bmp.width, bmp.height)
        val left = (bmp.width - side) / 2
        val top = (bmp.height - side) / 2
        val scale = size.toFloat() / side.toFloat()
        val m = Matrix().apply {
            postScale(scale, scale)
            exifTransform(orientation)?.let { postConcat(it) }
        }
        val out = Bitmap.createBitmap(bmp, left, top, side, side, m, true)
        if (out !== bmp) bmp.recycle()
        // Rounding in createBitmap can leave 511 or 513 px; make it exact.
        val exact = if (out.width == size && out.height == size) out
            else out.scale(size, size).also { if (it !== out) out.recycle() }
        val stream = ByteArrayOutputStream()
        val ok = exact.compress(Bitmap.CompressFormat.JPEG, ProfilePhotoEncoder.QUALITY, stream)
        exact.recycle()
        if (ok) stream.toByteArray().takeIf { it.isNotEmpty() } else null
    }.getOrNull()

    private fun exifTransform(orientation: Int): Matrix? = when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Matrix().apply { postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_180 -> Matrix().apply { postRotate(180f) }
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> Matrix().apply { postScale(1f, -1f) }
        ExifInterface.ORIENTATION_TRANSPOSE -> Matrix().apply { postRotate(90f); postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_90 -> Matrix().apply { postRotate(90f) }
        ExifInterface.ORIENTATION_TRANSVERSE -> Matrix().apply { postRotate(-90f); postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_270 -> Matrix().apply { postRotate(270f) }
        else -> null
    }
}

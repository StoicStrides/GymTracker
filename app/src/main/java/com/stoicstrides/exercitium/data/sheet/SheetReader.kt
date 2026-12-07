package com.stoicstrides.exercitium.data.sheet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.stoicstrides.exercitium.data.db.BodyMeasure
import com.stoicstrides.exercitium.domain.ParsedSheet
import com.stoicstrides.exercitium.domain.SheetParser
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Reads a result-sheet image on the phone, with the bundled recognition model. */
object SheetReader {

    /** Loads the image scaled to at most 2000 px on its longest side. */
    suspend fun load(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > 2000) {
                val scale = 2000f / longest
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    /**
     * Recognises the text and picks out the readings. If the first pass finds fewer than two,
     * it tries again on an inverted copy (light text on a dark background reads better that way).
     */
    suspend fun read(bitmap: Bitmap, measures: List<BodyMeasure>): ParsedSheet {
        val first = SheetParser.parse(recognise(bitmap), measures)
        if (first.values.size >= 2) return first
        val second = SheetParser.parse(recognise(invert(bitmap)), measures)
        return if (second.values.size > first.values.size) {
            second.copy(takenAt = second.takenAt ?: first.takenAt)
        } else {
            first.copy(takenAt = first.takenAt ?: second.takenAt)
        }
    }

    private suspend fun recognise(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { cont.resume(it.text) }
            .addOnFailureListener { cont.resumeWithException(it) }
            .addOnCompleteListener { recognizer.close() }
    }

    private fun invert(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val matrix = ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        // Greyscale first, so coloured backgrounds become plain contrast.
        val grey = ColorMatrix().apply { setSaturation(0f) }
        grey.postConcat(matrix)
        Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(grey) })
        return out
    }

    /** A cache file the camera app can write a new photo into. */
    fun cameraTarget(context: Context): Uri {
        val dir = File(context.cacheDir, "imports").apply { mkdirs() }
        val file = File(dir, "sheet.jpg")
        return FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }
}

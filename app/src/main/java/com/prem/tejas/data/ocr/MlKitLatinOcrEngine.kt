package com.prem.tejas.data.ocr

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Offline bundled Google ML Kit Latin Text Recognition v2 engine.
 */
@Singleton
class MlKitLatinOcrEngine @Inject constructor() : OcrEngine {

    override val engineVersion: String = "mlkit-text-recognition-latin-16.0.1"

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recognizeText(bitmap: Bitmap?): String {
        if (bitmap == null) return ""
        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText = recognizer.process(image).awaitTask()
        return formatRecognizedText(visionText)
    }

    private fun formatRecognizedText(visionText: Text): String {
        if (visionText.textBlocks.isEmpty()) {
            return visionText.text.trim()
        }
        return visionText.textBlocks
            .joinToString(separator = "\n\n") { block ->
                block.lines.joinToString(separator = "\n") { line -> line.text.trimEnd() }
            }
            .trim()
    }

    private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exception ->
            if (cont.isActive) cont.resumeWithException(exception)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel(CancellationException("OCR task cancelled"))
        }
    }
}

package com.escapemaster.autoclicker

import android.graphics.Bitmap
import com.escapemaster.autoclicker.core.Box
import com.escapemaster.autoclicker.core.TextElement
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Pembungkus ML Kit Text Recognition (model bawaan APK, berjalan offline). */
class OCRManager {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** Callback dipanggil di main thread. Bitmap di-recycle setelah selesai. */
    fun recognize(bitmap: Bitmap, onSuccess: (List<TextElement>) -> Unit, onFailure: (String) -> Unit) {
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { text ->
                val elements = text.textBlocks
                    .flatMap { it.lines }
                    .flatMap { it.elements }
                    .mapNotNull { element ->
                        element.boundingBox?.let { TextElement(element.text, Box(it.left, it.top, it.right, it.bottom)) }
                    }
                onSuccess(elements)
            }
            .addOnFailureListener { onFailure("OCR gagal: ${it.message}") }
            .addOnCompleteListener { bitmap.recycle() }
    }

    fun close() = recognizer.close()
}

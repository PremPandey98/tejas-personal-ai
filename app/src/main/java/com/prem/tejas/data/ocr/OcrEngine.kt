package com.prem.tejas.data.ocr

import android.graphics.Bitmap

interface OcrEngine {
    val engineVersion: String
    suspend fun recognizeText(bitmap: Bitmap?): String
}

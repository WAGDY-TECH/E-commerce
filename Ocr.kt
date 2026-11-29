package com.example.masah

import android.content.Context
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/** OCR عربي + إنجليزي، بيشتغل على الجهاز من غير إنترنت. */
fun recognize(context: Context, pages: List<File>): String {
    val base = File(context.filesDir, "tess")
    val data = File(base, "tessdata").apply { mkdirs() }
    listOf("ara", "eng").forEach { lang ->
        val out = File(data, "$lang.traineddata")
        if (!out.exists()) {
            val tmp = File(data, "$lang.part")
            context.assets.open("tessdata/$lang.traineddata").use { input ->
                tmp.outputStream().use { input.copyTo(it) }
            }
            check(tmp.renameTo(out))
        }
    }
    val tess = TessBaseAPI()
    try {
        check(tess.init(base.absolutePath, "ara+eng")) { "تعذر تشغيل OCR" }
        return pages.joinToString("\n\n") { file ->
            val bmp = decodeSampled(file, 2600)
            tess.setImage(bmp)
            val text = tess.utF8Text.orEmpty().trim()
            tess.clear()
            bmp.recycle()
            text
        }.trim()
    } finally {
        tess.recycle()
    }
}

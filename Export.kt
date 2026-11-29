package com.example.masah

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream

fun writePdf(doc: Doc, out: OutputStream) {
    val pdf = PdfDocument()
    try {
        doc.pages.forEachIndexed { i, file ->
            val bmp = decodeSampled(file, 2600)
            val width = 595 // عرض A4 بالنقاط
            val height = (width.toFloat() * bmp.height / bmp.width).toInt()
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(width, height, i + 1).create())
            page.canvas.drawBitmap(
                bmp, null, RectF(0f, 0f, width.toFloat(), height.toFloat()),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            pdf.finishPage(page)
            bmp.recycle()
        }
        pdf.writeTo(out)
    } finally {
        pdf.close()
    }
}

fun safeName(name: String) =
    name.replace(Regex("[\\\\/:*?\"<>|\\n]"), "_").trim().take(60).ifEmpty { "document" }

private fun shareDir(context: Context) = File(context.cacheDir, "share").apply {
    deleteRecursively()
    mkdirs()
}

fun preparePdf(context: Context, doc: Doc): File {
    val file = File(shareDir(context), "${safeName(doc.name)}.pdf")
    file.outputStream().use { writePdf(doc, it) }
    return file
}

fun prepareImages(context: Context, doc: Doc): List<File> {
    val dir = shareDir(context)
    return doc.pages.mapIndexed { i, page ->
        page.copyTo(File(dir, "${safeName(doc.name)}_${i + 1}.jpg"), overwrite = true)
    }
}

fun shareFiles(context: Context, files: List<File>, mime: String) {
    val uris = ArrayList(files.map {
        FileProvider.getUriForFile(context, "${context.packageName}.files", it)
    })
    if (uris.isEmpty()) return
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }
    intent.type = mime
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val clip = android.content.ClipData.newRawUri("", uris[0])
    uris.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) }
    intent.clipData = clip
    context.startActivity(Intent.createChooser(intent, "مشاركة"))
}

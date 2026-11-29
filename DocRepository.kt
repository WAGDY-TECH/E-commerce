package com.example.masah

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Doc(
    val id: String,
    val name: String,
    val created: Long,
    val pages: List<File>,
    val text: String
)

/** كل مستند فولدر فيه الصور وملف meta.json. كل الدوال لازم تتنادى من خيط IO. */
class DocRepository(private val context: Context) {
    private val root = File(context.filesDir, "docs").apply { mkdirs() }

    fun all(): List<Doc> = root.listFiles().orEmpty()
        .mapNotNull { load(it.name) }
        .sortedByDescending { it.created }

    fun load(id: String): Doc? = runCatching {
        val dir = File(root, id)
        val json = JSONObject(File(dir, "meta.json").readText())
        val pages = json.getJSONArray("pages")
        Doc(
            id = id,
            name = json.getString("name"),
            created = json.getLong("created"),
            pages = List(pages.length()) { File(dir, pages.getString(it)) },
            text = json.optString("text")
        )
    }.getOrNull()

    fun save(doc: Doc) {
        val dir = File(root, doc.id).apply { mkdirs() }
        val json = JSONObject()
            .put("name", doc.name)
            .put("created", doc.created)
            .put("pages", JSONArray(doc.pages.map { it.name }))
            .put("text", doc.text)
        val tmp = File(dir, "meta.tmp")
        tmp.writeText(json.toString())
        check(tmp.renameTo(File(dir, "meta.json"))) { "تعذر حفظ المستند" }
    }

    /** ينشئ مستند جديد لو id فاضي، وإلا يضيف الصفحات للمستند الموجود. */
    fun addPages(id: String?, uris: List<Uri>, defaultName: String): String {
        val existing = id?.let { load(it) }
        val docId = existing?.id ?: UUID.randomUUID().toString()
        val dir = File(root, docId).apply { mkdirs() }
        val added = uris.map { uri ->
            val file = File(dir, "${UUID.randomUUID()}.jpg")
            val input = context.contentResolver.openInputStream(uri) ?: error("تعذر قراءة الصورة")
            input.use { src -> file.outputStream().use { src.copyTo(it) } }
            file
        }
        val base = existing ?: Doc(docId, defaultName, System.currentTimeMillis(), emptyList(), "")
        save(base.copy(pages = base.pages + added, text = ""))
        return docId
    }

    fun delete(id: String) {
        File(root, id).deleteRecursively()
    }

    fun deletePage(doc: Doc, index: Int) {
        val page = doc.pages.getOrNull(index) ?: return
        save(doc.copy(pages = doc.pages - page, text = ""))
        page.delete()
    }

    fun movePage(doc: Doc, from: Int, to: Int) {
        if (from !in doc.pages.indices || to !in doc.pages.indices) return
        val list = doc.pages.toMutableList()
        list.add(to, list.removeAt(from))
        save(doc.copy(pages = list, text = ""))
    }

    fun rotatePage(doc: Doc, index: Int) =
        editPage(doc, index) { bmp ->
            val m = Matrix().apply { postRotate(90f) }
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }

    fun grayPage(doc: Doc, index: Int) =
        editPage(doc, index) { bmp ->
            val pixels = IntArray(bmp.width * bmp.height)
            bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            for (i in pixels.indices) {
                val c = pixels[i]
                val y = (((c shr 16) and 255) * 299 + ((c shr 8) and 255) * 587 + (c and 255) * 114) / 1000
                pixels[i] = (255 shl 24) or (y shl 16) or (y shl 8) or y
            }
            Bitmap.createBitmap(pixels, bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        }

    private fun editPage(doc: Doc, index: Int, transform: (Bitmap) -> Bitmap) {
        val page = doc.pages.getOrNull(index) ?: return
        val result = transform(decodeSampled(page, 2600))
        val tmp = File(page.parentFile, "edit.tmp")
        tmp.outputStream().use { check(result.compress(Bitmap.CompressFormat.JPEG, 92, it)) }
        check(tmp.renameTo(page)) { "تعذر حفظ الصفحة" }
        save(doc.copy(text = ""))
    }

    /** ينسخ صفحات مستند تاني في آخر المستند الحالي، والأصل بيفضل زي ما هو. */
    fun merge(target: Doc, source: Doc) {
        val dir = File(root, target.id)
        val copied = source.pages.map { it.copyTo(File(dir, "${UUID.randomUUID()}.jpg")) }
        save(target.copy(pages = target.pages + copied, text = ""))
    }
}

fun decodeSampled(file: File, maxSide: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(file.path, options) ?: error("صورة تالفة")
}

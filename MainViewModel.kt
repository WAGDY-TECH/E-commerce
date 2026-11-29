package com.example.masah

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = DocRepository(app)

    var docs by mutableStateOf<List<Doc>>(emptyList())
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    /** يتغير بعد كل تعديل علشان الصور تتحمل من جديد */
    var revision by mutableStateOf(0)
        private set

    init { task<Unit> { } }

    /** عملية واحدة في المرة: تشتغل في الخلفية وبعدها القائمة تتحدث. */
    fun <T> task(then: (T) -> Unit = {}, work: () -> T) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { work() }
                docs = withContext(Dispatchers.IO) { repo.all() }
                revision++
                then(result)
            } catch (e: Throwable) {
                message = e.message ?: "حصل خطأ"
            } finally {
                busy = false
            }
        }
    }

    fun addScan(docId: String?, uris: List<Uri>, onDone: (String) -> Unit) {
        // الإضافة لازم تتنفذ حتى لو فيه عملية تانية شغالة
        viewModelScope.launch {
            try {
                val name = "مسح " + SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.US).format(Date())
                val id = withContext(Dispatchers.IO) { repo.addPages(docId, uris, name) }
                docs = withContext(Dispatchers.IO) { repo.all() }
                revision++
                onDone(id)
            } catch (e: Throwable) {
                message = e.message ?: "تعذر حفظ المسح"
            }
        }
    }
}

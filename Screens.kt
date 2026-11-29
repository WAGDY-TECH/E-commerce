package com.example.masah

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

@Composable
private fun PageImage(file: File, revision: Int, modifier: Modifier) {
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(file)
            .memoryCacheKey("${file.path}:${file.lastModified()}:$revision")
            .build(),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

@Composable
private fun Messages(vm: MainViewModel) {
    vm.message?.let { text ->
        AlertDialog(
            onDismissRequest = { vm.message = null },
            confirmButton = { TextButton({ vm.message = null }) { Text("تمام") } },
            text = { Text(text) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MainViewModel, onOpen: (String) -> Unit, onScan: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = vm.docs.filter {
        it.name.contains(query, true) || it.text.contains(query, true)
    }
    Scaffold(
        topBar = { TopAppBar(title = { Text("مستنداتي") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onScan,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("مسح") }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("بحث بالاسم أو النص") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            if (shown.isEmpty()) {
                Text("مفيش مستندات", Modifier.padding(24.dp))
            }
            LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp)) {
                items(shown, key = { it.id }) { doc ->
                    Card(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { onOpen(doc.id) }) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            doc.pages.firstOrNull()?.let {
                                PageImage(it, vm.revision, Modifier.size(64.dp))
                            }
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(doc.name, style = MaterialTheme.typography.titleMedium)
                                Text("عدد الصفحات: ${doc.pages.size}")
                            }
                        }
                    }
                }
            }
        }
    }
    Messages(vm)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DocScreen(vm: MainViewModel, doc: Doc, onBack: () -> Unit, onAdd: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var merging by rememberSaveable { mutableStateOf(false) }
    var showText by rememberSaveable { mutableStateOf(false) }
    var removePage by rememberSaveable { mutableStateOf<Int?>(null) }

    val savePdf = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) vm.task<Unit>(then = { vm.message = "تم حفظ الملف" }) {
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("تعذر الحفظ")
            out.use { writePdf(doc, it) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(doc.name, maxLines = 1) },
                navigationIcon = {
                    IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع") }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            FlowRow(
                Modifier.padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val ready = !vm.busy
                val hasPages = ready && doc.pages.isNotEmpty()
                Button(onAdd, enabled = ready) { Text("إضافة صفحات") }
                OutlinedButton({
                    vm.task(then = { f: File -> shareFiles(context, listOf(f), "application/pdf") }) {
                        preparePdf(context, doc)
                    }
                }, enabled = hasPages) { Text("مشاركة PDF") }
                OutlinedButton({ savePdf.launch("${safeName(doc.name)}.pdf") }, enabled = hasPages) {
                    Text("حفظ PDF")
                }
                OutlinedButton({
                    vm.task(then = { f: List<File> -> shareFiles(context, f, "image/jpeg") }) {
                        prepareImages(context, doc)
                    }
                }, enabled = hasPages) { Text("مشاركة صور") }
                OutlinedButton({
                    if (doc.text.isNotEmpty()) {
                        showText = true
                    } else {
                        vm.task(then = { found: Boolean ->
                            showText = found
                            if (!found) { vm.message = "ملقتش نص" }
                        }) {
                            val text = recognize(context, doc.pages)
                            vm.repo.save(doc.copy(text = text))
                            text.isNotEmpty()
                        }
                    }
                }, enabled = hasPages) { Text("استخراج النص") }
                TextButton({ merging = true }, enabled = ready) { Text("دمج") }
                TextButton({ renaming = true }, enabled = ready) { Text("إعادة تسمية") }
                TextButton({ deleting = true }, enabled = ready) { Text("حذف المستند") }
            }
            LazyColumn(contentPadding = PaddingValues(16.dp)) {
                itemsIndexed(doc.pages, key = { _, f -> f.name }) { i, file ->
                    Card(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                        PageImage(file, vm.revision, Modifier.fillMaxWidth().height(360.dp))
                        FlowRow(Modifier.padding(4.dp)) {
                            val ready = !vm.busy
                            Text("صفحة ${i + 1}", Modifier.padding(12.dp))
                            TextButton({ vm.task<Unit> { vm.repo.rotatePage(doc, i) } }, enabled = ready) { Text("تدوير") }
                            TextButton({ vm.task<Unit> { vm.repo.grayPage(doc, i) } }, enabled = ready) { Text("رمادي") }
                            TextButton({ vm.task<Unit> { vm.repo.movePage(doc, i, i - 1) } }, enabled = ready && i > 0) { Text("لفوق") }
                            TextButton({ vm.task<Unit> { vm.repo.movePage(doc, i, i + 1) } }, enabled = ready && i < doc.pages.lastIndex) { Text("لتحت") }
                            TextButton({ removePage = i }, enabled = ready) { Text("حذف") }
                        }
                    }
                }
            }
        }
    }

    if (renaming) {
        var name by rememberSaveable { mutableStateOf(doc.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("اسم المستند") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton({
                    renaming = false
                    vm.task<Unit> { vm.repo.save(doc.copy(name = name.trim())) }
                }, enabled = name.isNotBlank()) { Text("حفظ") }
            },
            dismissButton = { TextButton({ renaming = false }) { Text("إلغاء") } }
        )
    }

    if (deleting) Confirm("تحذف المستند كله؟", { deleting = false }) {
        vm.task(then = { _: Unit -> onBack() }) { vm.repo.delete(doc.id) }
    }

    removePage?.let { i ->
        Confirm("تحذف الصفحة ${i + 1}؟", { removePage = null }) {
            vm.task<Unit> { vm.repo.deletePage(doc, i) }
        }
    }

    if (merging) {
        val others = vm.docs.filter { it.id != doc.id }
        AlertDialog(
            onDismissRequest = { merging = false },
            title = { Text("ضيف صفحات من مستند") },
            text = {
                if (others.isEmpty()) Text("مفيش مستندات تانية")
                else LazyColumn {
                    items(others, key = { it.id }) { other ->
                        TextButton({
                            merging = false
                            vm.task<Unit> { vm.repo.merge(doc, other) }
                        }) { Text(other.name) }
                    }
                }
            },
            confirmButton = { TextButton({ merging = false }) { Text("إغلاق") } }
        )
    }

    if (showText) {
        AlertDialog(
            onDismissRequest = { showText = false },
            title = { Text("النص المستخرج") },
            text = {
                SelectionContainer {
                    Text(doc.text, Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()))
                }
            },
            confirmButton = {
                TextButton({
                    clipboard.setText(AnnotatedString(doc.text))
                    showText = false
                }) { Text("نسخ") }
            },
            dismissButton = { TextButton({ showText = false }) { Text("إغلاق") } }
        )
    }

    Messages(vm)
}

@Composable
private fun Confirm(question: String, onClose: () -> Unit, onYes: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        text = { Text(question) },
        confirmButton = { TextButton({ onClose(); onYes() }) { Text("حذف") } },
        dismissButton = { TextButton(onClose) { Text("إلغاء") } }
    )
}

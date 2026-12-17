package com.novaai.app.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaai.app.core.*
import com.novaai.app.data.*
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun FilesScreen(state: NovaState) {
    val context = LocalContext.current
    var fileName by remember { mutableStateOf<String?>(null) }
    var fileText by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var consentCloud by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var docSearch by remember { mutableStateOf("") }
    var mergedSummary by remember { mutableStateOf("") }
    var exportPayload by remember { mutableStateOf<Pair<String, String>?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri: Uri? ->
        val payload = exportPayload
        if (uri != null && payload != null) {
            state.scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(payload.second.toByteArray(Charsets.UTF_8)) }
                    }
                    state.toast = "Diekspor: ${payload.first}"
                    state.logSkill("doc_intel", "Ekspor ${payload.first}")
                } catch (e: Exception) { state.toast = "Ekspor belum berhasil. Coba lagi ya." }
            }
        }
        exportPayload = null
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        working = true
        state.scope.launch {
            try {
                val name = withContext(Dispatchers.IO) {
                    var n = "dokumen"
                    context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (c.moveToFirst() && idx >= 0) n = c.getString(idx) ?: n
                    }
                    n
                }
                val text = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("File tidak bisa dibaca")
                    if (bytes.size > 8 * 1024 * 1024) throw IllegalStateException("File terlalu besar, maksimal 8 MB ya.")
                    when {
                        name.lowercase().endsWith(".pdf") -> PdfText.extract(bytes)
                        name.lowercase().endsWith(".docx") -> {
                            // DOCX = zip berisi word/document.xml
                            val zip = java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes))
                            var xml = ""
                            var entry = zip.nextEntry
                            while (entry != null) {
                                if (entry.name == "word/document.xml") { xml = zip.readBytes().toString(Charsets.UTF_8); break }
                                entry = zip.nextEntry
                            }
                            xml.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
                        }
                        else -> String(bytes, Charsets.UTF_8)
                    }
                }
                fileName = name
                fileText = text
                summary = ""
                answer = ""
                if (text.isBlank()) state.toast = "Tidak ada teks yang bisa diekstrak dari file itu."
                else {
                    state.logActivity("Membuka dokumen $name (${LocalSummary.wordCount(text)} kata)")
                    withContext(Dispatchers.IO) {
                        state.dao.insertDocument(DocumentEntity(name = name, text = text.take(200000),
                            summary = LocalSummary.summarize(text)))
                        state.refresh()
                    }
                }
            } catch (e: Exception) {
                state.toast = "File belum bisa dibaca. Coba file lain ya."
            }
            working = false
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 18.dp),
    ) {
        item { ScreenTitle("Dokumen", "Dokumen diproses lokal dulu; kirim ke AI cloud hanya dengan persetujuanmu") }
        item {
            NovaCard {
                Text("Pilih dokumen (TXT, CSV, PDF, DOCX)", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("Lewat pemilih file resmi Android (Storage Access Framework). Jovi Mate hanya membaca file yang kamu pilih.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                Spacer(Modifier.height(10.dp))
                Button(onClick = { picker.launch(arrayOf("text/*", "application/pdf",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document")) },
                    enabled = !working) { Text(if (working) "Membaca…" else "Pilih file") }
                fileName?.let {
                    Spacer(Modifier.height(8.dp))
                    Text("$it — ${LocalSummary.wordCount(fileText)} kata, ${fileText.length} karakter", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (fileText.isNotBlank()) {
            item {
                NovaCard {
                    Text("Ringkasan lokal (tanpa internet)", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { summary = LocalSummary.summarize(fileText) }) { Text("Buat ringkasan") }
                    if (summary.isNotBlank()) {
                        Spacer(Modifier.height(8.dp)); Text(summary, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        Row {
                            TextButton(onClick = { copyText(context, summary); state.toast = "Disalin" }) { Text("Salin") }
                            TextButton(onClick = { shareText(context, summary) }) { Text("Bagikan") }
                            TextButton(onClick = {
                                state.executeTool("buat_catatan", mapOf("teks" to "Ringkasan ${fileName ?: "dokumen"}: $summary"))
                                state.toast = "Disimpan sebagai catatan"
                            }) { Text("Simpan catatan") }
                        }
                    }
                }
            }
            item {
                NovaCard {
                    Text("Tanya jawab dokumen via AI", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    if (!state.aiConfigured()) {
                        Text("AI belum dipasang — pasang kunci AI di Pengaturan dulu.", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(consentCloud, { consentCloud = it })
                            Text("Saya setuju isi dokumen ini dikirim ke ${Providers.preset(state.provider.providerId).name} untuk dijawab.",
                                fontSize = 12.sp, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(question, { question = it }, Modifier.fillMaxWidth(),
                            placeholder = { Text("Pertanyaan tentang dokumen…") },
                            shape = RoundedCornerShape(16.dp))
                        Spacer(Modifier.height(8.dp))
                        Button(enabled = consentCloud && question.isNotBlank() && !working, onClick = {
                            working = true
                            state.scope.launch {
                                try {
                                    val key = state.secrets.get("provider_key") ?: throw IllegalStateException("kunci AI tidak terbaca")
                                    val client = AiClient(state.provider, key)
                                    val reply = withContext(Dispatchers.IO) {
                                        client.chat(
                                            "Jawab hanya berdasarkan dokumen berikut. Bila tidak ada di dokumen, katakan tidak ditemukan.\n\nDOKUMEN:\n${fileText.take(30000)}",
                                            listOf(ChatTurn("user", question)),
                                        )
                                    }
                                    answer = reply.content
                                } catch (e: Exception) { answer = "Belum berhasil. Periksa kunci AI dan internetmu, lalu coba lagi ya." }
                                working = false
                            }
                        }) { Text(if (working) "Menjawab…" else "Tanya AI") }
                        if (answer.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(answer, fontSize = 13.sp) }
                    }
                }
            }
            item {
                NovaCard {
                    Text("Isi dokumen (pratinjau)", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(fileText.take(2000) + if (fileText.length > 2000) "…" else "", fontSize = 12.sp)
                }
            }
        }
        item { SectionLabel("Dokumen tersimpan & gabungan") }
        item {
            NovaCard {
                OutlinedTextField(docSearch, { docSearch = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("Cari dokumen tersimpan…") }, shape = RoundedCornerShape(16.dp), singleLine = true)
                Spacer(Modifier.height(8.dp))
                Text("Centang 2+ dokumen untuk digabung dan diringkas bersama. Dokumen tersimpan lokal dari file yang pernah kamu buka.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                Spacer(Modifier.height(8.dp))
                Button(enabled = selectedIds.size >= 2, onClick = {
                    val docs = state.documents.filter { it.id in selectedIds }
                    mergedSummary = LocalSummary.summarize(DocLogic.merge(docs.map { it.name to it.text }), 8)
                    state.logSkill("doc_intel", "Gabung ${docs.size} dokumen")
                }) { Text("Gabung & ringkas (${selectedIds.size} dipilih)") }
                if (mergedSummary.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(mergedSummary, fontSize = 13.sp)
                    Row {
                        TextButton(onClick = { copyText(context, mergedSummary); state.toast = "Disalin" }) { Text("Salin") }
                        TextButton(onClick = {
                            val names = state.documents.filter { it.id in selectedIds }.map { it.name }
                            exportPayload = "ringkasan-nova.md" to DocLogic.exportMarkdown("Ringkasan gabungan", mergedSummary, names)
                            exporter.launch("ringkasan-nova.md")
                        }) { Text("Ekspor .md") }
                        TextButton(onClick = {
                            val names = state.documents.filter { it.id in selectedIds }.map { it.name }
                            shareText(context, DocLogic.exportText("Ringkasan gabungan", mergedSummary, names))
                        }) { Text("Bagikan .txt") }
                    }
                }
            }
        }
        val shownDocs = state.documents.filter {
            docSearch.isBlank() || it.name.lowercase().contains(docSearch.lowercase()) ||
                it.text.lowercase().contains(docSearch.lowercase())
        }
        if (shownDocs.isEmpty()) {
            item { EmptyState("Belum ada dokumen tersimpan. Buka satu dokumen di atas, nanti tampil di sini untuk dicari/digabung.") }
        }
        items(shownDocs) { doc ->
            NovaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(doc.id in selectedIds, { checked ->
                        selectedIds = if (checked) selectedIds + doc.id else selectedIds - doc.id
                    })
                    Column(Modifier.weight(1f)) {
                        Text(doc.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("${LocalSummary.wordCount(doc.text)} kata • ${SimpleDateFormat("d MMM HH:mm", Locale("id", "ID")).format(Date(doc.createdAt))}",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                    }
                }
                if (doc.summary.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(doc.summary.take(320), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                }
                Row {
                    TextButton(onClick = {
                        fileName = doc.name; fileText = doc.text; summary = doc.summary; answer = ""
                    }) { Text("Buka") }
                    TextButton(onClick = {
                        exportPayload = "ringkasan-${doc.name}.md" to
                            DocLogic.exportMarkdown("Ringkasan ${doc.name}", doc.summary.ifBlank { LocalSummary.summarize(doc.text) }, listOf(doc.name))
                        exporter.launch("ringkasan-nova.md")
                    }) { Text("Ekspor") }
                    TextButton(onClick = {
                        state.scope.launch(Dispatchers.IO) { state.dao.deleteDocument(doc); state.refresh() }
                    }) { Text("Hapus") }
                }
            }
        }
        item {
            NovaCard {
                Text("Pindai Gambar & Catatan dari Foto", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("baca teks gambar lokal (ML Kit bundled) dan kode QR sekarang jalan offline di Pindai Gambar. " +
                    "Foto tidak dikirim ke mana-mana; terjemahan teks baca teks gambar ke layanan AI hanya dengan persetujuan.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                Spacer(Modifier.height(8.dp))
                Button(onClick = { state.open(Page.VISION) }) { Text("Buka Pindai Gambar") }
            }
        }
    }
}

@Composable
fun MemoryScreen(state: NovaState) {
    val context = LocalContext.current
    var newText by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf(MemoryCategory.CATATAN) }
    var editing by remember { mutableStateOf<MemoryEntity?>(null) }
    var editText by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 18.dp),
    ) {
        item { ScreenTitle("Ingatan", "Memori tersimpan lokal di HP ini; kamu bisa lihat, edit, ekspor, hapus") }
        item {
            NovaCard {
                Text("Tambah memori", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(newText, { newText = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("cth: Aku shift pagi jam 7–19") }, shape = RoundedCornerShape(16.dp))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    MemoryCategory.entries.take(3).forEach { cat ->
                        FilterChip(selected = newCategory == cat, onClick = { newCategory = cat },
                            label = { Text(cat.label, fontSize = 11.sp) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MemoryCategory.entries.drop(3).forEach { cat ->
                        FilterChip(selected = newCategory == cat, onClick = { newCategory = cat },
                            label = { Text(cat.label, fontSize = 11.sp) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    if (newText.isNotBlank()) {
                        state.executeTool("simpan_memori", mapOf("teks" to newText, "kategori" to newCategory.name))
                        newText = ""
                    }
                }) { Text("Simpan") }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(search, { search = it }, Modifier.weight(1f),
                    placeholder = { Text("Cari memori…") }, shape = RoundedCornerShape(16.dp), singleLine = true)
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val text = MemoryLogic.exportText(state.memories.map { Triple(it.category, it.text, it.createdAt) })
                    shareText(context, text)
                }) { Text("Ekspor") }
            }
        }
        val filtered = state.memories.filter { search.isBlank() || it.text.lowercase().contains(search.lowercase()) }
        if (filtered.isEmpty()) {
            item { Text("Belum ada memori${if (search.isNotBlank()) " yang cocok" else ""}.", fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
        }
        items(filtered) { mem ->
            NovaCard {
                val cat = MemoryCategory.entries.firstOrNull { it.name == mem.category }?.label ?: mem.category
                Text(cat, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Text(mem.text, fontSize = 14.sp)
                Text(SimpleDateFormat("d MMM yyyy HH:mm", Locale("id", "ID")).format(Date(mem.updatedAt)),
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                Row {
                    TextButton(onClick = { editing = mem; editText = mem.text }) { Text("Edit") }
                    TextButton(onClick = {
                        state.scope.launch(Dispatchers.IO) { state.dao.deleteMemory(mem); state.refresh() }
                    }) { Text("Hapus") }
                }
            }
        }
        item {
            NovaCard {
                Text("Catatan (${state.notes.size})", fontWeight = FontWeight.Bold)
                if (state.notes.isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Belum ada catatan. Perintah \"catat …\" di obrolan akan menyimpannya di sini.", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                }
                state.notes.take(20).forEach { note ->
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(note.text, fontSize = 13.sp)
                            Text(SimpleDateFormat("d MMM HH:mm", Locale("id", "ID")).format(Date(note.createdAt)),
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                        }
                        TextButton(onClick = {
                            state.scope.launch(Dispatchers.IO) { state.dao.deleteNote(note); state.refresh() }
                        }) { Text("Hapus") }
                    }
                }
            }
        }
    }
    editing?.let { mem ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit memori") },
            text = { OutlinedTextField(editText, { editText = it }, Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = {
                    state.scope.launch(Dispatchers.IO) {
                        state.dao.updateMemory(mem.copy(text = editText, updatedAt = System.currentTimeMillis()))
                        state.refresh()
                    }
                    editing = null
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Batal") } },
        )
    }
}

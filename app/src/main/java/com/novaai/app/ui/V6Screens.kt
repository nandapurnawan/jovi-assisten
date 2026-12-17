package com.novaai.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaai.app.core.*
import com.novaai.app.data.*
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

private fun openSystem(context: Context, intent: Intent, fallback: String, state: NovaState) {
    try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (e: Exception) { state.toast = fallback }
}

fun openReadScreenSettings(context: Context, state: NovaState) =
    openSystem(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
        "Buka Pengaturan HP, lalu Aksesibilitas, lalu Aplikasi terpasang, pilih Baca Layar Jovi Mate.", state)

fun openOverlaySettings(context: Context, state: NovaState) =
    openSystem(context,
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
        "Buka Pengaturan HP, lalu Aplikasi, lalu Akses khusus, lalu Tampil di atas aplikasi lain.", state)

fun openNotificationSettings(context: Context, state: NovaState) =
    openSystem(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
        "Buka Pengaturan HP, lalu Notifikasi, lalu Akses notifikasi, pilih Jovi Mate.", state)

@Composable
fun ReadyRow(title: String, desc: String, active: Boolean, button: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
            Text(if (active) "Aktif" else "Belum aktif", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                color = if (active) Color(0xFF1FA971) else Color(0xFFB7791F))
        }
        Button(onClick = onClick, shape = RoundedCornerShape(20.dp)) { Text(button, fontSize = 13.sp) }
    }
}

@Composable
fun ContextCards(state: NovaState, text: String) {
    val context = LocalContext.current
    if (text.isBlank()) return
    val cards = remember(text) {
        ContextCards.detect(text).filter { card ->
            when (card.type) {
                ContextCardType.RINGKAS -> state.prefs.capabilityEnabled("ringkas_layar")
                ContextCardType.TERJEMAHKAN -> state.prefs.capabilityEnabled("terjemah_layar")
                else -> true
            }
        }
    }
    if (cards.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        cards.forEach { card ->
            NovaCard {
                Text(card.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(card.detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                Spacer(Modifier.height(8.dp))
                Button(shape = RoundedCornerShape(20.dp), onClick = {
                    when (card.type) {
                        ContextCardType.RINGKAS -> state.sendChat(
                            "Ringkas teks layar ini menjadi 3 poin singkat:\n\n$text")
                        ContextCardType.MAPS -> {
                            val q = Uri.encode(card.locationQuery)
                            val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$q"))
                            val web = Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://www.google.com/maps/search/?api=1&query=$q"))
                            try { context.startActivity(geo) } catch (e: Exception) {
                                try { context.startActivity(web) } catch (e2: Exception) {
                                    state.toast = "Aplikasi peta tidak ditemukan."
                                }
                            }
                        }
                        ContextCardType.KALENDER -> {
                            val i = Intent(Intent.ACTION_INSERT).apply {
                                data = CalendarContract.Events.CONTENT_URI
                                putExtra(CalendarContract.Events.TITLE, card.eventTitle.ifBlank { "Acara" })
                                if (card.eventAtMillis > 0) {
                                    putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, card.eventAtMillis)
                                    putExtra(CalendarContract.EXTRA_EVENT_END_TIME, card.eventAtMillis + 3600_000L)
                                }
                                putExtra(CalendarContract.Events.DESCRIPTION, text.take(800))
                            }
                            try { context.startActivity(i) } catch (e: Exception) {
                                state.toast = "Aplikasi kalender tidak ditemukan."
                            }
                        }
                        ContextCardType.TERJEMAHKAN -> {
                            if (state.aiConfigured()) state.sendChat(
                                "Terjemahkan teks layar ini ke Bahasa Indonesia:\n\n$text")
                            else {
                                val q = Uri.encode(text.take(900))
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW,
                                        Uri.parse("https://translate.google.com/?sl=auto&tl=id&text=$q&op=translate")))
                                } catch (e: Exception) { state.toast = "Penerjemah tidak bisa dibuka." }
                            }
                        }
                    }
                }) { Text(card.title) }
            }
        }
    }
}

/** Kartu lama yang berguna: agenda, cuaca, minum/langkah, pengingat. */
@Composable
fun HomeCardsV6(state: NovaState) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AgendaCard(state)
        NovaCard {
            var city by remember { mutableStateOf(state.prefs.weatherCity) }
            LaunchedEffect(Unit) {
                if (state.prefs.weatherCity.isNotBlank() && state.weatherText == null) state.fetchWeather()
            }
            Text("Cuaca", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(state.weatherText ?: "Isi nama kotamu untuk melihat cuaca hari ini.", fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(city, { city = it }, Modifier.weight(1f),
                    placeholder = { Text("Kota, contoh: George Town") },
                    shape = RoundedCornerShape(20.dp), singleLine = true)
                Spacer(Modifier.width(8.dp))
                Button(enabled = city.isNotBlank() && !state.weatherBusy, onClick = {
                    state.prefs.weatherCity = city.trim(); state.fetchWeather()
                }, shape = RoundedCornerShape(20.dp)) { Text(if (state.weatherBusy) "Memuat…" else "Lihat") }
            }
        }
        HabitCard(state)
        if (state.reminders.isNotEmpty()) {
            NovaCard {
                Text("Pengingat terdekat", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                state.reminders.take(3).forEach {
                    Text("• " + SimpleDateFormat("EEEE HH:mm", Locale("id", "ID")).format(Date(it.atMillis)) +
                        " — " + it.text, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun AsistenV6Screen(state: NovaState) {
    val context = LocalContext.current
    val lastText = state.screenScans.firstOrNull()?.text ?: state.prefs.lastScreenText
    var result by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 18.dp, bottom = 8.dp),
        ) {
            item {
                ScreenTitle("Asisten", "Tanya isi layar terakhir atau pakai perintah cepat.")
                Spacer(Modifier.height(10.dp))
                Card(
                    Modifier.fillMaxWidth().clickable { state.open(Page.SKILLS) },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("✦", color = NovaSparkle, fontSize = 15.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Kemampuan", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text("Nyalakan atau matikan kemampuan bawaan Jovi Mate.",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("→", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (lastText.isNotBlank()) {
                    NovaCard {
                        Text("Isi layar terakhir", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(lastText.take(420), fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()) {
                        listOf("Ringkas", "Terjemahkan").forEach { label ->
                            Button(shape = RoundedCornerShape(20.dp), modifier = Modifier.weight(1f), onClick = {
                                when (label) {
                                    "Ringkas" -> if (!state.prefs.capabilityEnabled("ringkas_layar")) {
                                        state.toast = "Kemampuan Ringkas Layar sedang mati. Nyalakan lagi di Kemampuan ya."
                                        state.open(Page.SKILLS)
                                    } else if (state.aiUsable())
                                        state.sendChat("Ringkas teks layar ini menjadi 3 poin singkat:\n\n$lastText")
                                        else result = ExtractiveSummary.format(lastText)
                                    else -> if (!state.prefs.capabilityEnabled("terjemah_layar")) {
                                        state.toast = "Kemampuan Terjemahkan Layar sedang mati. Nyalakan lagi di Kemampuan ya."
                                        state.open(Page.SKILLS)
                                    } else if (state.aiUsable())
                                        state.sendChat("Terjemahkan teks layar ini ke Bahasa Indonesia:\n\n$lastText")
                                        else {
                                            val q = Uri.encode(lastText.take(900))
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW,
                                                    Uri.parse("https://translate.google.com/?sl=auto&tl=id&text=$q&op=translate")))
                                            } catch (e: Exception) { state.toast = "Penerjemah tidak bisa dibuka." }
                                        }
                                }
                            }) { Text(label, fontSize = 13.sp) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()) {
                        Button(shape = RoundedCornerShape(20.dp), modifier = Modifier.weight(1f), onClick = {
                            if (!state.prefs.capabilityEnabled("balas_pesan")) {
                                state.toast = "Kemampuan Draf Balas Pesan sedang mati. Nyalakan lagi di Kemampuan ya."
                                state.open(Page.SKILLS)
                            } else if (state.aiUsable())
                                state.sendChat("Buatkan draf balasan sopan untuk pesan di layar ini. Tulis drafnya saja:\n\n$lastText")
                            else result = ReplyDraft.draft(lastText, state.prefs.answerStyle)
                        }) { Text("Balas Pesan", fontSize = 13.sp) }
                        OutlinedButton(shape = RoundedCornerShape(20.dp), modifier = Modifier.weight(1f), onClick = {
                            if (!state.prefs.capabilityEnabled("catatan")) {
                                state.toast = "Kemampuan Catatan sedang mati. Nyalakan lagi di Kemampuan ya."
                                state.open(Page.SKILLS)
                            } else state.scope.launch(Dispatchers.IO) {
                                state.dao.insertNote(NoteEntity(text = lastText.take(4000)))
                                withContext(Dispatchers.Main) { state.refresh(); state.toast = "Disimpan jadi catatan." }
                            }
                        }) { Text("Buat Catatan", fontSize = 13.sp) }
                    }
                    Spacer(Modifier.height(10.dp))
                    ContextCards(state, lastText)
                } else {
                    NovaCard {
                        Text("Belum ada isi layar tersimpan.", fontWeight = FontWeight.SemiBold)
                        Text("Aktifkan Baca Layar dan tombol tepi di Beranda, lalu ketuk bilahnya saat membuka aplikasi lain. " +
                            "Kamu juga tetap bisa bertanya dan memberi perintah di bawah.",
                            fontSize = 13.sp)
                    }
                }
                result?.let {
                    Spacer(Modifier.height(10.dp))
                    NovaCard {
                        Text(it, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { copyText(context, it); state.toast = "Disalin." },
                                shape = RoundedCornerShape(20.dp)) { Text("Salin") }
                            TextButton(onClick = { result = null }) { Text("Tutup") }
                        }
                    }
                }
            }
        }
        Box(Modifier.weight(1f)) { ChatScreen(state) }
    }
}

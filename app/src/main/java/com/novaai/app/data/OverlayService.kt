package com.novaai.app.data

import android.animation.ValueAnimator
import android.app.SearchManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.IBinder
import android.provider.CalendarContract
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Bilah tipis Jovi Mate di tepi layar + lembar bantuan dari bawah,
 * tampil di atas aplikasi lain. Hanya jalan bila pengguna sudah memberi
 * izin tampil di atas aplikasi lain dan bilah tepi dinyalakan.
 *
 * Pengaturan dibaca dari SharedPreferences "nova_prefs":
 * edge_side ("right"/"left"), edge_y (posisi tegak, piksel),
 * edge_enabled (true/false), last_screen_text, overlay_question.
 *
 * Daftarkan di AndroidManifest sebagai:
 * <service android:name="com.novaai.app.data.EdgeOverlayService"
 *          android:exported="false" />
 */
class EdgeOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: SharedPreferences

    private var edgeView: View? = null
    private var edgeParams: WindowManager.LayoutParams? = null
    private var sheetView: View? = null
    private var screenText: String = ""

    // Biar perubahan di pengaturan langsung terasa tanpa mulai ulang.
    private val prefsListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                KEY_EDGE_ENABLED -> if (!edgeEnabled()) stopSelf() else showOrRefreshEdge()
                KEY_EDGE_SIDE, KEY_EDGE_Y -> if (sheetView == null) showOrRefreshEdge()
            }
        }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Tanpa izin tampil di atas aplikasi lain, atau bilah dimatikan:
        // berhenti diam-diam, jangan ganggu pengguna.
        if (!Settings.canDrawOverlays(this) || !edgeEnabled()) {
            stopSelf()
            return START_NOT_STICKY
        }
        showOrRefreshEdge()
        if (edgeView == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        try { prefs.unregisterOnSharedPreferenceChangeListener(prefsListener) } catch (_: Exception) {}
        closeSheet(restoreEdge = false)
        removeEdge()
        isRunning = false
        super.onDestroy()
    }

    // ------------------------------------------------------------------
    // Bilah tepi
    // ------------------------------------------------------------------

    private fun showOrRefreshEdge() {
        if (!Settings.canDrawOverlays(this)) return
        val params = edgeParams ?: WindowManager.LayoutParams(
            dp(14), dp(120),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).also { edgeParams = it }

        // Jendela dibuat sempit persis selebar bilah, jadi sentuhan di luar
        // bilah tetap diterima aplikasi yang sedang dibuka.
        params.gravity = Gravity.TOP or if (edgeOnRight()) Gravity.END else Gravity.START
        params.x = 0
        params.y = edgeY()

        val existing = edgeView
        if (existing == null) {
            val view = EdgeBarView(this).apply {
                contentDescription =
                    "Bilah Jovi Mate. Ketuk untuk membuka bantuan, geser ke atas atau bawah untuk memindah."
                setOnTouchListener(EdgeTouchListener())
            }
            try {
                windowManager.addView(view, params)
                edgeView = view
                isRunning = true
            } catch (_: Exception) {
                edgeView = null
                isRunning = false
            }
        } else {
            try { windowManager.updateViewLayout(existing, params) } catch (_: Exception) {}
        }
    }

    private fun removeEdge() {
        edgeView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        edgeView = null
        edgeParams = null
    }

    /** Sentuhan di bilah: ketuk / tarik ke dalam = buka, geser tegak = pindah. */
    private inner class EdgeTouchListener : View.OnTouchListener {
        private var downRawX = 0f
        private var downRawY = 0f
        private var startY = 0
        private var draggingVertical = false
        private var opened = false

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            val params = edgeParams ?: return false
            val slop = ViewConfiguration.get(this@EdgeOverlayService).scaledTouchSlop
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startY = params.y
                    draggingVertical = false
                    opened = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (opened) return true
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    val inward = if (edgeOnRight()) -dx else dx
                    when {
                        // Tarik ke dalam cukup jauh: buka lembar bantuan.
                        inward > dp(28) && inward > abs(dy) -> {
                            opened = true
                            openSheet()
                        }
                        // Geser tegak: pindahkan bilah mengikuti jari.
                        abs(dy) > slop && abs(dy) >= abs(dx) -> {
                            draggingVertical = true
                            params.y = clampEdgeY(startY + dy.toInt())
                            try { windowManager.updateViewLayout(view, params) } catch (_: Exception) {}
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    when {
                        opened -> Unit
                        draggingVertical -> saveEdgeY(params.y)
                        abs(event.rawX - downRawX) <= slop &&
                            abs(event.rawY - downRawY) <= slop -> openSheet() // ketukan
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (draggingVertical) saveEdgeY(params.y)
                }
            }
            return true
        }
    }

    /** Bilah tipis membulat dengan gradien biru-ungu agak tembus pandang. */
    private inner class EdgeBarView(context: Context) : View(context) {
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 0xF5, 0xB9, 0x21)
        }
        private val rect = RectF()

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            barPaint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                Color.argb(215, 0x2F, 0x7C, 0xF6),
                Color.argb(215, 0x63, 0xA4, 0xF7),
                Shader.TileMode.CLAMP
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            rect.set(0f, 0f, width.toFloat(), height.toFloat())
            val radius = width / 2f
            canvas.drawRoundRect(rect, radius, radius, barPaint)
            canvas.drawCircle(width / 2f, height / 2f, dp(2).toFloat(), dotPaint)
        }
    }

    // ------------------------------------------------------------------
    // Lembar bantuan dari bawah
    // ------------------------------------------------------------------

    private fun openSheet() {
        if (sheetView != null) return
        if (!Settings.canDrawOverlays(this)) return

        // Ambil teks layar SEBELUM lembar tampil, supaya yang terbaca
        // adalah aplikasi di belakang, bukan lembar ini sendiri.
        screenText = ambilTeksLayar()

        val sheet = buildSheet()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
            dimAmount = 0.35f
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        }
        sheet.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) closeSheet()
            false
        }
        try {
            windowManager.addView(sheet, params)
            sheetView = sheet
            edgeView?.visibility = View.GONE
            sheet.alpha = 0f
            sheet.translationY = dp(48).toFloat()
            sheet.animate().alpha(1f).translationY(0f)
                .setDuration(240).setInterpolator(DecelerateInterpolator()).start()
        } catch (_: Exception) {
            sheetView = null
        }
    }

    private fun closeSheet(restoreEdge: Boolean = true) {
        sheetView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        sheetView = null
        if (restoreEdge) edgeView?.visibility = View.VISIBLE
    }

    private fun buildSheet(): View {
        val night = isNight()
        val bg = if (night) 0xF7050508.toInt() else 0xF7F3F4FA.toInt()
        val card = if (night) 0xB8101018.toInt() else 0xFFFFFFFF.toInt()
        val textColor = if (night) 0xFFF4F5F9.toInt() else 0xFF111318.toInt()
        val muted = if (night) 0xFFA7ABB8.toInt() else 0xFF7A7F8C.toInt()
        val inputBg = if (night) 0xB8101018.toInt() else 0xFFFFFFFF.toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(20))
            background = GradientDrawable().apply {
                setColor(bg)
                cornerRadii = floatArrayOf(
                    dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(),
                    0f, 0f, 0f, 0f
                )
            }
        }

        // Pegangan kecil di tengah atas.
        root.addView(View(this).apply {
            background = GradientDrawable().apply {
                setColor(if (night) 0xFF33333F.toInt() else 0xFFD9DCEA.toInt())
                cornerRadius = dp(2).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(6)
            }
        })

        // Gelombang animasi sederhana.
        root.addView(WaveView(this), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ))

        root.addView(TextView(this).apply {
            text = "✦ Halo, aku Jovi Mate"
            textSize = 19f
            setTextColor(textColor)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Mau dibantu apa dari layar ini?"
            textSize = 14f
            setTextColor(muted)
            setPadding(0, dp(2), 0, dp(12))
        })

        // Kartu teks layar terakhir.
        val screenCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(card)
                cornerRadius = dp(22).toFloat()
                if (night) setStroke(dp(1), 0x663B82F6)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        screenCard.addView(TextView(this).apply {
            text = "Yang terlihat di layar"
            textSize = 12f
            setTextColor(muted)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        screenCard.addView(TextView(this).apply {
            text = if (screenText.isNotBlank()) screenText.take(600)
            else "Belum ada teks layar yang kubaca. Nyalakan Baca Layar di " +
                "pengaturan Jovi Mate kalau mau kubantu dari isi layar, " +
                "atau langsung tulis pertanyaanmu di bawah."
            textSize = 14f
            setTextColor(textColor)
            maxLines = 5
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(4), 0, 0)
        })
        root.addView(screenCard)

        // Kartu aksi sesuai isi teks.
        val actions = contextualActions()
        if (actions.isNotEmpty()) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for ((label, action) in actions) {
                row.addView(Button(this).apply {
                    text = label
                    isAllCaps = false
                    textSize = 14f
                    setTextColor(textColor)
                    setPadding(dp(16), dp(8), dp(16), dp(8))
                    background = GradientDrawable().apply {
                        setColor(card)
                        cornerRadius = dp(999).toFloat()
                        setStroke(dp(1), if (night) 0x663B82F6 else 0x333B82F6)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(8) }
                    setOnClickListener { action() }
                })
            }
            root.addView(HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(row)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) }
            })
        }

        // Tulis pertanyaan lalu kirim ke aplikasi utama.
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val input = EditText(this).apply {
            hint = "Tanya Jovi Mate…"
            textSize = 15f
            setTextColor(textColor)
            setHintTextColor(muted)
            maxLines = 3
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(inputBg)
                cornerRadius = dp(999).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val send: () -> Unit = {
            val question = input.text?.toString()?.trim().orEmpty()
            if (question.isEmpty()) {
                toast("Tulis dulu pertanyaannya ya.")
            } else {
                kirimKeAplikasiUtama(question)
            }
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) { send(); true } else false
        }
        inputRow.addView(input)
        inputRow.addView(Button(this).apply {
            text = "Kirim"
            isAllCaps = false
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(dp(20), dp(12), dp(20), dp(12))
            background = GradientDrawable().apply {
                colors = intArrayOf(0xFF3B82F6.toInt(), 0xFF8B5CF6.toInt())
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                cornerRadius = dp(999).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) }
            setOnClickListener { send() }
        })
        root.addView(inputRow)

        root.addView(Button(this).apply {
            text = "Tutup"
            isAllCaps = false
            textSize = 15f
            setTextColor(muted)
            background = null
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(6)
            }
            setOnClickListener { closeSheet() }
        })

        return root
    }

    /** Gelombang biru bergerak pelan dengan aksen kuning, digambar langsung di kanvas. */
    private inner class WaveView(context: Context) : View(context) {
        private var phase = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val path = Path()
        private var animator: ValueAnimator? = null

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
                duration = 2600
                repeatCount = ValueAnimator.INFINITE
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDetachedFromWindow() {
            animator?.cancel()
            animator = null
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val colors = intArrayOf(0xFF3B82F6.toInt(), 0xFF8B5CF6.toInt(), 0xFFF5B921.toInt())
            val midY = height / 2f
            for (i in colors.indices) {
                paint.color = colors[i]
                paint.alpha = 150 - i * 40
                paint.strokeWidth = dp(3 - min(i, 1)).toFloat()
                val amplitude = height * (0.30f - i * 0.07f)
                val shift = phase + i * 0.9f
                path.reset()
                var x = 0f
                while (x <= width) {
                    val t = x / max(width, 1).toFloat()
                    // Mengecil di ujung kiri-kanan, membesar di tengah.
                    val envelope = sin(t * Math.PI).toFloat()
                    val y = midY + sin(t * Math.PI * 4 + shift).toFloat() * amplitude * envelope
                    if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                    x += dp(4)
                }
                canvas.drawPath(path, paint)
            }
        }
    }

    // ------------------------------------------------------------------
    // Aksi kontekstual
    // ------------------------------------------------------------------

    private fun capabilityOn(id: String): Boolean =
        try { prefs.getBoolean("capability_$id", true) } catch (_: Exception) { true }

    private fun contextualActions(): List<Pair<String, () -> Unit>> {
        val text = screenText.trim()
        if (text.isEmpty()) return emptyList()
        val actions = mutableListOf<Pair<String, () -> Unit>>()

        if (capabilityOn("ringkas_layar")) actions += "Ringkas" to {
            kirimKeAplikasiUtama("Ringkas teks layar ini ya:\n" + text.take(2000))
        }
        actions += "Salin" to {
            try {
                getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("Teks layar", text))
                toast("Teks layar sudah disalin.")
            } catch (_: Exception) {
                toast("Maaf, teksnya belum bisa disalin.")
            }
        }
        actions += "Cari" to { cariDiWeb(snippet(text)) }
        if (looksLikePlace(text)) {
            actions += "Maps" to { bukaMaps(placeSnippet(text)) }
        }
        if (looksLikeSchedule(text)) {
            actions += "Kalender" to { tambahKeKalender(text) }
        }
        if (capabilityOn("terjemah_layar"))
            actions += "Terjemahkan" to { terjemahkan(text.take(500)) }
        return actions
    }

    private fun looksLikePlace(text: String): Boolean =
        Regex("(?i)(jalan|jl\\.|alamat|kecamatan|kabupaten|kelurahan|lokasi|maps|kode pos|\\brt\\s*\\d|\\brw\\s*\\d)")
            .containsMatchIn(text)

    private fun looksLikeSchedule(text: String): Boolean =
        Regex(
            "(?i)(\\b\\d{1,2}[:.]\\d{2}\\b|\\b\\d{1,2}[/-]\\d{1,2}([/-]\\d{2,4})?\\b" +
                "|senin|selasa|rabu|kamis|jumat|sabtu|minggu|besok|lusa|tanggal" +
                "|januari|februari|maret|april|mei|juni|juli|agustus|september|oktober|november|desember)"
        ).containsMatchIn(text)

    private fun snippet(text: String): String =
        text.lineSequence().map { it.trim() }.firstOrNull { it.length >= 4 }
            ?.take(120) ?: text.take(120)

    private fun placeSnippet(text: String): String {
        val placeWords = Regex("(?i)(jalan|jl\\.|alamat|kecamatan|kabupaten|kelurahan|lokasi)")
        return text.lineSequence().map { it.trim() }
            .firstOrNull { it.length >= 4 && placeWords.containsMatchIn(it) }
            ?.take(160) ?: snippet(text)
    }

    private fun cariDiWeb(query: String) {
        val webSearch = Intent(Intent.ACTION_WEB_SEARCH)
            .putExtra(SearchManager.QUERY, query)
        if (!bukaIntent(webSearch)) {
            bukaIntent(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))
        }
    }

    private fun bukaMaps(query: String) {
        val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query)))
        if (!bukaIntent(geo)) {
            bukaIntent(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(query))))
        }
    }

    private fun tambahKeKalender(text: String) {
        val begin = Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // Kalau ada jam tertulis (mis. 19.30), pakai jam itu hari ini/besok.
        Regex("\\b(\\d{1,2})[:.](\\d{2})\\b").find(text)?.let { match ->
            val hour = match.groupValues[1].toIntOrNull()
            val minute = match.groupValues[2].toIntOrNull()
            if (hour != null && minute != null && hour in 0..23 && minute in 0..59) {
                begin.set(Calendar.HOUR_OF_DAY, hour)
                begin.set(Calendar.MINUTE, minute)
                if (begin.timeInMillis <= System.currentTimeMillis()) {
                    begin.add(Calendar.DAY_OF_YEAR, 1)
                }
            }
        }
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
            putExtra(CalendarContract.Events.TITLE, snippet(text).take(80))
            putExtra(CalendarContract.Events.DESCRIPTION, text.take(500))
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin.timeInMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin.timeInMillis + 60 * 60 * 1000L)
        }
        bukaIntent(intent)
    }

    private fun terjemahkan(text: String) {
        val process = Intent(Intent.ACTION_PROCESS_TEXT).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_PROCESS_TEXT, text)
            putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
        }
        if (process.resolveActivity(packageManager) != null && bukaIntent(process)) return
        bukaIntent(Intent(Intent.ACTION_VIEW, Uri.parse(
            "https://translate.google.com/?sl=auto&tl=id&op=translate&text=" + Uri.encode(text)
        )))
    }

    /** Buka aplikasi lain; lembar ditutup dulu. Kembalikan false bila gagal. */
    private fun bukaIntent(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(packageManager) == null) return false
            closeSheet()
            startActivity(intent)
            true
        } catch (_: Exception) {
            toast("Belum ada aplikasi untuk membuka ini di HP kamu.")
            false
        }
    }

    private fun kirimKeAplikasiUtama(question: String) {
        try {
            prefs.edit()
                .putString(KEY_OVERLAY_QUESTION, question)
                .putString(KEY_OVERLAY_QUESTION_CONTEXT, screenText.take(2000))
                .apply()
        } catch (_: Exception) {}
        closeSheet()
        try {
            val intent = Intent().apply {
                component = ComponentName(packageName, MAIN_ACTIVITY)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(KEY_OVERLAY_QUESTION, question)
            }
            startActivity(intent)
        } catch (_: Exception) {
            toast("Pertanyaanmu sudah kusimpan, buka Jovi Mate untuk melihatnya ya.")
        }
    }

    // ------------------------------------------------------------------
    // Teks layar & pengaturan
    // ------------------------------------------------------------------

    private fun ambilTeksLayar(): String {
        var fresh = ""
        try {
            // Hanya membaca bila izin Baca Layar aktif DAN kemampuannya menyala.
            if (capabilityOn("baca_layar") && ScreenContextService.isEnabled(this)) {
                fresh = ScreenContextService.instance?.captureScreenText().orEmpty()
            }
        } catch (_: Exception) {
            fresh = ""
        }
        if (fresh.isNotBlank()) {
            try { prefs.edit().putString(KEY_LAST_SCREEN_TEXT, fresh.take(4000)).apply() }
            catch (_: Exception) {}
            return fresh.trim()
        }
        return try {
            prefs.getString(KEY_LAST_SCREEN_TEXT, "")?.trim().orEmpty()
        } catch (_: Exception) { "" }
    }

    private fun edgeEnabled(): Boolean = try {
        prefs.getBoolean(KEY_EDGE_ENABLED, true)
    } catch (_: ClassCastException) {
        when (prefs.all[KEY_EDGE_ENABLED]?.toString()?.lowercase()) {
            "false", "0", "tidak", "mati" -> false
            else -> true
        }
    }

    private fun edgeOnRight(): Boolean =
        when (prefs.all[KEY_EDGE_SIDE]?.toString()?.trim()?.lowercase()) {
            "left", "kiri", "start", "0", "false" -> false
            else -> true // "right"/"kanan" dan bawaan: tepi kanan
        }

    private fun edgeY(): Int {
        val fallback = (resources.displayMetrics.heightPixels * 0.38f).toInt()
        val raw = prefs.all[KEY_EDGE_Y] ?: return clampEdgeY(fallback)
        val value = when (raw) {
            is Int -> raw
            is Long -> raw.toInt()
            // Nilai kecil pecahan dianggap perbandingan tinggi layar (0..1).
            is Float -> if (raw in 0f..1f) (raw * resources.displayMetrics.heightPixels).toInt()
                else raw.toInt()
            is Double -> if (raw in 0.0..1.0) (raw * resources.displayMetrics.heightPixels).toInt()
                else raw.toInt()
            else -> raw.toString().toIntOrNull() ?: fallback
        }
        return clampEdgeY(value)
    }

    private fun clampEdgeY(y: Int): Int {
        val maxY = max(0, resources.displayMetrics.heightPixels - dp(120) - dp(24))
        return y.coerceIn(dp(24), max(dp(24), maxY))
    }

    private fun saveEdgeY(y: Int) {
        try {
            prefs.edit()
                .putInt(KEY_EDGE_Y, y)
                .putFloat(KEY_EDGE_Y_RATIO,
                    y.toFloat() / max(1, resources.displayMetrics.heightPixels))
                .apply()
        } catch (_: Exception) {}
    }

    private fun isNight(): Boolean {
        if (prefs.contains("dark_mode")) {
            try { return prefs.getBoolean("dark_mode", false) } catch (_: Exception) {}
        }
        // v8: gelap AMOLED bawaan; ikut HP hanya bila pengguna memilihnya.
        if (!prefs.getBoolean("dark_mode_follow", false)) return true
        val mask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mask == Configuration.UI_MODE_NIGHT_YES
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) {
        try { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() } catch (_: Exception) {}
    }

    companion object {
        private const val PREFS_NAME = "nova_prefs"
        private const val KEY_EDGE_SIDE = "edge_side"
        private const val KEY_EDGE_Y = "edge_y"
        private const val KEY_EDGE_Y_RATIO = "edge_y_ratio"
        private const val KEY_EDGE_ENABLED = "edge_enabled"
        private const val KEY_LAST_SCREEN_TEXT = "last_screen_text"
        private const val KEY_OVERLAY_QUESTION = "overlay_question"
        private const val KEY_OVERLAY_QUESTION_CONTEXT = "overlay_question_context"
        private const val MAIN_ACTIVITY = "com.novaai.app.ui.MainActivity"

        /** True selama bilah tepi sedang tampil. */
        @Volatile
        var isRunning: Boolean = false
            private set

        /**
         * Nyalakan bilah tepi. Aman dipanggil berulang (sekalian menyegarkan
         * sisi/posisi dari pengaturan). Bila izin tampil di atas aplikasi
         * lain belum ada atau bilah dimatikan, tidak terjadi apa-apa.
         */
        fun start(context: Context) {
            try {
                if (!Settings.canDrawOverlays(context)) return
                context.startService(Intent(context, EdgeOverlayService::class.java))
            } catch (_: Exception) {
                // Gagal diam-diam: bilah hanya tidak tampil.
            }
        }

        /** Matikan bilah tepi dan tutup lembar bantuan bila sedang terbuka. */
        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, EdgeOverlayService::class.java))
            } catch (_: Exception) {}
        }
    }
}

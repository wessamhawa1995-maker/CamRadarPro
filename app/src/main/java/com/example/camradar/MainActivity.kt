package com.example.camradar

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfDocument
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64
import android.util.Size
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : AppCompatActivity() {

    private val PREFS_NAME = "EvaAI_Pro_Prefs_v25"
    private val CONFIG_URL = "https://raw.githubusercontent.com/wessamhawa1995-maker/CamRadarPro/main/config.json"

    private fun decodeKey(b64: String): String =
        String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8).trim()

    private val apiKeys = CopyOnWriteArrayList(listOf(
        decodeKey("QVEuQWI4Uk42S0tpUzJYOHVXYXAtN1JQOHd5OWpIQmxRWVVUcHQ2bmtrVHNwaEIyaHlSM0E="),
        decodeKey("QVEuQWI4Uk42SjBST3M5Y0x2cFJWbktTSmFtZ255NTJpNEpIeWRUeEdTQVNZSVYydnlsOFE="),
        decodeKey("QVEuQWI4Uk42S3FIYzN2NVRINmItczU5a0lZT3VGTk84ZmxuU0ZUSkRYb2dIWEpVaVd3YlE="),
        decodeKey("QVEuQWI4Uk42THFoaDNmcFJUUU4wWG5ubzE5UTRCZ2hISTluT3RRUFN0OENkdXlyems2TUE="),
        decodeKey("QVEuQWI4Uk42S01jcktUZlhHSTZ2QXVzUUhGRmxlV2g0SFpiZVRwQUYzWGFYSWs3UGVab3c=")
    ))

    private var offerTitle = "اشتراك Eva AI VIP لمدة 3 شهور"
    private var offerPrice = "2$ فقط"
    private var channelUsername = "EvaAI_App"
    private var salesBotUsername = "EvaAI_Sales_bot"
    private var sponsorEnabled = false
    private var sponsorText = ""
    private var sponsorUsername = "EvaAI_Sales_bot"

    private lateinit var rootLayout: FrameLayout
    private lateinit var previewView: PreviewView
    private lateinit var frozenPreview: ImageView
    private lateinit var scanBoxView: InteractiveScanBox
    private lateinit var splashOverlay: FrameLayout

    private lateinit var resultCard: LinearLayout
    private lateinit var tvResultTitle: TextView
    private lateinit var tvResultBody: TextView
    private lateinit var resultScroll: ScrollView
    private lateinit var btnStopExplain: TextView
    private lateinit var btnCopyResult: TextView
    private lateinit var btnExportSheet: TextView
    private lateinit var tvExpandHint: TextView

    private lateinit var btnSettings: TextView
    private lateinit var btnHistory: TextView
    private lateinit var tvTrialBadge: TextView
    private lateinit var btnSound: TextView
    private lateinit var btnFlash: TextView
    private lateinit var btnFreeze: TextView

    private lateinit var zoomSeekBar: SeekBar
    private lateinit var tvZoomBadge: TextView

    private lateinit var tabInstant: TextView
    private lateinit var tabExplain: TextView
    private lateinit var tabSheet: TextView

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var cameraControl: CameraControl? = null
    private var cameraInfo: CameraInfo? = null
    private var imageAnalysis: ImageAnalysis? = null
    private lateinit var cameraExecutor: ExecutorService

    private var tts: TextToSpeech? = null
    private var geminiMediaPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var solveMode = 0 // 0: حل فوري, 1: مساعد الشرح, 2: ورقة أتمتة
    private var isMuted = false
    private var isFlashOn = false
    private var isFrozen = false
    private var isPanelExpanded = false
    private var currentZoomRatio = 1.0f

    private val isProcessingRequest = AtomicBoolean(false)
    private var lastRadarScanTime = 0L
    private var lastProcessedSig = 0L
    private var lastSameFrameTime = 0L
    private var lastAnswerText = ""
    private var currentFrameBitmap: Bitmap? = null

    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            handleGalleryImage(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cameraExecutor = Executors.newSingleThreadExecutor()

        initFastTTS()
        fetchRemoteConfig()
        buildModernInterface()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 101)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            Toast.makeText(this, "يرجى منح صلاحية الكاميرا ليعمل التطبيق", Toast.LENGTH_LONG).show()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dpF(value: Float): Float = value * resources.displayMetrics.density

    private fun initFastTTS() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ar")
                val femaleVoice = tts?.voices?.firstOrNull {
                    it.locale.language == "ar" && (it.name.contains("female", true) || it.name.contains("ard", true) || it.name.contains("ar-xa-x-ard", true))
                } ?: tts?.voices?.firstOrNull { it.locale.language == "ar" }
                if (femaleVoice != null) tts?.voice = femaleVoice
                tts?.setSpeechRate(1.22f)
                tts?.setPitch(1.08f)
            }
        }
    }

    private fun fetchRemoteConfig() {
        Thread {
            try {
                val url = URL("$CONFIG_URL?t=${System.currentTimeMillis()}")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                if (conn.responseCode == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().readText())
                    offerTitle = json.optString("offer_title", offerTitle)
                    offerPrice = json.optString("offer_price", offerPrice)
                    channelUsername = json.optString("channel_username", channelUsername)
                    salesBotUsername = json.optString("sponsor_username", salesBotUsername)
                    sponsorEnabled = json.optBoolean("sponsor_enabled", false)
                    sponsorText = json.optString("sponsor_text", "")
                    sponsorUsername = json.optString("sponsor_username", salesBotUsername)

                    val arr = json.optJSONArray("extra_keys")
                    if (arr != null && arr.length() > 0) {
                        val fresh = mutableListOf<String>()
                        for (i in 0 until arr.length()) {
                            val raw = arr.optString(i).trim()
                            val decoded = if (raw.startsWith("AQ.") || raw.startsWith("AIza")) raw else {
                                try { decodeKey(raw) } catch (_: Exception) { "" }
                            }
                            if (decoded.isNotEmpty()) fresh.add(decoded)
                        }
                        if (fresh.isNotEmpty()) {
                            apiKeys.clear()
                            apiKeys.addAll(fresh)
                        }
                    }
                }
            } catch (_: Exception) {}
        }.start()
    }

    private fun getEvaDeviceId(): String {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var saved = prefs.getString("eva_dev_id", null)
        if (saved.isNullOrEmpty()) {
            val androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "EVA2026"
            val hash = sha256Hex(androidId).substring(0, 6)
            saved = "EVA-$hash"
            prefs.edit().putString("eva_dev_id", saved).apply()
        }
        return saved
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02X".format(it) }
    }

    private fun isProActive(): Boolean {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val expiry = prefs.getLong("vip_expiry_ms", 0L)
        return System.currentTimeMillis() < expiry
    }

    private fun getRemainingFreeQuota(): Int {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val used = prefs.getInt("free_used_count", 0)
        return (10 - used).coerceAtLeast(0)
    }

    private fun checkAndConsumeQuota(): Boolean {
        if (isProActive()) return true
        val rem = getRemainingFreeQuota()
        if (rem <= 0) {
            runOnUiThread {
                updateTrialBadge()
                showModernVipSheet()
            }
            return false
        }
        return true
    }

    private fun consumeSilentQuota() {
        if (isProActive()) return
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val used = prefs.getInt("free_used_count", 0)
        prefs.edit().putInt("free_used_count", used + 1).apply()
        runOnUiThread { updateTrialBadge() }
    }

    private fun updateTrialBadge() {
        if (!::tvTrialBadge.isInitialized) return
        if (isProActive()) {
            val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val days = ((prefs.getLong("vip_expiry_ms", 0L) - System.currentTimeMillis()) / (1000L * 60 * 60 * 24)).coerceAtLeast(1)
            tvTrialBadge.text = "👑 VIP • $days يوم"
            tvTrialBadge.setTextColor(Color.parseColor("#FFD54F"))
        } else {
            val rem = getRemainingFreeQuota()
            tvTrialBadge.text = "🎁 مجاني: $rem/10"
            tvTrialBadge.setTextColor(if (rem > 2) Color.parseColor("#00E5FF") else Color.parseColor("#FF5252"))
        }
    }

    private fun createGlassPill(bgColor: String, strokeColor: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(bgColor))
            setStroke(dp(1), Color.parseColor(strokeColor))
            cornerRadius = dpF(radiusDp.toFloat())
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildModernInterface() {
        rootLayout = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#060911"))
        }

        previewView = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        rootLayout.addView(previewView)

        frozenPreview = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.parseColor("#060911"))
            visibility = View.GONE
        }
        rootLayout.addView(frozenPreview)

        scanBoxView = InteractiveScanBox(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        rootLayout.addView(scanBoxView)

        // شريط التحكم العلوي المكبّر (46dp)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(36), dp(12), dp(8))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP)
        }

        fun makeTopBtn(label: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 17f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = createGlassPill("#CC111827", "#38BDF8", 23)
                layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply {
                    marginEnd = dp(6)
                }
                setOnClickListener { onClick() }
            }
        }

        btnSettings = makeTopBtn("⚙️") { showModernSettingsSheet() }
        btnHistory = makeTopBtn("🕒") { showModernHistorySheet() }

        tvTrialBadge = TextView(this).apply {
            text = "🎁 مجاني: 10/10"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = createGlassPill("#CC111827", "#FFD54F", 22)
            layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { showModernVipSheet() }
        }

        btnFreeze = makeTopBtn("❄️") { toggleFreezeFrame() }
        btnSound = makeTopBtn("🔊") {
            isMuted = !isMuted
            btnSound.text = if (isMuted) "🔇" else "🔊"
            if (isMuted) stopAllSpeech(false)
        }
        btnFlash = makeTopBtn("⚡") { toggleTorch() }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
        }

        topBar.addView(btnSettings)
        topBar.addView(btnHistory)
        topBar.addView(tvTrialBadge)
        topBar.addView(btnFreeze)
        topBar.addView(btnSound)
        topBar.addView(btnFlash)
        rootLayout.addView(topBar)

        // البوكس العلوي التفاعلي الكبير للنتائج والشرح
        resultCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EA0D1422"))
                setStroke(dp(1), Color.parseColor("#38BDF8"))
                cornerRadius = dpF(24f)
            }
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP).apply {
                topMargin = dp(90)
                leftMargin = dp(12)
                rightMargin = dp(12)
            }
            setOnClickListener { togglePanelExpand() }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        tvResultTitle = TextView(this).apply {
            text = "⚡ جاهز للحل الفوري"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#38BDF8"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        btnStopExplain = TextView(this).apply {
            text = "⏹ إيقاف"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EF4444"))
                cornerRadius = dpF(16f)
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { stopAllSpeech(true) }
        }

        btnCopyResult = TextView(this).apply {
            text = "📋 نسخ"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(dp(10), dp(6), dp(10), dp(6))
            visibility = View.GONE
            background = createGlassPill("#1E293B", "#475569", 16)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { copyTextToClipboard(lastAnswerText) }
        }

        btnExportSheet = TextView(this).apply {
            text = "📥 حفظ PDF/صورة"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#10B981"))
            setPadding(dp(10), dp(6), dp(10), dp(6))
            visibility = View.GONE
            background = createGlassPill("#064E3B", "#10B981", 16)
            setOnClickListener { showExportOptionsSheet() }
        }

        headerRow.addView(tvResultTitle)
        headerRow.addView(btnStopExplain)
        headerRow.addView(btnCopyResult)
        headerRow.addView(btnExportSheet)
        resultCard.addView(headerRow)

        resultScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)).apply {
                topMargin = dp(6)
            }
        }

        tvResultBody = TextView(this).apply {
            text = "وجّه الكاميرا نحو السؤال أو اختر صورة من الاستوديو..."
            textSize = 15.5f
            setTextColor(Color.parseColor("#F1F5F9"))
            setLineSpacing(dpF(4f), 1.0f)
            setOnClickListener { togglePanelExpand() }
        }
        resultScroll.addView(tvResultBody)
        resultCard.addView(resultScroll)

        // مؤشر توسيع/طيّ تفاعلي واضح في أسفل البوكس العلوي
        val expandBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(2))
            setOnClickListener { togglePanelExpand() }
        }

        val dragPill = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#64748B"))
                cornerRadius = dpF(4f)
            }
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(4))
        }

        tvExpandHint = TextView(this).apply {
            text = "اضغط لتوسيع الشرح ⌄"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, 0)
        }

        expandBar.addView(dragPill)
        expandBar.addView(tvExpandHint)
        resultCard.addView(expandBar)
        rootLayout.addView(resultCard)
        // 4. شريط التحكم السفلي (التبويبات + أزرار الاستوديو والالتقاط وتصدير PDF والطريقة)
        val bottomPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#CC0D131F"), Color.parseColor("#F5070B12"))
            ).apply {
                cornerRadii = floatArrayOf(dp(26).toFloat(), dp(26).toFloat(), dp(26).toFloat(), dp(26).toFloat(), 0f, 0f, 0f, 0f)
                setStroke(dp(1), Color.parseColor("#28FFFFFF"))
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }

        // شريط التقريب (Zoom Slider) العصري
        val zoomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), dp(10))
        }
        val tvZoomLabel = TextView(this).apply {
            text = "1.0x"
            textSize = 12.5f
            setTextColor(Color.parseColor("#00E5FF"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, dp(10), 0)
        }
        val seekZoom = SeekBar(this).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#00E5FF"))
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#42B777"))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val minZ = camera?.cameraInfo?.zoomState?.value?.minZoomRatio ?: 1.0f
                    val maxZ = (camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 5.0f).coerceAtMost(8.0f)
                    val targetZ = minZ + (progress / 100f) * (maxZ - minZ)
                    currentZoomRatio = targetZ
                    camera?.cameraControl?.setZoomRatio(targetZ)
                    tvZoomLabel.text = String.format(Locale.US, "%.1fx", targetZ)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        zoomRow.addView(tvZoomLabel)
        zoomRow.addView(seekZoom)
        bottomPanel.addView(zoomRow)

        // تبويبات الأوضاع الثلاثة بالمصطلحات الجديدة
        val tabsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#182234"))
                cornerRadius = dp(18).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        fun createModeTab(label: String, modeIndex: Int): TextView {
            return TextView(this).apply {
                text = label
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(10), dp(6), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { switchSolveMode(modeIndex) }
            }
        }

        tabInstant = createModeTab("⚡ حل فوري", 0)
        tabExplain = createModeTab("🎙️ مساعد الشرح", 1)
        tabSheet = createModeTab("📄 ورقة أتمتة", 2)
        tabsRow.addView(tabInstant)
        tabsRow.addView(tabExplain)
        tabsRow.addView(tabSheet)
        bottomPanel.addView(tabsRow)

        // صف الأزرار السفلية (الاستوديو + التقط الآن + تصدير PDF/صورة + الطريقة)
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val btnGallery = TextView(this).apply {
            text = "🖼️ استوديو"
            textSize = 13f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            setOnClickListener {
                val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                galleryLauncher.launch(intent)
            }
        }

        val btnCapture = TextView(this).apply {
            text = "📸 التقط الآن"
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#42B777"), Color.parseColor("#2B8A9E"))
            ).apply {
                cornerRadius = dp(18).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
                marginEnd = dp(8)
            }
            setOnClickListener { captureCurrentFrameNow() }
        }

        val btnExportPdf = TextView(this).apply {
            text = "📑 تصدير"
            textSize = 13f
            setTextColor(Color.parseColor("#FFD54F"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(11), dp(12), dp(11), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#66FFD54F"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
            setOnClickListener { showExportOptionsSheet() }
        }

        val btnGuide = TextView(this).apply {
            text = "❓"
            textSize = 14f
            setTextColor(Color.parseColor("#00E5FF"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#4400E5FF"))
            }
            setOnClickListener { showModernGuideSheet() }
        }

        actionsRow.addView(btnGallery)
        actionsRow.addView(btnCapture)
        actionsRow.addView(btnExportPdf)
        actionsRow.addView(btnGuide)
        bottomPanel.addView(actionsRow)
        rootLayout.addView(bottomPanel)

        // 5. شاشة البداية (Splash Screen) باللوجو المتوهج المتحرك فقط بدون أي كتابة
        splashOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#070B12"))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            elevation = dp(30).toFloat()
        }
        val logoView = EvaGlowingLogoView(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(150), dp(150), Gravity.CENTER)
            scaleX = 0.7f
            scaleY = 0.7f
            alpha = 0f
        }
        splashOverlay.addView(logoView)
        rootLayout.addView(splashOverlay)

        logoView.animate()
            .alpha(1f)
            .scaleX(1.05f)
            .scaleY(1.05f)
            .setDuration(650)
            .withEndAction {
                logoView.animate().scaleX(1.0f).scaleY(1.0f).setDuration(300).start()
            }
            .start()

        mainHandler.postDelayed({
            splashOverlay.animate()
                .alpha(0f)
                .setDuration(450)
                .withEndAction { splashOverlay.visibility = View.GONE }
                .start()
        }, 1650)

        switchSolveMode(0)
    }

    private fun switchSolveMode(mode: Int) {
        solveMode = mode
        stopAllSpeechPlayback()
        collapseTopPanel()
        val tabs = listOf(tabInstant to 0, tabExplain to 1, tabSheet to 2)
        for ((tab, idx) in tabs) {
            if (idx == mode) {
                tab.setTextColor(Color.WHITE)
                tab.typeface = Typeface.DEFAULT_BOLD
                tab.background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(Color.parseColor("#42B777"), Color.parseColor("#3B82F6"))
                ).apply { cornerRadius = dp(14).toFloat() }
            } else {
                tab.setTextColor(Color.parseColor("#94A3B8"))
                tab.typeface = Typeface.DEFAULT
                tab.background = null
            }
        }
        tvStatus.text = when (mode) {
            0 -> "⚡ وضع الحل الفوري شغّال — وجّه الكاميرا نحو السؤال"
            1 -> "🎙️ مساعد الشرح السوري جاهز — وجّه الكاميرا أو التقط صورة"
            else -> "📄 وضع ورقة الأتمتة — صوّر الورقة لحلها وتصديرها PDF"
        }
    }

    private fun toggleTopPanelExpand() {
        isPanelExpanded = !isPanelExpanded
        if (isPanelExpanded) {
            tvResultBody.maxLines = 18
            tvExpandHint.text = "طيّ ⌃"
        } else {
            tvResultBody.maxLines = 2
            tvExpandHint.text = "توسيع ⌄"
        }
    }

    private fun expandTopPanel() {
        isPanelExpanded = true
        tvResultBody.maxLines = 18
        tvExpandHint.text = "طيّ ⌃"
    }

    private fun collapseTopPanel() {
        isPanelExpanded = false
        tvResultBody.maxLines = 2
        tvExpandHint.text = "توسيع ⌄"
    }

    private fun toggleTorch() {
        val cam = camera ?: return
        if (!cam.cameraInfo.hasFlashUnit()) {
            Toast.makeText(this, "الفلاش غير مدعوم في هذا الجهاز", Toast.LENGTH_SHORT).show()
            return
        }
        isTorchOn = !isTorchOn
        cam.cameraControl.enableTorch(isTorchOn)
        btnFlash.background = createCircleGlassBg(if (isTorchOn) "#55FFD54F" else "#22FFFFFF")
    }

    private fun toggleFreezeScreen() {
        if (!isFrozen) {
            val bmp = previewView.bitmap ?: return
            isFrozen = true
            frozenPreview.setImageBitmap(bmp)
            frozenPreview.visibility = View.VISIBLE
            btnFreeze.background = createCircleGlassBg("#6600E5FF")
            tvStatus.text = "❄️ الشاشة مثبّتة — اضغط ❄️ لإعادة البث الحي"
        } else {
            isFrozen = false
            frozenPreview.visibility = View.GONE
            btnFreeze.background = createCircleGlassBg("#22FFFFFF")
            tvStatus.text = "🎥 تم استئناف البث المباشر للكاميرا"
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                imageAnalysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(960, 1280))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build().also { analysis ->
                        analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                            processRadarFrame(imageProxy)
                        }
                    }

                val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                cameraProvider?.unbindAll()
                camera = cameraProvider?.bindToLifecycle(this, cameraSelector, preview, imageAnalysis)
                camera?.cameraControl?.setZoomRatio(currentZoomRatio)
            } catch (e: Exception) {
                runOnUiThread { tvStatus.text = "⚠️ تعذّر تشغيل الكاميرا: ${e.message}" }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun processRadarFrame(imageProxy: ImageProxy) {
        try {
            if (solveMode != 0 || isFrozen || isProcessingRequest.get()) {
                imageProxy.close()
                return
            }
            val now = System.currentTimeMillis()
            if (now - lastRadarScanTime < 750L) {
                imageProxy.close()
                return
            }
            val bmp = imageProxyToBitmap(imageProxy)
            imageProxy.close()
            if (bmp == null) return

            val sig = computeFrameSignature(bmp)
            if (sig == lastProcessedSig && (now - lastSameFrameTime) < 6000L) {
                return
            }
            lastRadarScanTime = now
            lastProcessedSig = sig
            lastSameFrameTime = now

            runOnUiThread {
                triggerCaptureFeedback()
                tvStatus.text = "⚡ جاري القراءة والحل الفوري..."
            }
            sendBitmapToGemini(bmp, isAutoRadar = true)
        } catch (_: Exception) {
            try { imageProxy.close() } catch (_: Exception) {}
        }
    }

    private fun captureCurrentFrameNow() {
        if (isProcessingRequest.get()) {
            Toast.makeText(this, "جاري معالجة اللقطة الحالية...", Toast.LENGTH_SHORT).show()
            return
        }
        val bmp = if (isFrozen && frozenPreview.drawable is BitmapDrawable) {
            (frozenPreview.drawable as BitmapDrawable).bitmap
        } else {
            previewView.bitmap
        }
        if (bmp == null) {
            Toast.makeText(this, "انتظر لحظة حتى تجهز الكاميرا", Toast.LENGTH_SHORT).show()
            return
        }
        triggerCaptureFeedback()
        tvStatus.text = when (solveMode) {
            0 -> "⚡ جاري استخراج الحل الفوري..."
            1 -> "🎙️ مساعد الشرح يحلّل الصورة باللهجة السورية..."
            else -> "📄 جاري حل ورقة الأتمتة بالكامل..."
        }
        expandTopPanel()
        sendBitmapToGemini(bmp, isAutoRadar = false)
    }

    private fun handleGalleryUri(uri: Uri) {
        try {
            val stream = contentResolver.openInputStream(uri)
            val bmp = BitmapFactory.decodeStream(stream)
            stream?.close()
            if (bmp != null) {
                isFrozen = true
                frozenPreview.setImageBitmap(bmp)
                frozenPreview.visibility = View.VISIBLE
                btnFreeze.background = createCircleGlassBg("#6600E5FF")
                expandTopPanel()
                tvStatus.text = "🖼️ جاري تحليل صورة الاستوديو..."
                sendBitmapToGemini(bmp, isAutoRadar = false)
            }
        } catch (_: Exception) {
            Toast.makeText(this, "تعذّر فتح الصورة من الاستوديو", Toast.LENGTH_SHORT).show()
        }
    }

    private fun triggerCaptureFeedback() {
        try {
            val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib?.vibrate(45)
            }
            resultCard.background = GradientDrawable().apply {
                setColor(Color.parseColor("#E80E1624"))
                cornerRadius = dp(22).toFloat()
                setStroke(dp(2), Color.parseColor("#42B777"))
            }
            mainHandler.postDelayed({
                resultCard.background = GradientDrawable().apply {
                    setColor(Color.parseColor("#E60D131F"))
                    cornerRadius = dp(22).toFloat()
                    setStroke(dp(1), Color.parseColor("#3500E5FF"))
                }
            }, 350)
        } catch (_: Exception) {}
    }

    private fun prepareFastGrayscaleWebpBase64(src: Bitmap): String {
        val targetW = if (solveMode == 0) 640 else 1024
        val scale = if (src.width > targetW) targetW.toFloat() / src.width else 1f
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        val resized = Bitmap.createScaledBitmap(src, w, h, true)

        val finalBmp = if (solveMode == 0) {
            val grayBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(grayBmp)
            val paint = Paint()
            val cm = ColorMatrix().apply { setSaturation(0f) }
            paint.colorFilter = ColorMatrixColorFilter(cm)
            canvas.drawBitmap(resized, 0f, 0f, paint)
            grayBmp
        } else {
            resized
        }

        val out = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val quality = if (solveMode == 0) 58 else 82
        finalBmp.compress(format, quality, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun buildPromptForMode(): String {
        return when (solveMode) {
            0 -> "اقرأ السؤال الموجود في الصورة وأعطني الإجابة النهائية الصحيحة مباشرة باختصار شديد (سطر واحد أو سطرين فقط بدون مقدمات أو رموز)."
            1 -> "أنتِ مساعدة ذكية اسمك إيفا تشرحين للمستخدم ما تراه الكاميرا باللهجة السورية العامية الحلوة والبسيطة والمختصرة جداً (بدون فصحى رسمية وبدون حشو). إذا كان سؤالاً أعطي الجواب الصح فوراً واشرحي السبب بجملتين سلسات. وإذا كانت ورقة بلغة أجنبية كالإنجليزية ترجمي فكرتها واشرحيها بالسوري العامي ببساطة. ممنوع استخدام أي نجوم أو رموز أو تعداد نقطي، واستخدمي الفواصل والنقاط فقط ليكون النطق الصوتي طبيعياً."
            else -> "حل جميع أسئلة الأتمتة والاختيارات الموجودة في الورقة بالترتيب المرقّم (1، 2، 3...) مع ذكر رقم السؤال والإجابة الصحيحة وسبب مختصر جداً باللهجة السورية المبسطة لكل سؤال، بدون أي رموز ماركداون أو نجوم."
        }
    }

    private fun sendBitmapToGemini(bitmap: Bitmap, isAutoRadar: Boolean) {
        if (!hasAvailableQuota()) {
            runOnUiThread {
                tvStatus.text = "🔒 انتهت المحاولات المجانية — فعّل اشتراك VIP"
                showModernVipSheet()
            }
            return
        }

        isProcessingRequest.set(true)
        val currentMode = solveMode

        Thread {
            try {
                val base64Img = prepareFastGrayscaleWebpBase64(bitmap)
                val promptText = buildPromptForMode()
                var successAnswer: String? = null
                var lastErrCode = 0

                val keysSnapshot = apiKeys.toList()
                for (key in keysSnapshot) {
                    if (key.isBlank()) continue
                    try {
                        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
                        val conn = (url.openConnection() as HttpURLConnection).apply {
                            requestMethod = "POST"
                            setRequestProperty("Content-Type", "application/json")
                            setRequestProperty("x-goog-api-key", key)
                            connectTimeout = 12000
                            readTimeout = if (currentMode == 2) 40000 else 15000
                            doOutput = true
                        }

                        val inlineData = JSONObject().apply {
                            put("mime_type", "image/webp")
                            put("data", base64Img)
                        }
                        val parts = JSONArray().apply {
                            put(JSONObject().put("text", promptText))
                            put(JSONObject().put("inline_data", inlineData))
                        }
                        val body = JSONObject().put(
                            "contents",
                            JSONArray().put(JSONObject().put("parts", parts))
                        )

                        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                        val code = conn.responseCode
                        lastErrCode = code

                        if (code == 200) {
                            val resp = conn.inputStream.bufferedReader().readText()
                            val json = JSONObject(resp)
                            val text = json.getJSONArray("candidates")
                                .getJSONObject(0)
                                .getJSONObject("content")
                                .getJSONArray("parts")
                                .getJSONObject(0)
                                .getString("text")
                                .replace(Regex("[*#_`~]"), "")
                                .trim()
                            if (text.isNotEmpty()) {
                                successAnswer = text
                                break
                            }
                        }
                    } catch (_: Exception) {}
                }

                runOnUiThread {
                    isProcessingRequest.set(false)
                    if (successAnswer != null) {
                        lastAnswerText = successAnswer!!
                        consumeOneQuota()
                        tvResultBody.text = successAnswer
                        tvStatus.text = "✅ تم الحل بنجاح"
                        saveHistoryEntry(successAnswer!!)
                        if (currentMode == 1 || currentMode == 2) {
                            expandTopPanel()
                            speakWithGeminiFemaleVoice(successAnswer!!)
                        } else {
                            speakFastDeviceFemaleVoice(successAnswer!!)
                        }
                    } else if (!isAutoRadar) {
                        tvStatus.text = "⚠️ تعذّر الاتصال (رمز $lastErrCode) — تأكد من الإنترنت"
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    isProcessingRequest.set(false)
                    if (!isAutoRadar) tvStatus.text = "⚠️ خطأ: ${e.message}"
                }
            }
        }.start()
    }

    private fun speakFastDeviceFemaleVoice(rawText: String) {
        if (isMuted) return
        val clean = rawText.replace(Regex("[*#_•`~]"), "").replace("
", "، ").trim()
        if (clean.isEmpty()) return
        btnStopExplain.visibility = View.VISIBLE
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "EVA_FAST")
    }

    private fun speakWithGeminiFemaleVoice(rawText: String) {
        if (isMuted) return
        val clean = rawText.replace(Regex("[*#_•`~]"), "").replace("
", "، ").trim()
        if (clean.isEmpty()) return

        btnStopExplain.visibility = View.VISIBLE
        Thread {
            var played = false
            for (key in apiKeys.toList()) {
                if (key.isBlank()) continue
                try {
                    val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("x-goog-api-key", key)
                        connectTimeout = 15000
                        readTimeout = 25000
                        doOutput = true
                    }

                    val voiceCfg = JSONObject().put(
                        "prebuiltVoiceConfig",
                        JSONObject().put("voiceName", "Aoede")
                    )
                    val speechCfg = JSONObject().put(
                        "voiceConfig",
                        voiceCfg
                    )
                    val genCfg = JSONObject().apply {
                        put("responseModalities", JSONArray().put("AUDIO"))
                        put("speechConfig", speechCfg)
                    }
                    val prompt = "اقرئي النص التالي بصوت بنت سورية دافئ وطبيعي وعفوي: $clean"
                    val body = JSONObject().apply {
                        put("contents", JSONArray().put(
                            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                        ))
                        put("generationConfig", genCfg)
                    }

                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

                    if (conn.responseCode == 200) {
                        val resp = conn.inputStream.bufferedReader().readText()
                        val inlineData = JSONObject(resp)
                            .getJSONArray("candidates").getJSONObject(0)
                            .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
                            .getJSONObject("inlineData")

                        val audioBytes = Base64.decode(inlineData.getString("data"), Base64.DEFAULT)
                        val wavBytes = if (audioBytes.size > 4 && audioBytes[0] == 'R'.code.toByte()) {
                            audioBytes
                        } else {
                            wrapPcmToWav(audioBytes, 24000)
                        }

                        val tempFile = File(cacheDir, "eva_syrian_voice.wav")
                        tempFile.writeBytes(wavBytes)

                        runOnUiThread {
                            try {
                                geminiMediaPlayer?.release()
                                geminiMediaPlayer = MediaPlayer().apply {
                                    setDataSource(tempFile.absolutePath)
                                    setOnCompletionListener {
                                        btnStopExplain.visibility = View.GONE
                                    }
                                    prepare()
                                    start()
                                }
                            } catch (_: Exception) {}
                        }
                        played = true
                        break
                    }
                } catch (_: Exception) {}
            }

            if (!played) {
                runOnUiThread {
                    tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "EVA_FALLBACK")
                }
            }
        }.start()
    }

    private fun stopAllSpeechPlayback() {
        try {
            geminiMediaPlayer?.stop()
            geminiMediaPlayer?.release()
        } catch (_: Exception) {}
        geminiMediaPlayer = null
        try { tts?.stop() } catch (_: Exception) {}
        if (::btnStopExplain.isInitialized) {
            btnStopExplain.visibility = View.GONE
        }
    }

    private fun wrapPcmToWav(pcmData: ByteArray, sampleRate: Int): ByteArray {
        val totalDataLen = pcmData.size + 36
        val byteRate = sampleRate * 2
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte(); header[5] = (totalDataLen shr 8 and 0xff).toByte()
        header[6] = (totalDataLen shr 16 and 0xff).toByte(); header[7] = (totalDataLen shr 24 and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[20] = 1; header[22] = 1
        header[24] = (sampleRate and 0xff).toByte(); header[25] = (sampleRate shr 8 and 0xff).toByte()
        header[26] = (sampleRate shr 16 and 0xff).toByte(); header[27] = (sampleRate shr 24 and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte(); header[29] = (byteRate shr 8 and 0xff).toByte()
        header[30] = (byteRate shr 16 and 0xff).toByte(); header[31] = (byteRate shr 24 and 0xff).toByte()
        header[32] = 2; header[34] = 16
        header[36] = 'd'.code.toByte(); header[37] = 'a'.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (pcmData.size and 0xff).toByte(); header[41] = (pcmData.size shr 8 and 0xff).toByte()
        header[42] = (pcmData.size shr 16 and 0xff).toByte(); header[43] = (pcmData.size shr 24 and 0xff).toByte()
        return header + pcmData
    }

    // تصدير الإجابة أو ورقة الأتمتة كملف PDF أو صورة
    private fun showExportOptionsSheet() {
        val textToExport = lastAnswerText.trim()
        if (textToExport.isEmpty()) {
            Toast.makeText(this, "لا يوجد حل جاهز للتصدير بعد — صوّر ورقة أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        val dialog = createModernBottomSheetDialog()
        val container = createBottomSheetContainer("تصدير الحل / ورقة الأتمتة")

        val btnPdf = createModernActionButton("📄 حفظ ومشاركة كملف PDF", "#42B777") {
            dialog.dismiss()
            exportAnswerAsPdf(textToExport)
        }
        val btnImg = createModernActionButton("🖼️ حفظ ومشاركة كصورة PNG", "#3B82F6") {
            dialog.dismiss()
            exportAnswerAsImage(textToExport)
        }

        container.addView(btnPdf)
        container.addView(btnImg)
        dialog.setContentView(container)
        dialog.show()
    }

    private fun exportAnswerAsPdf(content: String) {
        try {
            val pdfDoc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            val canvas = page.canvas

            val bgPaint = Paint().apply { color = Color.WHITE }
            canvas.drawRect(0f, 0f, 595f, 842f, bgPaint)

            val headerPaint = Paint().apply {
                color = Color.parseColor("#0F172A")
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText("Eva AI - ورقة الحلول المعتمدة", 40f, 50f, headerPaint)

            val textPaint = TextPaint().apply {
                color = Color.parseColor("#1E293B")
                textSize = 13.5f
                isAntiAlias = true
            }
            val staticLayout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                StaticLayout.Builder.obtain(content, 0, content.length, textPaint, 515)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(6f, 1.15f)
                    .build()
            } else {
                @Suppress("DEPRECATION")
                StaticLayout(content, textPaint, 515, Layout.Alignment.ALIGN_NORMAL, 1.15f, 6f, false)
            }

            canvas.save()
            canvas.translate(40f, 80f)
            staticLayout.draw(canvas)
            canvas.restore()

            pdfDoc.finishPage(page)
            val file = File(cacheDir, "Eva_AI_Solution_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { pdfDoc.writeTo(it) }
            pdfDoc.close()

            shareExportedFile(file, "application/pdf")
        } catch (e: Exception) {
            Toast.makeText(this, "خطأ في إنشاء PDF: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun exportAnswerAsImage(content: String) {
        try {
            val textPaint = TextPaint().apply {
                color = Color.WHITE
                textSize = 36f
                isAntiAlias = true
            }
            val width = 1080
            val staticLayout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                StaticLayout.Builder.obtain(content, 0, content.length, textPaint, width - 120)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(12f, 1.2f)
                    .build()
            } else {
                @Suppress("DEPRECATION")
                StaticLayout(content, textPaint, width - 120, Layout.Alignment.ALIGN_NORMAL, 1.2f, 12f, false)
            }

            val height = (staticLayout.height + 220).coerceAtLeast(600)
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.parseColor("#0B111E"))

            val titlePaint = Paint().apply {
                color = Color.parseColor("#42B777")
                textSize = 42f
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText("Eva AI • الحل المعتمد", 60f, 85f, titlePaint)

            canvas.save()
            canvas.translate(60f, 140f)
            staticLayout.draw(canvas)
            canvas.restore()

            val file = File(cacheDir, "Eva_AI_Card_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            shareExportedFile(file, "image/png")
        } catch (e: Exception) {
            Toast.makeText(this, "خطأ في إنشاء الصورة: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareExportedFile(file: File, mimeType: String) {
        try {
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "مشاركة أو حفظ الملف"))
        } catch (e: Exception) {
            Toast.makeText(this, "تم حفظ الملف في: ${file.name}", Toast.LENGTH_LONG).show()
        }
    }

    // القوائم المنزلقة الحديثة (Modern Bottom Sheets)
    private fun createModernBottomSheetDialog(): Dialog {
        return Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            window?.setGravity(Gravity.BOTTOM)
        }
    }

    private fun createBottomSheetContainer(titleText: String): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(24))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111827"))
                cornerRadii = floatArrayOf(dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), 0f, 0f, 0f, 0f)
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            val handle = View(this@MainActivity).apply {
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#55FFFFFF"))
                    cornerRadius = dp(4).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(5)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(14)
                }
            }
            val tvTitle = TextView(this@MainActivity).apply {
                text = titleText
                textSize = 18f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(14))
            }
            addView(handle)
            addView(tvTitle)
        }
    }

    private fun createModernActionButton(label: String, bgHex: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 14.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(16).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            setOnClickListener { onClick() }
        }
    }

    private fun showModernHistorySheet() {
        val dialog = createModernBottomSheetDialog()
        val container = createBottomSheetContainer("📚 سجل الحلول الذكي")

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(340))
        }
        val listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val arr = JSONArray(prefs.getString("history_json", "[]"))
        if (arr.length() == 0) {
            listLayout.addView(TextView(this).apply {
                text = "لا توجد حلول محفوظة بعد"
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
                setPadding(0, dp(30), 0, dp(30))
            })
        } else {
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val ans = item.optString("text")
                val time = item.optString("time")
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#1E293B"))
                        cornerRadius = dp(16).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(10) }
                    setOnClickListener {
                        copyTextToClipboard(ans)
                        Toast.makeText(this@MainActivity, "تم نسخ الحل من السجل", Toast.LENGTH_SHORT).show()
                    }
                }
                card.addView(TextView(this).apply {
                    text = time
                    textSize = 11f
                    setTextColor(Color.parseColor("#00E5FF"))
                })
                card.addView(TextView(this).apply {
                    text = ans
                    textSize = 13.5f
                    setTextColor(Color.WHITE)
                    maxLines = 4
                })
                listLayout.addView(card)
            }
        }
        scroll.addView(listLayout)
        container.addView(scroll)

        if (arr.length() > 0) {
            container.addView(createModernActionButton("🗑️ مسح السجل بالكامل", "#DC2626") {
                prefs.edit().putString("history_json", "[]").apply()
                dialog.dismiss()
                Toast.makeText(this, "تم مسح السجل", Toast.LENGTH_SHORT).show()
            })
        }
        dialog.setContentView(container)
        dialog.show()
    }

    private fun showModernVipSheet() {
        val dialog = createModernBottomSheetDialog()
        val container = createBottomSheetContainer("⚙️ الإعدادات واشتراك Eva AI VIP")

        val devId = getEvaDeviceId()
        val tvDev = TextView(this).apply {
            text = "كود جهازك الفريد:
$devId
(اضغط للنسخ)"
            textSize = 14f
            setTextColor(Color.parseColor("#00E5FF"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(16).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            setOnClickListener {
                copyTextToClipboard(devId)
                Toast.makeText(this@MainActivity, "تم نسخ كود الجهاز: $devId", Toast.LENGTH_SHORT).show()
            }
        }
        container.addView(tvDev)

        val etCode = EditText(this).apply {
            hint = "أدخل شيفرة التفعيل PRO-XXXX-XXXX"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F172A"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#42B777"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        container.addView(etCode)

        container.addView(createModernActionButton("✅ تفعيل اشتراك VIP الآن", "#42B777") {
            val code = etCode.text.toString().trim().uppercase()
            if (verifyVipCode(devId, code)) {
                val expiry = System.currentTimeMillis() + (90L * 24 * 60 * 60 * 1000)
                prefs.edit().putLong("vip_expiry", expiry).apply()
                updateTrialBadge()
                dialog.dismiss()
                Toast.makeText(this, "🎉 مبروك! تم تفعيل VIP لمدة 3 شهور", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "❌ كود التفعيل غير صحيح لهذا الجهاز", Toast.LENGTH_SHORT).show()
            }
        })

        container.addView(createModernActionButton("💬 طلب كود التفعيل عبر تلغرام ($offerPrice)", "#2563EB") {
            copyTextToClipboard(devId)
            openTelegramLink("https://t.me/$salesBotUsername")
        })

        container.addView(createModernActionButton("📢 قناة التحديثات الرسمية @$channelUsername", "#1E293B") {
            openTelegramLink("https://t.me/$channelUsername")
        })

        container.addView(TextView(this).apply {
            text = "تطوير وبرمجة: وسام حوا • Eva AI v2.5"
            textSize = 11.5f
            setTextColor(Color.parseColor("#64748B"))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        })

        dialog.setContentView(container)
        dialog.show()
    }

    private fun showModernGuideSheet() {
        val dialog = createModernBottomSheetDialog()
        val container = createBottomSheetContainer("✨ طريقة استخدام Eva AI")

        val guideText = TextView(this).apply {
            text = "⚡ حل فوري:
وجّه الكاميرا نحو أي سؤال وسيتم قراءته وحله تلقائياً في أجزاء من الثانية.

" +
                   "🎙️ مساعد الشرح:
اضغط (التقط الآن) أو اختر صورة من الاستوديو لتشرح لك إيفا الحل أو تترجم أي ورقة أجنبية باللهجة السورية الحلوة.

" +
                   "📄 ورقة أتمتة وتصدير:
صوّر ورقة أسئلة كاملة لتحصل على الحل المرقّم وتصدّره كملف PDF أو صورة بضغطة زر.

" +
                   "❄️ تثبيت الشاشة:
اضغط أيقونة الثلج في الأعلى لتجميد الكاميرا وقراءة الشرح براحتك."
            textSize = 13.5f
            setTextColor(Color.parseColor("#E2E8F0"))
            setLineSpacing(6f, 1.15f)
            setPadding(dp(8), dp(6), dp(8), dp(16))
        }
        container.addView(guideText)
        container.addView(createModernActionButton("فهمت، لنبدأ!", "#42B777") { dialog.dismiss() })
        dialog.setContentView(container)
        dialog.show()
    }

    // دوال مساعدة (الحصة، التشفير، السجل، الكاميرا)
    private fun getEvaDeviceId(): String {
        var id = prefs.getString("eva_device_id", null)
        if (id == null) {
            val androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "DEV"
            val hash = sha256Hex(androidId).take(6)
            id = "EVA-$hash"
            prefs.edit().putString("eva_device_id", id).apply()
        }
        return id
    }

    private fun verifyVipCode(deviceId: String, code: String): Boolean {
        val raw = "$deviceId|90D|WESAM_EVA_AI_2026_PRO_SECRET"
        val hex = sha256Hex(raw)
        val expected = "PRO-${hex.substring(0, 4)}-${hex.substring(4, 8)}"
        return code == expected
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02X".format(it) }
    }

    private fun isVipActive(): Boolean {
        return System.currentTimeMillis() < prefs.getLong("vip_expiry", 0L)
    }

    private fun getRemainingFreeTries(): Int {
        val used = prefs.getInt("free_used_count", 0)
        return (10 - used).coerceAtLeast(0)
    }

    private fun hasAvailableQuota(): Boolean {
        return isVipActive() || getRemainingFreeTries() > 0
    }

    private fun consumeOneQuota() {
        if (!isVipActive()) {
            val used = prefs.getInt("free_used_count", 0) + 1
            prefs.edit().putInt("free_used_count", used).apply()
            updateTrialBadge()
        }
    }

    private fun updateTrialBadge() {
        if (!::tvTrialBadge.isInitialized) return
        if (isVipActive()) {
            tvTrialBadge.text = "👑 VIP مفعّل"
            tvTrialBadge.setTextColor(Color.parseColor("#FFD54F"))
        } else {
            val rem = getRemainingFreeTries()
            tvTrialBadge.text = "🎁 باقي $rem محاولات"
            tvTrialBadge.setTextColor(if (rem > 0) Color.parseColor("#42B777") else Color.parseColor("#EF4444"))
        }
    }

    private fun saveHistoryEntry(answer: String) {
        try {
            val arr = JSONArray(prefs.getString("history_json", "[]"))
            val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            val obj = JSONObject().put("time", timeStr).put("text", answer)
            val newArr = JSONArray().put(obj)
            for (i in 0 until arr.length().coerceAtMost(29)) {
                newArr.put(arr.getJSONObject(i))
            }
            prefs.edit().putString("history_json", newArr.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun copyTextToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("EvaAI", text))
    }

    private fun openTelegramLink(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, url, Toast.LENGTH_LONG).show()
        }
    }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
        return try {
            val yBuffer = image.planes[0].buffer
            val uBuffer = image.planes[1].buffer
            val vBuffer = image.planes[2].buffer
            val ySize = yBuffer.remaining()
            val uSize = uBuffer.remaining()
            val vSize = vBuffer.remaining()
            val nv21 = ByteArray(ySize + uSize + vSize)
            yBuffer.get(nv21, 0, ySize)
            vBuffer.get(nv21, ySize, vSize)
            uBuffer.get(nv21, ySize + vSize, uSize)
            val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
            val out = ByteArrayOutputStream()
            yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), 75, out)
            val bytes = out.toByteArray()
            val rawBmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            val rot = image.imageInfo.rotationDegrees
            if (rot != 0 && rawBmp != null) {
                val m = Matrix().apply { postRotate(rot.toFloat()) }
                Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, m, true)
            } else {
                rawBmp
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun computeFrameSignature(bmp: Bitmap): String {
        val small = Bitmap.createScaledBitmap(bmp, 16, 16, false)
        val sb = StringBuilder()
        for (y in 0 until 16 step 2) {
            for (x in 0 until 16 step 2) {
                val p = small.getPixel(x, y)
                val lum = (Color.red(p) + Color.green(p) + Color.blue(p)) / 3
                sb.append(if (lum > 128) '1' else '0')
            }
        }
        return sb.toString()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAllSpeechPlayback()
        try { tts?.shutdown() } catch (_: Exception) {}
        try { cameraExecutor.shutdown() } catch (_: Exception) {}
    }

    // كلاس اللوجو المتوهج لشاشة البداية بدون أي نصوص
    inner class EvaGlowingLogoView(context: Context) : View(context) {
        private var pulsePhase = 0f
        private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1200
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                pulsePhase = it.animatedValue as Float
                invalidate()
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            animator.start()
        }

        override fun onDetachedFromWindow() {
            animator.cancel()
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val baseR = width.coerceAtMost(height) * 0.34f

            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, baseR * (1.35f + 0.25f * pulsePhase),
                    intArrayOf(
                        Color.argb((140 + (80 * pulsePhase)).toInt(), 0, 229, 255),
                        Color.argb(60, 66, 183, 119),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, baseR * 1.55f, glowPaint)

            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = baseR * 0.14f
                shader = SweepGradient(
                    cx, cy,
                    intArrayOf(
                        Color.parseColor("#00E5FF"),
                        Color.parseColor("#42B777"),
                        Color.parseColor("#3B82F6"),
                        Color.parseColor("#00E5FF")
                    ),
                    null
                )
            }
            canvas.drawCircle(cx, cy, baseR, ringPaint)

            val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.parseColor("#0B1324")
            }
            canvas.drawCircle(cx, cy, baseR * 0.78f, corePaint)

            val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.parseColor("#00E5FF")
            }
            canvas.drawCircle(cx, cy, baseR * (0.26f + 0.05f * pulsePhase), eyePaint)
        }
    }
}

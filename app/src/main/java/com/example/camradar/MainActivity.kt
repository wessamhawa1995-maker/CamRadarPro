package com.example.camradar

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.util.Base64
import android.util.Size
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    private val PREFS_NAME = "EvaAI_Pro_Prefs"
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

    private lateinit var rootContainer: FrameLayout
    private lateinit var previewView: PreviewView
    private lateinit var frozenImageView: ImageView
    private lateinit var scanBoxView: InteractiveScanBox
    private lateinit var splashOverlay: FrameLayout

    private lateinit var topResultCard: LinearLayout
    private lateinit var tvStatusBadge: TextView
    private lateinit var tvExpandHint: TextView
    private lateinit var tvResultBody: TextView
    private lateinit var resultScrollView: ScrollView
    private lateinit var btnStopSpeech: TextView
    private lateinit var btnCopyAnswer: TextView

    private lateinit var btnFlash: TextView
    private lateinit var btnSound: TextView
    private lateinit var btnFreeze: TextView
    private lateinit var btnHistory: TextView
    private lateinit var btnSettings: TextView
    private lateinit var tvTrialBadge: TextView

    private lateinit var tabInstant: TextView
    private lateinit var tabExplain: TextView
    private lateinit var tabSheet: TextView

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageAnalysis: ImageAnalysis? = null
    private val cameraExecutor = Executors.newSingleThreadExecutor()

    private var solveMode = 0 // 0: حل فوري, 1: مساعد الشرح, 2: ورقة أتمتة
    private var isFlashOn = false
    private var isMuted = false
    private var isFrozen = false
    private var isPanelExpanded = false
    private val isProcessing = AtomicBoolean(false)

    private var lastScanTimestamp = 0L
    private var lastFrameSignature = 0L
    private var lastAnswerText = ""
    private var latestFrameBitmap: Bitmap? = null

    private var tts: TextToSpeech? = null
    private var geminiPlayer: MediaPlayer? = null

    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { handleGalleryImage(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        supportActionBar?.hide()

        initFastDeviceTTS()
        fetchRemoteConfig()
        buildModernUI()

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
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun initFastDeviceTTS() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ar")
                val femaleVoice = tts?.voices?.firstOrNull {
                    it.locale.language == "ar" && (it.name.contains("female", true) || it.name.contains("ar-xa-x-arz", true) || !it.name.contains("old", true))
                }
                if (femaleVoice != null) tts?.voice = femaleVoice
                tts?.setSpeechRate(1.22f)
                tts?.setPitch(1.12f)
            }
        }
    }

    private fun fetchRemoteConfig() {
        Thread {
            try {
                val conn = (URL(CONFIG_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                if (conn.responseCode == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().readText())
                    offerTitle = json.optString("offer_title", offerTitle)
                    offerPrice = json.optString("offer_price", offerPrice)
                    channelUsername = json.optString("channel_username", channelUsername)
                    salesBotUsername = json.optString("sponsor_username", salesBotUsername)
                    val arr = json.optJSONArray("extra_keys")
                    if (arr != null && arr.length() > 0) {
                        val loaded = mutableListOf<String>()
                        for (i in 0 until arr.length()) {
                            val raw = arr.optString(i).trim()
                            val k = if (raw.startsWith("AQ.") || raw.startsWith("AIza")) raw else try { decodeKey(raw) } catch (_: Exception) { "" }
                            if (k.isNotEmpty()) loaded.add(k)
                        }
                        if (loaded.isNotEmpty()) {
                            apiKeys.clear()
                            apiKeys.addAll(loaded)
                        }
                    }
                }
            } catch (_: Exception) {}
        }.start()
    }

    private fun getEvaDeviceId(): String {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var id = prefs.getString("eva_dev_id", null)
        if (id.isNullOrEmpty()) {
            val androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: UUID.randomUUID().toString()
            val hash = sha256(androidId + "EVA_SALT_2026").substring(0, 6).uppercase()
            id = "EVA-$hash"
            prefs.edit().putString("eva_dev_id", id).apply()
        }
        return id
    }

    private fun isVipActive(): Boolean {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val expiry = prefs.getLong("vip_expiry", 0L)
        return System.currentTimeMillis() < expiry
    }

    private fun getRemainingFreeTrials(): Int {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val used = prefs.getInt("free_used_count", 0)
        return max(0, 10 - used)
    }

    private fun consumeQuotaOrPrompt(): Boolean {
        if (isVipActive()) return true
        val rem = getRemainingFreeTrials()
        if (rem <= 0) {
            runOnUiThread {
                updateTrialBadge()
                showModernVipSheet()
            }
            return false
        }
        return true
    }

    private fun deductOneTrial() {
        if (isVipActive()) return
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val used = prefs.getInt("free_used_count", 0) + 1
        prefs.edit().putInt("free_used_count", used).apply()
        runOnUiThread { updateTrialBadge() }
    }

    private fun updateTrialBadge() {
        if (!::tvTrialBadge.isInitialized) return
        if (isVipActive()) {
            tvTrialBadge.text = "VIP 👑"
            (tvTrialBadge.background as? GradientDrawable)?.setColor(Color.parseColor("#D97706"))
        } else {
            val rem = getRemainingFreeTrials()
            tvTrialBadge.text = "مجاني: $rem"
            (tvTrialBadge.background as? GradientDrawable)?.setColor(Color.parseColor("#1E293B"))
        }
    }

    private fun buildModernUI() {
        rootContainer = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        previewView = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        rootContainer.addView(previewView)

        frozenImageView = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        rootContainer.addView(frozenImageView)

        scanBoxView = InteractiveScanBox(this).apply {
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        }
        rootContainer.addView(scanBoxView)

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(38), dp(14), dp(8))
            layoutParams = FrameLayout.LayoutParams(-1, -2, Gravity.TOP)
        }

        fun makeTopBtn(label: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 18f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(8) }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#CC0F172A"))
                    cornerRadius = dp(15).toFloat()
                    setStroke(dp(1), Color.parseColor("#33FFFFFF"))
                }
                setOnClickListener { onClick() }
            }
        }

        btnSettings = makeTopBtn("⚙️") { showModernSettingsSheet() }
        btnHistory = makeTopBtn("🕘") { showModernHistorySheet() }

        tvTrialBadge = TextView(this).apply {
            textSize = 12.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#44FFD54F"))
            }
            setOnClickListener { showModernVipSheet() }
        }
        updateTrialBadge()

        val spacer = View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }

        btnFreeze = makeTopBtn("❄️") { toggleFreezeFrame() }
        btnSound = makeTopBtn("🔊") {
            isMuted = !isMuted
            btnSound.text = if (isMuted) "🔇" else "🔊"
            if (isMuted) stopAllSpeech()
        }
        btnFlash = makeTopBtn("⚡") { toggleTorch() }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
        }

        topBar.addView(btnSettings)
        topBar.addView(btnHistory)
        topBar.addView(tvTrialBadge)
        topBar.addView(spacer)
        topBar.addView(btnFreeze)
        topBar.addView(btnSound)
        topBar.addView(btnFlash)
        rootContainer.addView(topBar)

        topResultCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
            layoutParams = FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply {
                setMargins(dp(14), dp(94), dp(14), 0)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60B1120"))
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.parseColor("#4438BDF8"))
            }
            setOnClickListener { togglePanelExpand() }
        }

        val cardHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        tvStatusBadge = TextView(this).apply {
            text = "⚡ جاهز للحل الفوري"
            textSize = 13.5f
            setTextColor(Color.parseColor("#38BDF8"))
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }

        btnStopSpeech = TextView(this).apply {
            text = "⏹ إيقاف"
            textSize = 12.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(6), dp(12), dp(6))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EF4444"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                stopAllSpeech()
                collapsePanel()
            }
        }

        btnCopyAnswer = TextView(this).apply {
            text = "نسخ"
            textSize = 12.5f
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(dp(11), dp(6), dp(11), dp(6))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                if (lastAnswerText.isNotBlank()) {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("EvaAI", lastAnswerText))
                    Toast.makeText(this@MainActivity, "تم نسخ الحل", Toast.LENGTH_SHORT).show()
                }
            }
        }

        tvExpandHint = TextView(this).apply {
            text = "توسيع ⌄"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }

        cardHeader.addView(tvStatusBadge)
        cardHeader.addView(btnStopSpeech)
        cardHeader.addView(btnCopyAnswer)
        cardHeader.addView(tvExpandHint)
        topResultCard.addView(cardHeader)

        resultScrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(72)).apply { topMargin = dp(8) }
            isVerticalScrollBarEnabled = true
        }

        tvResultBody = TextView(this).apply {
            text = "وجّه الكاميرا نحو أي سؤال أو ورقة، وسيظهر الحل هنا فوراً..."
            textSize = 15.5f
            setTextColor(Color.parseColor("#F8FAFC"))
            setLineSpacing(dp(4).toFloat(), 1f)
            setOnClickListener { togglePanelExpand() }
        }
        resultScrollView.addView(tvResultBody)
        topResultCard.addView(resultScrollView)

        val dragBar = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(8)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#475569"))
                cornerRadius = dp(4).toFloat()
            }
        }
        topResultCard.addView(dragBar)
        rootContainer.addView(topResultCard)
        // التبويبات السفلية العصرية (حل فوري • مساعد الشرح • ورقة أتمتة)
        val bottomDock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
            setPadding(dp(14), dp(8), dp(14), dp(18))
        }

        val tabsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6101726"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#2A3B55"))
            }
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }

        fun createModeTab(label: String, modeIndex: Int): TextView {
            return TextView(this).apply {
                text = label
                textSize = 13.5f
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(8), dp(12), dp(8), dp(12))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { switchSolveMode(modeIndex) }
            }
        }

        tabInstant = createModeTab("⚡ حل فوري", 0)
        tabExplain = createModeTab("🎙️ مساعد الشرح", 1)
        tabSheet = createModeTab("📄 ورقة أتمتة", 2)

        tabsRow.addView(tabInstant)
        tabsRow.addView(tabExplain)
        tabsRow.addView(tabSheet)

        // شريط التحكم السفلي (الاستوديو + زر الالتقاط المركزي + دليل الاستخدام)
        val actionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }

        val btnGallery = TextView(this).apply {
            text = "🖼️ الاستوديو"
            textSize = 13f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC182338"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#3B5278"))
            }
            setOnClickListener { galleryLauncher.launch("image/*") }
        }

        val btnCapture = TextView(this).apply {
            text = "📸 التقط الآن"
            textSize = 15f
            setTextColor(Color.parseColor("#06121A"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(15), dp(26), dp(15))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(12)
                marginEnd = dp(12)
            }
            background = GradientDrawable().apply {
                colors = intArrayOf(Color.parseColor("#00E5FF"), Color.parseColor("#42B777"))
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                cornerRadius = dp(26).toFloat()
            }
            setOnClickListener { captureCurrentFrameManually() }
        }

        val btnGuide = TextView(this).apply {
            text = "💡 الطريقة"
            textSize = 13f
            setTextColor(Color.parseColor("#FFD54F"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC182338"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#5C4D20"))
            }
            setOnClickListener { showModernGuideSheet() }
        }

        actionBar.addView(btnGallery)
        actionBar.addView(btnCapture)
        actionBar.addView(btnGuide)

        bottomDock.addView(tabsRow)
        bottomDock.addView(actionBar)
        rootLayout.addView(bottomDock)

        // شاشة البداية (Splash Screen) باللوجو المتوهج فقط بدون أي كتابة تحته
        splashOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#070B12"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            elevation = dp(30).toFloat()
        }

        val logoContainer = GlowingEvaLogoView(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(150), dp(150), Gravity.CENTER)
            scaleX = 0.72f
            scaleY = 0.72f
            alpha = 0f
        }
        splashOverlay.addView(logoContainer)
        rootLayout.addView(splashOverlay)

        setContentView(rootLayout)
        switchSolveMode(0)
        startSplashAnimation(logoContainer)
    }

    private fun startSplashAnimation(logoView: GlowingEvaLogoView) {
        logoView.animate()
            .alpha(1f)
            .scaleX(1.05f)
            .scaleY(1.05f)
            .setDuration(650)
            .withEndAction {
                logoView.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(300)
                    .start()
            }
            .start()

        mainHandler.postDelayed({
            splashOverlay.animate()
                .alpha(0f)
                .setDuration(450)
                .withEndAction {
                    splashOverlay.visibility = View.GONE
                    logoView.stopGlow()
                }
                .start()
        }, 1500)
    }

    private fun expandTopPanel(expand: Boolean) {
        isPanelExpanded = expand
        val maxH = if (expand) dp(340) else dp(76)
        tvResultBody.maxLines = if (expand) 30 else 2
        tvExpandHint.text = if (expand) "طيّ ⌃" else "توسيع ⌄"
        resultCard.layoutParams = (resultCard.layoutParams as FrameLayout.LayoutParams).apply {
            height = LinearLayout.LayoutParams.WRAP_CONTENT
        }
        tvResultBody.maxHeight = maxH
    }

    private fun switchSolveMode(mode: Int) {
        solveMode = mode
        stopAllSpeechPlayback()
        val tabs = listOf(tabInstant, tabExplain, tabSheet)
        tabs.forEachIndexed { idx, tv ->
            val selected = idx == mode
            tv.setTextColor(if (selected) Color.parseColor("#06121A") else Color.parseColor("#B0BEC5"))
            tv.background = GradientDrawable().apply {
                if (selected) {
                    colors = intArrayOf(Color.parseColor("#00E5FF"), Color.parseColor("#42B777"))
                    orientation = GradientDrawable.Orientation.LEFT_RIGHT
                } else {
                    setColor(Color.TRANSPARENT)
                }
                cornerRadius = dp(18).toFloat()
            }
        }

        when (mode) {
            0 -> {
                tvResultTitle.text = "⚡ حل فوري سريع"
                tvResultBody.text = "وجّه الكاميرا نحو أي سؤال وسيتم حله تلقائياً..."
                expandTopPanel(false)
            }
            1 -> {
                tvResultTitle.text = "🎙️ مساعد الشرح الذكي"
                tvResultBody.text = "وجّه الكاميرا واضغط (التقط الآن) لشرح السؤال أو ترجمة أي ورقة باللهجة السورية..."
                expandTopPanel(true)
            }
            2 -> {
                tvResultTitle.text = "📄 محلل أوراق الأتمتة"
                tvResultBody.text = "صوّر الورقة كاملة لحل جميع الأسئلة وتصديرها PDF أو صورة..."
                expandTopPanel(true)
            }
        }
    }

    private fun toggleFlash() {
        val cam = camera ?: return
        if (!cam.cameraInfo.hasFlashUnit()) return
        isFlashOn = !isFlashOn
        cam.cameraControl.enableTorch(isFlashOn)
        btnFlash.background = createCircleGlassBg(if (isFlashOn) "#33FFD54F" else "#CC141E30", if (isFlashOn) "#FFD54F" else "#334766")
    }

    private fun toggleFreeze() {
        isFrozen = !isFrozen
        if (isFrozen) {
            val bmp = previewView.bitmap
            if (bmp != null) {
                frozenPreview.setImageBitmap(bmp)
                frozenPreview.visibility = View.VISIBLE
                btnFreeze.background = createCircleGlassBg("#3300E5FF", "#00E5FF")
                Toast.makeText(this, "تم تثبيت الصورة ❄️", Toast.LENGTH_SHORT).show()
            } else {
                isFrozen = false
            }
        } else {
            frozenPreview.visibility = View.GONE
            btnFreeze.background = createCircleGlassBg("#CC141E30", "#334766")
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder()
                    .setTargetResolution(Size(1280, 720))
                    .build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }

                imageAnalysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(960, 540))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                            processRadarFrame(imageProxy)
                        }
                    }

                cameraProvider?.unbindAll()
                camera = cameraProvider?.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageAnalysis
                )
            } catch (e: Exception) {
                runOnUiThread { tvResultBody.text = "تعذر تشغيل الكاميرا: ${e.message}" }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun processRadarFrame(imageProxy: ImageProxy) {
        try {
            // الرادار التلقائي يعمل حصراً في وضع "الحل الفوري" (solveMode == 0)
            if (solveMode != 0 || isFrozen || isProcessingRequest.get()) {
                imageProxy.close()
                return
            }

            val now = System.currentTimeMillis()
            // تسريع الرادار الفوري بين السؤال والسؤال (750ms فقط)
            if (now - lastRadarScanTime < 750L) {
                imageProxy.close()
                return
            }

            val bitmap = imageProxyToBitmap(imageProxy)
            imageProxy.close()
            if (bitmap == null) return

            val sig = computeFrameSignature(bitmap)
            // التحقق من تغيّر السؤال بسرعة للانتقال للسؤال التالي فوراً
            if (sig == lastProcessedSig && (now - lastSameFrameTime) < 3500L) {
                return
            }

            lastRadarScanTime = now
            lastProcessedSig = sig
            lastSameFrameTime = now

            if (!checkAndConsumeQuota(silent = true)) return

            runOnUiThread {
                triggerCaptureFeedback()
                tvResultTitle.text = "⚡ جاري الحل الفوري..."
            }
            sendImageToGemini(bitmap, isFastMode = true)
        } catch (_: Exception) {
            try { imageProxy.close() } catch (_: Exception) {}
        }
    }

    private fun captureCurrentFrameManually() {
        if (isProcessingRequest.get()) return
        val bmp = if (isFrozen && frozenPreview.drawable != null) {
            (frozenPreview.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
        } else {
            previewView.bitmap
        }
        if (bmp == null) {
            Toast.makeText(this, "انتظر لحظة حتى تجهز الكاميرا", Toast.LENGTH_SHORT).show()
            return
        }
        if (!checkAndConsumeQuota(silent = false)) return
        triggerCaptureFeedback()
        tvResultTitle.text = when (solveMode) {
            1 -> "🎙️ جاري الشرح باللهجة السورية..."
            2 -> "📄 جاري تحليل ورقة الأتمتة..."
            else -> "⚡ جاري الحل الفوري..."
        }
        tvResultBody.text = "يرجى الانتظار لحظات..."
        expandTopPanel(true)
        sendImageToGemini(bmp, isFastMode = (solveMode == 0))
    }

    private fun processGalleryUri(uri: Uri) {
        try {
            val stream = contentResolver.openInputStream(uri)
            val bmp = BitmapFactory.decodeStream(stream)
            stream?.close()
            if (bmp == null) return
            if (!checkAndConsumeQuota(silent = false)) return
            triggerCaptureFeedback()
            tvResultTitle.text = "🖼️ جاري تحليل الصورة..."
            tvResultBody.text = "يرجى الانتظار..."
            expandTopPanel(true)
            sendImageToGemini(bmp, isFastMode = (solveMode == 0))
        } catch (e: Exception) {
            Toast.makeText(this, "تعذر قراءة الصورة", Toast.LENGTH_SHORT).show()
        }
    }

    private fun triggerCaptureFeedback() {
        try {
            val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib?.vibrate(35)
            }
        } catch (_: Exception) {}
        scanBoxView.pulseSuccess()
    }

    // ضغط الصورة بصيغة WebP بالأبيض والأسود لسرعة خارقة في الوضع الفوري
    private fun compressBitmapOptimized(src: Bitmap, fastGrayscale: Boolean): String {
        val maxDim = if (fastGrayscale) 760 else 1280
        val scale = minOf(1.0f, maxDim.toFloat() / maxOf(src.width, src.height))
        val targetW = maxOf(1, (src.width * scale).toInt())
        val targetH = maxOf(1, (src.height * scale).toInt())
        val resized = Bitmap.createScaledBitmap(src, targetW, targetH, true)

        val finalBmp = if (fastGrayscale) {
            val grayBmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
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
        finalBmp.compress(format, if (fastGrayscale) 58 else 82, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun buildSmartPrompt(): String {
        return when (solveMode) {
            0 -> "أعطني الجواب النهائي الصحيح للسؤال الموجود في الصورة بأقصى اختصار ممكن (سطر واحد فقط أو رقم الخيار الصحيح مع النص المختصر بدون شرح أو مقدمات أو رموز)."
            1 -> "أنتِ مساعدة ذكية تشرحين للمستخدم أي شيء يظهر أمامه في الصورة باللهجة السورية العامية الحلوة والبسيطة والطبيعية جداً. إذا كان هناك سؤال، أعطي الجواب الصح أولاً ثم اشرحي السبب بجملتين أو ثلاث ببساطة وعفوية وكأنك تحكين مع شخص قدامك بدون أي رسميات أو فصحى أو حشو. وإذا كانت ورقة مكتوبة بالإنجليزي أو أي لغة أجنبية، ترجمي فكرتها واشرحيها بالسوري العامي بشكل مختصر ومحبب. ممنوع استخدام النجوم أو الرموز أو التعداد النقطي نهائياً، استخدمي الفواصل والنقاط فقط ليكون الصوت طبيعياً."
            else -> "حل جميع أسئلة الأتمتة الموجودة في هذه الورقة بالترتيب مع كتابة رقم كل سؤال والإجابة الصحيحة بوضوح، ثم أضف في النهاية ملخصاً صوتياً قصيراً جداً باللهجة السورية اللطيفة."
        }
    }

    private fun sendImageToGemini(bitmap: Bitmap, isFastMode: Boolean) {
        isProcessingRequest.set(true)
        Thread {
            val b64Image = compressBitmapOptimized(bitmap, fastGrayscale = isFastMode)
            val promptText = buildSmartPrompt()
            var successText: String? = null
            var lastErr = ""

            for (key in apiKeys) {
                try {
                    val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("x-goog-api-key", key)
                        connectTimeout = if (isFastMode) 8000 else 15000
                        readTimeout = if (isFastMode) 12000 else 30000
                        doOutput = true
                    }

                    val body = JSONObject().apply {
                        put("contents", JSONArray().put(JSONObject().apply {
                            put("parts", JSONArray().apply {
                                put(JSONObject().put("text", promptText))
                                put(JSONObject().put("inlineData", JSONObject().apply {
                                    put("mimeType", "image/webp")
                                    put("data", b64Image)
                                }))
                            })
                        }))
                        put("generationConfig", JSONObject().apply {
                            put("temperature", if (isFastMode) 0.1 else 0.45)
                            put("maxOutputTokens", if (isFastMode) 120 else 700)
                        })
                    }

                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    if (code == 200) {
                        val resp = conn.inputStream.bufferedReader().readText()
                        val text = JSONObject(resp)
                            .getJSONArray("candidates").getJSONObject(0)
                            .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
                            .getString("text").trim()
                        successText = text
                        break
                    } else {
                        lastErr = "خطأ اتصال ($code)"
                    }
                } catch (e: Exception) {
                    lastErr = e.message ?: "تعذر الاتصال"
                }
            }

            isProcessingRequest.set(false)
            runOnUiThread {
                if (!successText.isNullOrEmpty()) {
                    lastAnswerText = successText!!
                    tvResultTitle.text = when (solveMode) {
                        1 -> "🎙️ الشرح المبسط"
                        2 -> "📄 حل ورقة الأتمتة"
                        else -> "⚡ الإجابة الفورية"
                    }
                    tvResultBody.text = successText
                    saveHistoryItem(tvResultTitle.text.toString(), successText!!)

                    if (!isMuted) {
                        if (solveMode == 0) {
                            speakFastDeviceVoice(successText!!)
                        } else {
                            speakWithGeminiFemaleVoice(successText!!)
                        }
                    }
                } else {
                    tvResultTitle.text = "⚠️ تنبيه"
                    tvResultBody.text = "تعذر الحصول على رد ($lastErr). تأكد من الإنترنت."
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
        runOnUiThread {
            if (::btnStopExplain.isInitialized) btnStopExplain.visibility = View.GONE
        }
    }

    private fun speakFastDeviceVoice(text: String) {
        val clean = text.replace(Regex("[*#_•`~\[\]()]"), "").trim()
        if (clean.isEmpty()) return
        tts?.setSpeechRate(1.38f)
        tts?.setPitch(1.15f)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "EVA_FAST")
    }

    // صوت بنت واقعي حقيقي من مكتبة جيمناي (Aoede) لأوضاع الشرح والأتمتة
    private fun speakWithGeminiFemaleVoice(rawText: String) {
        val cleanText = rawText
            .replace(Regex("[*#_•`~\[\]()]"), "")
            .replace("\n", "، ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isEmpty()) return

        runOnUiThread {
            if (::btnStopExplain.isInitialized) btnStopExplain.visibility = View.VISIBLE
        }

        Thread {
            var played = false
            for (key in apiKeys) {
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

                    val body = JSONObject().apply {
                        put("contents", JSONArray().put(JSONObject().apply {
                            put("parts", JSONArray().put(JSONObject().apply {
                                put("text", "اقرئي النص التالي بصوت بنت سورية لطيفة وعفوية وبنبرة طبيعية دافئة ومحببة: $cleanText")
                            }))
                        }))
                        put("generationConfig", JSONObject().apply {
                            put("responseModalities", JSONArray().put("AUDIO"))
                            put("speechConfig", JSONObject().apply {
                                put("voiceConfig", JSONObject().apply {
                                    put("prebuiltVoiceConfig", JSONObject().apply {
                                        put("voiceName", "Aoede")
                                    })
                                })
                            })
                        })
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
                                        if (::btnStopExplain.isInitialized) btnStopExplain.visibility = View.GONE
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
                    tts?.setSpeechRate(1.05f)
                    tts?.setPitch(1.12f)
                    tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "EVA_FALLBACK")
                }
            }
        }.start()
    }

    private fun wrapPcmToWav(pcmData: ByteArray, sampleRate: Int): ByteArray {
        val totalDataLen = pcmData.size + 36
        val byteRate = sampleRate * 2
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte(); header[5] = (totalDataLen shr 8 and 0xff).toByte()
        header[6] = (totalDataLen shr 16 and 0xff).toByte(); header[7] = (totalDataLen shr 24 and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[20] = 1; header[22] = 1
        header[24] = (sampleRate and 0xff).toByte(); header[25] = (sampleRate shr 8 and 0xff).toByte()
        header[26] = (sampleRate shr 16 and 0xff).toByte(); header[27] = (sampleRate shr 24 and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte(); header[29] = (byteRate shr 8 and 0xff).toByte()
        header[30] = (byteRate shr 16 and 0xff).toByte(); header[31] = (byteRate shr 24 and 0xff).toByte()
        header[32] = 2; header[34] = 16
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (pcmData.size and 0xff).toByte(); header[41] = (pcmData.size shr 8 and 0xff).toByte()
        header[42] = (pcmData.size shr 16 and 0xff).toByte(); header[43] = (pcmData.size shr 24 and 0xff).toByte()
        return header + pcmData
    }

    // القوائم المنزلقة الحديثة (Modern Bottom Sheets) بستايل أندرويد وآيفون الحديث
    private fun createModernBottomSheet(titleText: String, contentBuilder: (LinearLayout, BottomSheetDialog) -> Unit) {
        val dialog = BottomSheetDialog(this)
        val sheetContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111927"))
                cornerRadii = floatArrayOf(dp(26).toFloat(), dp(26).toFloat(), dp(26).toFloat(), dp(26).toFloat(), 0f, 0f, 0f, 0f)
                setStroke(dp(1), Color.parseColor("#2A3B55"))
            }
            setPadding(dp(20), dp(12), dp(20), dp(24))
        }

        // مقبض السحب العلوي (Drag Handle)
        val handle = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(5)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(14)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#475569"))
                cornerRadius = dp(4).toFloat()
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }

        val titleView = TextView(this).apply {
            text = titleText
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 15f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            background = createCircleGlassBg("#1E293B", "#334155")
            setOnClickListener { dialog.dismiss() }
        }

        headerRow.addView(titleView)
        headerRow.addView(closeBtn)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val innerList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        contentBuilder(innerList, dialog)
        scroll.addView(innerList)

        sheetContainer.addView(handle)
        sheetContainer.addView(headerRow)
        sheetContainer.addView(scroll)

        dialog.setContentView(sheetContainer)
        dialog.show()
    }

    private fun showModernHistorySheet() {
        createModernBottomSheet("📚 سجل الإجابات الذكي") { container, dialog ->
            val prefs = getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
            val raw = prefs.getString("history_json", "[]") ?: "[]"
            val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }

            if (arr.length() == 0) {
                container.addView(TextView(this).apply {
                    text = "لا يوجد سجل محفوظ بعد. التقط أول سؤال وسيُحفظ هنا تلقائياً!"
                    textSize = 14f
                    setTextColor(Color.parseColor("#94A3B8"))
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(28), dp(12), dp(28))
                })
                return@createModernBottomSheet
            }

            val btnClear = TextView(this).apply {
                text = "🗑️ مسح السجل بالكامل"
                textSize = 13f
                setTextColor(Color.parseColor("#FF8A80"))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#2A151B"))
                    cornerRadius = dp(14).toFloat()
                }
                setOnClickListener {
                    prefs.edit().putString("history_json", "[]").apply()
                    dialog.dismiss()
                    Toast.makeText(this@MainActivity, "تم مسح السجل", Toast.LENGTH_SHORT).show()
                }
            }
            container.addView(btnClear)

            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val title = obj.optString("title", "إجابة")
                val body = obj.optString("body", "")
                val time = obj.optString("time", "")

                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(10) }
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#182234"))
                        cornerRadius = dp(16).toFloat()
                        setStroke(dp(1), Color.parseColor("#283852"))
                    }
                }

                val topRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val tvTitle = TextView(this).apply {
                    text = "$title • $time"
                    textSize = 12f
                    setTextColor(Color.parseColor("#00E5FF"))
                    typeface = Typeface.DEFAULT_BOLD
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val btnCopyItem = TextView(this).apply {
                    text = "نسخ"
                    textSize = 11.5f
                    setTextColor(Color.WHITE)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#26354D"))
                        cornerRadius = dp(10).toFloat()
                    }
                    setOnClickListener {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("EvaAnswer", body))
                        Toast.makeText(this@MainActivity, "تم النسخ ✓", Toast.LENGTH_SHORT).show()
                    }
                }
                topRow.addView(tvTitle)
                topRow.addView(btnCopyItem)

                val tvBody = TextView(this).apply {
                    text = body
                    textSize = 13.5f
                    setTextColor(Color.parseColor("#E2E8F0"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(6) }
                }

                card.addView(topRow)
                card.addView(tvBody)
                container.addView(card)
            }
        }
    }

    private fun showModernSettingsSheet() {
        createModernBottomSheet("⚙️ الإعدادات واشتراك VIP") { container, dialog ->
            val devId = getEvaDeviceId()
            val proActive = isProActive()

            val statusCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#182234"))
                    cornerRadius = dp(18).toFloat()
                    setStroke(dp(1), Color.parseColor(if (proActive) "#42B777" else "#FFD54F"))
                }
            }

            statusCard.addView(TextView(this).apply {
                text = if (proActive) "👑 حسابك مفعّل VIP (غير محدود)" else "🎁 الباقة المجانية (${getRemainingFreeTries()} محاولات متبقية)"
                textSize = 15f
                setTextColor(Color.parseColor(if (proActive) "#42B777" else "#FFD54F"))
                typeface = Typeface.DEFAULT_BOLD
            })

            statusCard.addView(TextView(this).apply {
                text = "كود جهازك الفريد: $devId"
                textSize = 13.5f
                setTextColor(Color.parseColor("#00E5FF"))
                typeface = Typeface.MONOSPACE
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            })

            val btnCopyId = TextView(this).apply {
                text = "📋 نسخ كود الجهاز للاشتراك"
                textSize = 13f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#25344D"))
                    cornerRadius = dp(12).toFloat()
                }
                setOnClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("EvaDeviceId", devId))
                    Toast.makeText(this@MainActivity, "تم نسخ كود جهازك: $devId", Toast.LENGTH_SHORT).show()
                }
            }
            statusCard.addView(btnCopyId)
            container.addView(statusCard)

            // خانة إدخال كود التفعيل VIP
            val etCode = EditText(this).apply {
                hint = "أدخل كود التفعيل هنا (PRO-XXXX-XXXX)"
                setHintTextColor(Color.parseColor("#64748B"))
                setTextColor(Color.WHITE)
                textSize = 14.5f
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(14), dp(14), dp(14))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#0B111E"))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), Color.parseColor("#334766"))
                }
            }
            container.addView(etCode)

            val btnActivate = TextView(this).apply {
                text = "✨ تفعيل اشتراك VIP الآن"
                textSize = 14.5f
                setTextColor(Color.parseColor("#06121A"))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(14), dp(14), dp(14))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
                background = GradientDrawable().apply {
                    colors = intArrayOf(Color.parseColor("#FFD54F"), Color.parseColor("#FFA000"))
                    orientation = GradientDrawable.Orientation.LEFT_RIGHT
                    cornerRadius = dp(14).toFloat()
                }
                setOnClickListener {
                    val input = etCode.text.toString().trim().uppercase()
                    if (verifyVipCode(devId, input)) {
                        val expiry = System.currentTimeMillis() + 90L * 24 * 60 * 60 * 1000
                        getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
                            .edit().putLong("vip_expiry", expiry).apply()
                        updateTrialBadge()
                        dialog.dismiss()
                        Toast.makeText(this@MainActivity, "تم تفعيل اشتراك VIP لمدة 3 شهور بنجاح! 👑", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(this@MainActivity, "كود التفعيل غير صحيح، تأكد من الكود", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            container.addView(btnActivate)

            val btnTelegramSales = TextView(this).apply {
                text = "💬 طلب كود التفعيل عبر تلغرام (@$salesBotUsername)"
                textSize = 13.5f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(13), dp(14), dp(13))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1D4ED8"))
                    cornerRadius = dp(14).toFloat()
                }
                setOnClickListener {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/$salesBotUsername")))
                    } catch (_: Exception) {}
                }
            }
            container.addView(btnTelegramSales)

            val btnTelegramChannel = TextView(this).apply {
                text = "📢 قناة التحديثات الرسمية (@$channelUsername)"
                textSize = 13f
                setTextColor(Color.parseColor("#38BDF8"))
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(11), dp(12), dp(11))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#162236"))
                    cornerRadius = dp(14).toFloat()
                }
                setOnClickListener {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/$channelUsername")))
                    } catch (_: Exception) {}
                }
            }
            container.addView(btnTelegramChannel)
        }
    }

    private fun showModernGuideSheet() {
        createModernBottomSheet("💡 طريقة استخدام Eva AI") { container, _ ->
            val steps = listOf(
                Pair("⚡ 1. وضع الحل الفوري", "وجّه الكاميرا نحو أي سؤال وسيتم التقاطه وحله تلقائياً خلال أجزاء من الثانية دون لمس أي زر، وينتقل للسؤال التالي بمجرد تحريك الكاميرا."),
                Pair("🎙️ 2. مساعد الشرح بالصوت", "اختر وضع (مساعد الشرح) واضغط (التقط الآن) ليقوم التطبيق بشرح الحل أو ترجمة أي ورقة أجنبية بصوت بشري واضح وباللهجة السورية البسيطة."),
                Pair("⏹️ 3. إيقاف الشرح وتوسيع البوكس", "اضغط على أي مكان في البوكس العلوي لتوسيعه وقراءة الشرح كاملاً، واضغط زر (إيقاف) الأحمر لإيقاف الصوت في أي لحظة."),
                Pair("📄 4. أوراق الأتمتة والاستوديو", "يمكنك اختيار أي صورة جاهزة من الاستوديو، أو استخدام زر التثبيت (❄️) لتجميد الكاميرا وقراءة الإجابة براحتك.")
            )

            for ((title, desc) in steps) {
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(10) }
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#182234"))
                        cornerRadius = dp(16).toFloat()
                        setStroke(dp(1), Color.parseColor("#2A3B55"))
                    }
                }
                item.addView(TextView(this).apply {
                    text = title
                    textSize = 14.5f
                    setTextColor(Color.parseColor("#FFD54F"))
                    typeface = Typeface.DEFAULT_BOLD
                })
                item.addView(TextView(this).apply {
                    text = desc
                    textSize = 13f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(5) }
                })
                container.addView(item)
            }
        }
    }

    private fun saveHistoryItem(title: String, body: String) {
        try {
            val prefs = getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
            val raw = prefs.getString("history_json", "[]") ?: "[]"
            val oldArr = JSONArray(raw)
            val newArr = JSONArray()
            val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            newArr.put(JSONObject().apply {
                put("title", title)
                put("body", body)
                put("time", timeStr)
            })
            val limit = minOf(oldArr.length(), 29)
            for (i in 0 until limit) {
                newArr.put(oldArr.getJSONObject(i))
            }
            prefs.edit().putString("history_json", newArr.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun getEvaDeviceId(): String {
        val prefs = getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
        var saved = prefs.getString("eva_dev_id", null)
        if (saved.isNullOrEmpty()) {
            val androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: UUID.randomUUID().toString()
            val digest = MessageDigest.getInstance("SHA-256").digest(androidId.toByteArray())
            val hex = digest.joinToString("") { "%02X".format(it) }.substring(0, 6)
            saved = "EVA-$hex"
            prefs.edit().putString("eva_dev_id", saved).apply()
        }
        return saved
    }

    private fun verifyVipCode(deviceId: String, code: String): Boolean {
        return try {
            val raw = "$deviceId|90D|WESAM_EVA_AI_2026_PRO_SECRET"
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { "%02X".format(it) }
            val expected = "PRO-${hex.substring(0, 4)}-${hex.substring(4, 8)}"
            code.equals(expected, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    private fun isProActive(): Boolean {
        val expiry = getSharedPreferences("eva_prefs", Context.MODE_PRIVATE).getLong("vip_expiry", 0L)
        return System.currentTimeMillis() < expiry
    }

    private fun getRemainingFreeTries(): Int {
        val used = getSharedPreferences("eva_prefs", Context.MODE_PRIVATE).getInt("free_used", 0)
        return maxOf(0, 10 - used)
    }

    private fun checkAndConsumeQuota(silent: Boolean): Boolean {
        if (isProActive()) return true
        val prefs = getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
        val used = prefs.getInt("free_used", 0)
        if (used >= 10) {
            if (!silent) {
                runOnUiThread {
                    Toast.makeText(this, "انتهت المحاولات المجانية! فعّل اشتراك VIP للاستخدام غير المحدود", Toast.LENGTH_LONG).show()
                    showModernSettingsSheet()
                }
            }
            return false
        }
        prefs.edit().putInt("free_used", used + 1).apply()
        runOnUiThread { updateTrialBadge() }
        return true
    }

    private fun updateTrialBadge() {
        if (!::tvTrialBadge.isInitialized) return
        if (isProActive()) {
            tvTrialBadge.text = "👑 VIP"
            tvTrialBadge.setTextColor(Color.parseColor("#42B777"))
        } else {
            val rem = getRemainingFreeTries()
            tvTrialBadge.text = "🎁 $rem/10"
            tvTrialBadge.setTextColor(Color.parseColor("#FFD54F"))
        }
    }

    private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        return try {
            val buffer = imageProxy.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: run {
                val yBuffer = imageProxy.planes[0].buffer
                val uBuffer = imageProxy.planes[1].buffer
                val vBuffer = imageProxy.planes[2].buffer
                val ySize = yBuffer.remaining()
                val uSize = uBuffer.remaining()
                val vSize = vBuffer.remaining()
                val nv21 = ByteArray(ySize + uSize + vSize)
                yBuffer.get(nv21, 0, ySize)
                vBuffer.get(nv21, ySize, vSize)
                uBuffer.get(nv21, ySize + vSize, uSize)
                val yuvImage = YuvImage(nv21, ImageFormat.NV21, imageProxy.width, imageProxy.height, null)
                val out = ByteArrayOutputStream()
                yuvImage.compressToJpeg(Rect(0, 0, imageProxy.width, imageProxy.height), 75, out)
                val imageBytes = out.toByteArray()
                BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun computeFrameSignature(bmp: Bitmap): Long {
        val small = Bitmap.createScaledBitmap(bmp, 16, 16, false)
        var hash = 0L
        for (y in 0 until 16) {
            for (x in 0 until 16) {
                val p = small.getPixel(x, y)
                val lum = ((Color.red(p) + Color.green(p) + Color.blue(p)) / 3) shr 5
                hash = hash * 31L + lum
            }
        }
        return hash
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAllSpeechPlayback()
        try { tts?.shutdown() } catch (_: Exception) {}
        try { cameraExecutor.shutdown() } catch (_: Exception) {}
    }

    // كلاسات الرسم المخصصة (اللوجو المتوهج بدون كتابة + إطار التصويب التفاعلي)
    inner class GlowingEvaLogoView(context: Context) : View(context) {
        private var glowAlpha = 140
        private var sweepAngle = 0f
        private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1400
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener {
                val f = it.animatedValue as Float
                glowAlpha = (90 + f * 150).toInt()
                sweepAngle = f * 360f
                invalidate()
            }
            start()
        }

        fun stopGlow() {
            try { animator.cancel() } catch (_: Exception) {}
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = minOf(cx, cy) * 0.72f

            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, radius * 1.35f,
                    intArrayOf(Color.argb(glowAlpha, 0, 229, 255), Color.argb(glowAlpha / 2, 66, 183, 119), Color.TRANSPARENT),
                    floatArrayOf(0.2f, 0.65f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, radius * 1.35f, glowPaint)

            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = dp(4).toFloat()
                shader = SweepGradient(cx, cy, Color.parseColor("#00E5FF"), Color.parseColor("#42B777"))
            }
            canvas.save()
            canvas.rotate(sweepAngle, cx, cy)
            canvas.drawCircle(cx, cy, radius, ringPaint)
            canvas.restore()

            val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.parseColor("#0D1524")
            }
            canvas.drawCircle(cx, cy, radius * 0.78f, corePaint)

            val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = dp(3).toFloat()
                color = Color.parseColor("#00E5FF")
            }
            val eyeRect = RectF(cx - radius * 0.48f, cy - radius * 0.28f, cx + radius * 0.48f, cy + radius * 0.28f)
            canvas.drawOval(eyeRect, eyePaint)

            val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.parseColor("#42B777")
            }
            canvas.drawCircle(cx, cy, radius * 0.16f, pupilPaint)
        }
    }

    inner class InteractiveScanBox(context: Context) : View(context) {
        private var borderColor = Color.parseColor("#8000E5FF")

        fun pulseSuccess() {
            borderColor = Color.parseColor("#42B777")
            invalidate()
            postDelayed({
                borderColor = Color.parseColor("#8000E5FF")
                invalidate()
            }, 450)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = dp(3).toFloat()
                color = borderColor
                strokeCap = Paint.Cap.ROUND
            }
            val len = dp(26).toFloat()
            val pad = dp(6).toFloat()
            val w = width - pad
            val h = height - pad

            canvas.drawLine(pad, pad, pad + len, pad, paint)
            canvas.drawLine(pad, pad, pad, pad + len, paint)

            canvas.drawLine(w - len, pad, w, pad, paint)
            canvas.drawLine(w, pad, w, pad + len, paint)

            canvas.drawLine(pad, h - len, pad, h, paint)
            canvas.drawLine(pad, h, pad + len, h, paint)

            canvas.drawLine(w - len, h, w, h, paint)
            canvas.drawLine(w, h - len, w, h, paint)
        }
    }
}

package com.example.camradar

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.util.Base64
import android.util.TypedValue
import android.view.*
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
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
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var previewView: PreviewView
    private var cameraControl: CameraControl? = null
    private var cameraInfo: CameraInfo? = null
    private var imageCapture: ImageCapture? = null
    private var isFlashOn = false
    private var isFrozen = false
    private var frozenBitmap: Bitmap? = null

    private fun decodeKey(b64: String): String =
        String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8).trim()

    private val apiKeys = CopyOnWriteArrayList(listOf(
        decodeKey("QVEuQWI4Uk42S0tpUzJYOHVXYXAtN1JQOHd5OWpIQmxRWVVUcHQ2bmtrVHNwaEIyaHlSM0E="),
        decodeKey("QVEuQWI4Uk42SjBST3M5Y0x2cFJWbktTSmFtZ255NTJpNEpIeWRUeEdTQVNZSVYydnlsOFE="),
        decodeKey("QVEuQWI4Uk42S3FIYzN2NVRINmItczU5a0lZT3VGTk84ZmxuU0ZUSkRYb2dIWEpVaVd3YlE="),
        decodeKey("QVEuQWI4Uk42THFoaDNmcFJUUU4wWG5ubzE5UTRCZ2hISTluT3RRUFN0OENkdXlyems2TUE="),
        decodeKey("QVEuQWI4Uk42S01jcktUZlhHSTZ2QXVzUUhGRmxlV2g0SFpiZVRwQUYzWGFYSWs3UGVab3c=")
    ))

    private var remoteOfferTitle = "اشتراك Eva AI VIP لمدة 3 شهور"
    private var remoteOfferPrice = "2$ فقط"
    private var remoteChannelUsername = "EvaAI_App"
    private var remoteSalesUsername = "EvaAI_Sales_bot"
    private var remoteSponsorEnabled = false
    private var remoteSponsorText = ""
    private var remoteSponsorUsername = "EvaAI_Sales_bot"

    private var solveMode = 0 // 0: حل فوري، 1: مساعد الشرح، 2: ورقة أتمتة
    private var isMuted = false
    private var isProcessing = false
    private var isBoxExpanded = false
    private var lastSignature: LongArray? = null
    private var lastSpokenText = ""
    private var lastAnswerRaw = ""

    private var tts: TextToSpeech? = null
    private var geminiMediaPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var radarRunnable: Runnable? = null

    // عناصر الواجهة الرئيسية
    private lateinit var rootContainer: FrameLayout
    private lateinit var frozenImageView: ImageView
    private lateinit var scanBoxView: InteractiveScanBox
    private lateinit var topResultCard: LinearLayout
    private lateinit var tvStatusBadge: TextView
    private lateinit var tvExpandHint: TextView
    private lateinit var tvAnswerMain: TextView
    private lateinit var tvAnswerDetails: TextView
    private lateinit var scrollAnswerDetails: ScrollView
    private lateinit var actionButtonsRow: LinearLayout
    private lateinit var btnStopExplain: TextView
    private lateinit var btnCopyAnswer: TextView

    private lateinit var btnFlash: FrameLayout
    private lateinit var flashIconView: FlashBoltIconView
    private lateinit var btnSound: FrameLayout
    private lateinit var soundIconView: SoundWaveIconView
    private lateinit var btnFreeze: FrameLayout
    private lateinit var freezeIconView: FreezeSnowIconView
    private lateinit var btnHistory: FrameLayout
    private lateinit var btnSettings: FrameLayout
    private lateinit var tvTrialBadge: TextView

    private lateinit var tabInstant: TextView
    private lateinit var tabExplain: TextView
    private lateinit var tabSheet: TextView
    private lateinit var btnCaptureNow: TextView
    private lateinit var btnGalleryPick: FrameLayout

    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { processGalleryUri(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        prefs = getSharedPreferences("eva_ai_pro_prefs", Context.MODE_PRIVATE)
        cameraExecutor = Executors.newSingleThreadExecutor()

        initFastFemaleTTS()
        buildModernInterface()
        showLogoOnlySplash()
        fetchRemoteConfig()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 101)
        }
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

    private fun getEvaDeviceId(): String {
        var saved = prefs.getString("eva_dev_id", null)
        if (saved.isNullOrEmpty()) {
            val androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: UUID.randomUUID().toString()
            val hash = MessageDigest.getInstance("SHA-256").digest(androidId.toByteArray())
            val hex = hash.joinToString("") { "%02X".format(it) }.substring(0, 6)
            saved = "EVA-$hex"
            prefs.edit().putString("eva_dev_id", saved).apply()
        }
        return saved
    }

    private fun isVipActive(): Boolean {
        val expiry = prefs.getLong("vip_expiry_ts", 0L)
        return System.currentTimeMillis() < expiry
    }

    private fun getRemainingFreeTrials(): Int {
        val used = prefs.getInt("free_trials_used", 0)
        return (10 - used).coerceAtLeast(0)
    }

    private fun consumeTrialIfAllowed(): Boolean {
        if (isVipActive()) return true
        val used = prefs.getInt("free_trials_used", 0)
        if (used < 10) {
            prefs.edit().putInt("free_trials_used", used + 1).apply()
            runOnUiThread { updateTrialBadge() }
            return true
        }
        runOnUiThread {
            updateTrialBadge()
            showModernVipSheet()
        }
        return false
    }

    private fun initFastFemaleTTS() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ar")
                val femaleVoice = tts?.voices?.firstOrNull {
                    it.locale.language == "ar" && (it.name.contains("female", true) || it.name.contains("ar-xa-x-ard", true) || it.name.contains("ar-xa-x-arz", true))
                } ?: tts?.voices?.firstOrNull { it.locale.language == "ar" }
                if (femaleVoice != null) tts?.voice = femaleVoice
                tts?.setSpeechRate(1.32f)
                tts?.setPitch(1.12f)
            }
        }
    }

    private fun showLogoOnlySplash() {
        val splashOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#060A12"))
            elevation = dp(40f).toFloat()
            isClickable = true
            isFocusable = true
        }

        val logoView = GlowingRadarLogoView(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(150f), dp(150f), Gravity.CENTER)
            scaleX = 0.65f
            scaleY = 0.65f
            alpha = 0f
        }
        splashOverlay.addView(logoView)
        rootContainer.addView(splashOverlay, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        val scaleXAnim = ObjectAnimator.ofFloat(logoView, "scaleX", 0.65f, 1.05f, 1.0f)
        val scaleYAnim = ObjectAnimator.ofFloat(logoView, "scaleY", 0.65f, 1.05f, 1.0f)
        val alphaAnim = ObjectAnimator.ofFloat(logoView, "alpha", 0f, 1f)

        AnimatorSet().apply {
            playTogether(scaleXAnim, scaleYAnim, alphaAnim)
            duration = 650L
            interpolator = OvershootInterpolator(1.4f)
            start()
        }

        mainHandler.postDelayed({
            splashOverlay.animate()
                .alpha(0f)
                .scaleX(1.08f)
                .scaleY(1.08f)
                .setDuration(420L)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .withEndAction {
                    logoView.stopGlow()
                    rootContainer.removeView(splashOverlay)
                }
                .start()
        }, 1550L)
    }

    private fun fetchRemoteConfig() {
        Thread {
            try {
                val url = URL("https://raw.githubusercontent.com/wessamhawa1995-maker/CamRadarPro/main/config.json?t=" + System.currentTimeMillis())
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                if (conn.responseCode == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().readText())
                    remoteOfferTitle = json.optString("offer_title", remoteOfferTitle)
                    remoteOfferPrice = json.optString("offer_price", remoteOfferPrice)
                    remoteChannelUsername = json.optString("channel_username", remoteChannelUsername)
                    remoteSalesUsername = json.optString("sales_username", remoteSalesUsername)
                    remoteSponsorEnabled = json.optBoolean("sponsor_enabled", false)
                    remoteSponsorText = json.optString("sponsor_text", "")
                    remoteSponsorUsername = json.optString("sponsor_username", remoteSalesUsername)

                    val arr = json.optJSONArray("extra_keys")
                    if (arr != null && arr.length() > 0) {
                        val loaded = mutableListOf<String>()
                        for (i in 0 until arr.length()) {
                            val raw = arr.optString(i).trim()
                            val decoded = if (raw.startsWith("AQ.") || raw.startsWith("AIza")) raw else {
                                try { decodeKey(raw) } catch (_: Exception) { "" }
                            }
                            if (decoded.isNotEmpty()) loaded.add(decoded)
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
        private lateinit var ivFrozenFrame: ImageView
    private lateinit var scanBoxView: InteractiveScanBox
    private lateinit var resultScroll: ScrollView
    private lateinit var tvExpandHint: TextView
    private lateinit var btnCopyResult: TextView
    private lateinit var btnStopExplain: TextView
    private lateinit var btnFreeze: TextView
    private lateinit var btnFlash: TextView
    private lateinit var btnSound: TextView
    private lateinit var btnHistory: TextView
    private lateinit var btnSettings: TextView
    private lateinit var btnGallery: TextView
    private lateinit var btnCapture: TextView
    private lateinit var tabInstant: TextView
    private lateinit var tabExplain: TextView
    private lateinit var tabSheet: TextView
    private lateinit var tvTrialBadge: TextView
    private lateinit var tvSponsorBanner: TextView

    private var isFrozen = false
    private var isCardExpanded = false
    private var lastFrameSignature: LongArray? = null
    private var lastRadarTimestamp = 0L
    private val isRequestInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun buildModernInterface() {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#070B12"))
        }

        // 1. Live Camera Preview
        previewView = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        root.addView(previewView)

        // 2. Frozen Frame ImageView (for Freeze feature)
        ivFrozenFrame = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        root.addView(ivFrozenFrame)

        // 3. Interactive Scan Frame Overlay
        scanBoxView = InteractiveScanBox(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(scanBoxView)

        // 4. Top Container (Action Bar + Interactive Expandable Result Card)
        val topContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(36)
                leftMargin = dp(14)
                rightMargin = dp(14)
            }
        }

        // Enlarged Top Action Buttons Row (44dp)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        fun createCircleActionBtn(iconText: String, desc: String): TextView {
            return TextView(this).apply {
                text = iconText
                contentDescription = desc
                textSize = 18f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                    marginEnd = dp(8)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#CC111827"))
                    setStroke(dp(1), Color.parseColor("#334155"))
                }
            }
        }

        btnSettings = createCircleActionBtn("⚙️", "الإعدادات").apply {
            setOnClickListener { showModernSettingsSheet() }
        }
        btnHistory = createCircleActionBtn("🕒", "السجل").apply {
            setOnClickListener { showModernHistorySheet() }
        }

        tvTrialBadge = TextView(this).apply {
            text = "10 مجاني"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.parseColor("#CC0F172A"))
                setStroke(dp(1), Color.parseColor("#0284C7"))
            }
            setOnClickListener { showModernSettingsSheet() }
        }

        btnSound = createCircleActionBtn("🔊", "الصوت").apply {
            setOnClickListener {
                isMuted = !isMuted
                text = if (isMuted) "🔇" else "🔊"
                if (isMuted) {
                    stopSpeechPlayback()
                }
            }
        }

        btnFlash = createCircleActionBtn("⚡", "الفلاش").apply {
            setOnClickListener { toggleFlash() }
        }

        btnFreeze = createCircleActionBtn("❄️", "تثبيت الشاشة").apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setOnClickListener { toggleFreeze() }
        }

        topBar.addView(btnSettings)
        topBar.addView(btnHistory)
        topBar.addView(tvTrialBadge)
        topBar.addView(btnSound)
        topBar.addView(btnFlash)
        topBar.addView(btnFreeze)
        topContainer.addView(topBar)

        // Interactive Large Top Box (Result & Explanation Card)
        resultCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(Color.parseColor("#EB0F172A"))
                setStroke(dp(1), Color.parseColor("#38BDF8"))
            }
            setOnClickListener { toggleResultCardExpansion() }
        }

        val cardHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }

        tvResultTitle = TextView(this).apply {
            text = "⚡ حل فوري جاهز"
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#38BDF8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        btnCopyResult = TextView(this).apply {
            text = "نسخ"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#1E293B"))
                setStroke(dp(1), Color.parseColor("#475569"))
            }
            setOnClickListener {
                val content = tvResultBody.text.toString().trim()
                if (content.isNotEmpty()) {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("EvaAI", content))
                    Toast.makeText(this@MainActivity, "تم نسخ النص بنجاح", Toast.LENGTH_SHORT).show()
                }
            }
        }

        btnStopExplain = TextView(this).apply {
            text = "⏹ إيقاف"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#DC2626"))
            }
            setOnClickListener {
                stopSpeechPlayback()
                if (isCardExpanded) toggleResultCardExpansion()
            }
        }

        tvExpandHint = TextView(this).apply {
            text = "توسيع ⌄"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#FBBF24"))
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#1E293B"))
            }
            setOnClickListener { toggleResultCardExpansion() }
        }

        cardHeader.addView(tvResultTitle)
        cardHeader.addView(btnCopyResult)
        cardHeader.addView(btnStopExplain)
        cardHeader.addView(tvExpandHint)
        resultCard.addView(cardHeader)

        resultScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(95)
            )
            isVerticalScrollBarEnabled = true
        }

        tvResultBody = TextView(this).apply {
            text = "وجّه الكاميرا نحو السؤال للحل الفوري، أو اختر (مساعد الشرح) للشرح الصوتي باللهجة السورية."
            textSize = 15.5f
            setLineSpacing(dp(4).toFloat(), 1.15f)
            setTextColor(Color.parseColor("#F8FAFC"))
            setOnClickListener { toggleResultCardExpansion() }
        }
        resultScroll.addView(tvResultBody)
        resultCard.addView(resultScroll)

        // Interactive Bottom Drag Pill inside Top Box
        val dragPill = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(5)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(8)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(Color.parseColor("#64748B"))
            }
        }
        resultCard.addView(dragPill)

        topContainer.addView(resultCard)
        root.addView(topContainer)

        // 5. Bottom Control Dock
        val bottomDock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                bottomMargin = dp(24)
                leftMargin = dp(14)
                rightMargin = dp(14)
            }
        }

        tvSponsorBanner = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#FDE047"))
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#CC1E293B"))
            }
        }
        bottomDock.addView(tvSponsorBanner)

        // Modern Mode Switcher Bar
        val modeBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(14)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(26).toFloat()
                setColor(Color.parseColor("#E60F172A"))
                setStroke(dp(1), Color.parseColor("#334155"))
            }
        }

        fun createModeTab(label: String, modeIndex: Int): TextView {
            return TextView(this).apply {
                text = label
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(11), dp(6), dp(11))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { selectMode(modeIndex) }
            }
        }

        tabInstant = createModeTab("⚡ حل فوري", 0)
        tabExplain = createModeTab("🎙️ مساعد الشرح", 1)
        tabSheet = createModeTab("📄 ورقة أتمتة", 2)

        modeBar.addView(tabInstant)
        modeBar.addView(tabExplain)
        modeBar.addView(tabSheet)
        bottomDock.addView(modeBar)

        // Action Row: Gallery Button + Main Shutter/Radar Button
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        btnGallery = TextView(this).apply {
            text = "🖼️ الاستوديو"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(14), dp(18), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(12)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#E61E293B"))
                setStroke(dp(1), Color.parseColor("#475569"))
            }
            setOnClickListener {
                galleryLauncher.launch("image/*")
            }
        }

        btnCapture = TextView(this).apply {
            text = "📡 الرادار المباشر نشط"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(15), dp(24), dp(15))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            background = GradientDrawable().apply {
                cornerRadius = dp(26).toFloat()
                colors = intArrayOf(Color.parseColor("#0284C7"), Color.parseColor("#10B981"))
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
            }
            setOnClickListener {
                if (solveMode == 0) {
                    lastFrameSignature = null
                    Toast.makeText(this@MainActivity, "تم تنشيط مسح السؤال الحالي", Toast.LENGTH_SHORT).show()
                } else {
                    captureCurrentFrameManually()
                }
            }
        }

        actionRow.addView(btnGallery)
        actionRow.addView(btnCapture)
        bottomDock.addView(actionRow)
        root.addView(bottomDock)

        // 6. Pure Glowing Logo Splash Screen (No Text Underneath)
        splashOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#070B12"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            elevation = dp(20).toFloat()
        }

        val logoView = EvaGlowingLogoView(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(160), dp(160), Gravity.CENTER)
        }
        splashOverlay.addView(logoView)
        root.addView(splashOverlay)

        setContentView(root)
        selectMode(0)
        startSplashSequence(logoView)
    }

    private fun startSplashSequence(logoView: EvaGlowingLogoView) {
        val pulseAnim = ObjectAnimator.ofFloat(logoView, "pulseProgress", 0f, 1f).apply {
            duration = 950L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
        logoView.scaleX = 0.78f
        logoView.scaleY = 0.78f
        logoView.alpha = 0f
        logoView.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(550L)
            .start()

        Handler(Looper.getMainLooper()).postDelayed({
            splashOverlay.animate()
                .alpha(0f)
                .setDuration(420L)
                .withEndAction {
                    pulseAnim.cancel()
                    splashOverlay.visibility = View.GONE
                }
                .start()
        }, 1450L)
    }

    private fun toggleResultCardExpansion() {
        isCardExpanded = !isCardExpanded
        val targetHeight = if (isCardExpanded) dp(340) else dp(95)
        val params = resultScroll.layoutParams
        params.height = targetHeight
        resultScroll.layoutParams = params
        tvExpandHint.text = if (isCardExpanded) "طيّ ⌃" else "توسيع ⌄"
    }

    private fun selectMode(mode: Int) {
        solveMode = mode
        stopSpeechPlayback()

        val tabs = listOf(tabInstant, tabExplain, tabSheet)
        tabs.forEachIndexed { idx, tv ->
            if (idx == mode) {
                tv.setTextColor(Color.WHITE)
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    setColor(Color.parseColor("#0284C7"))
                }
            } else {
                tv.setTextColor(Color.parseColor("#94A3B8"))
                tv.background = null
            }
        }

        when (mode) {
            0 -> {
                tvResultTitle.text = "⚡ حل فوري جاهز"
                btnCapture.text = "📡 الرادار الفوري نشط"
                lastFrameSignature = null
            }
            1 -> {
                tvResultTitle.text = "🎙️ مساعد الشرح الذكي"
                btnCapture.text = "📸 التقط واشرح لي"
            }
            2 -> {
                tvResultTitle.text = "📄 محلل أوراق الأتمتة"
                btnCapture.text = "📸 صوّر الورقة بالكامل"
            }
        }
    }

    private fun toggleFlash() {
        val cam = camera ?: return
        if (!cam.cameraInfo.hasFlashUnit()) {
            Toast.makeText(this, "الفلاش غير متوفر في هذا الجهاز", Toast.LENGTH_SHORT).show()
            return
        }
        isFlashOn = !isFlashOn
        cam.cameraControl.enableTorch(isFlashOn)
        btnFlash.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (isFlashOn) Color.parseColor("#F59E0B") else Color.parseColor("#CC111827"))
            setStroke(dp(1), Color.parseColor("#334155"))
        }
    }

    private fun toggleFreeze() {
        if (!isFrozen) {
            val bmp = previewView.bitmap ?: return
            ivFrozenFrame.setImageBitmap(bmp)
            ivFrozenFrame.visibility = View.VISIBLE
            isFrozen = true
            btnFreeze.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0284C7"))
                setStroke(dp(1), Color.parseColor("#38BDF8"))
            }
            Toast.makeText(this, "تم تثبيت الصورة", Toast.LENGTH_SHORT).show()
        } else {
            ivFrozenFrame.visibility = View.GONE
            isFrozen = false
            btnFreeze.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#CC111827"))
                setStroke(dp(1), Color.parseColor("#334155"))
            }
        }
    }
    private fun setupCameraSystem() {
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
                    .also {
                        it.setAnalyzer(cameraExecutor) { imageProxy ->
                            processLiveRadarFrame(imageProxy)
                        }
                    }

                val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                cameraProvider?.unbindAll()
                camera = cameraProvider?.bindToLifecycle(this, cameraSelector, preview, imageAnalysis)
                camera?.cameraControl?.setLinearZoom(currentZoomRatio)
            } catch (e: Exception) {
                runOnUiThread {
                    tvStatus.text = "تعذر تشغيل الكاميرا"
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun processLiveRadarFrame(imageProxy: ImageProxy) {
        try {
            if (isFrozen || solveMode != 0 || isRequestInFlight) {
                imageProxy.close()
                return
            }

            val now = System.currentTimeMillis()
            if (now - lastRadarScanTime < 850L) {
                imageProxy.close()
                return
            }

            val rawBmp = imageProxyToBitmap(imageProxy)
            imageProxy.close()
            if (rawBmp == null) return

            val cropped = cropToScanBox(rawBmp)
            val sig = computeFastSignature(cropped)

            if (isSameQuestionFrame(sig, lastProcessedSig) && (now - lastSameFrameTime < 4500L)) {
                return
            }

            lastRadarScanTime = now
            lastProcessedSig = sig
            lastSameFrameTime = now

            triggerCapturePulse()
            val fastWebp = encodeToGrayscaleWebP(cropped, maxWidth = 640, quality = 62)
            dispatchToGemini(fastWebp, "image/webp", isInstantMode = true)
        } catch (_: Exception) {
            try { imageProxy.close() } catch (_: Exception) {}
        }
    }

    private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        return try {
            val bitmap = imageProxy.toBitmap()
            val rotation = imageProxy.imageInfo.rotationDegrees
            if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            } else {
                bitmap
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun cropToScanBox(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val boxW = (w * 0.84f).toInt().coerceIn(100, w)
        val boxH = (h * 0.28f).toInt().coerceIn(80, h)
        val left = ((w - boxW) / 2f).toInt().coerceAtLeast(0)
        val top = ((h - boxH) / 2f).toInt().coerceAtLeast(0)
        return Bitmap.createBitmap(src, left, top, boxW, boxH)
    }

    private fun computeFastSignature(bmp: Bitmap): LongArray {
        val small = Bitmap.createScaledBitmap(bmp, 16, 16, false)
        val sig = LongArray(64)
        var idx = 0
        for (y in 0 until 16 step 2) {
            for (x in 0 until 16 step 2) {
                val p = small.getPixel(x, y)
                val lum = (((p shr 16) and 0xFF) * 30 + ((p shr 8) and 0xFF) * 59 + (p and 0xFF) * 11) / 100
                sig[idx++] = (lum / 16).toLong()
            }
        }
        return sig
    }

    private fun isSameQuestionFrame(a: LongArray, b: LongArray?): Boolean {
        if (b == null || a.size != b.size) return false
        var diff = 0L
        for (i in a.indices) {
            diff += kotlin.math.abs(a[i] - b[i])
        }
        return diff < 28L
    }

    private fun triggerCapturePulse() {
        runOnUiThread {
            try {
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(28L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(28L)
                }
            } catch (_: Exception) {}

            scanBoxView.animate()
                .scaleX(1.025f)
                .scaleY(1.025f)
                .setDuration(110)
                .withEndAction {
                    scanBoxView.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
                }
                .start()
        }
    }

    private fun handleGalleryUri(uri: Uri) {
        try {
            val stream = contentResolver.openInputStream(uri) ?: return
            val bmp = BitmapFactory.decodeStream(stream)
            stream.close()
            if (bmp == null) return

            if (!checkAndConsumeQuota()) return

            frozenBitmap = bmp
            isFrozen = true
            frozenPreview.setImageBitmap(bmp)
            frozenPreview.visibility = View.VISIBLE
            btnFreeze.setActive(true)

            val isInstant = (solveMode == 0)
            val payload = if (isInstant) {
                encodeToGrayscaleWebP(bmp, maxWidth = 800, quality = 70)
            } else {
                encodeToColorWebP(bmp, maxWidth = 1280, quality = 82)
            }
            dispatchToGemini(payload, "image/webp", isInstantMode = isInstant)
        } catch (_: Exception) {
            runOnUiThread { tvStatus.text = "تعذر قراءة الصورة من الاستوديو" }
        }
    }

    private fun captureManualShot() {
        if (isRequestInFlight) return
        if (!checkAndConsumeQuota()) return

        val bmp = frozenBitmap ?: previewView.bitmap
        if (bmp == null) {
            tvStatus.text = "الكاميرا غير جاهزة بعد"
            return
        }

        val targetBmp = if (solveMode == 1) cropToScanBox(bmp) else bmp
        val payload = encodeToColorWebP(targetBmp, maxWidth = 1280, quality = 82)
        dispatchToGemini(payload, "image/webp", isInstantMode = false)
    }

    private fun encodeToGrayscaleWebP(src: Bitmap, maxWidth: Int, quality: Int): String {
        val ratio = if (src.width > maxWidth) maxWidth.toFloat() / src.width.toFloat() else 1f
        val targetW = (src.width * ratio).toInt().coerceAtLeast(64)
        val targetH = (src.height * ratio).toInt().coerceAtLeast(64)
        val scaled = Bitmap.createScaledBitmap(src, targetW, targetH, true)

        val grayBmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(grayBmp)
        val paint = Paint().apply {
            val cm = ColorMatrix().apply { setSaturation(0f) }
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(scaled, 0f, 0f, paint)

        val baos = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        grayBmp.compress(format, quality, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    private fun encodeToColorWebP(src: Bitmap, maxWidth: Int, quality: Int): String {
        val ratio = if (src.width > maxWidth) maxWidth.toFloat() / src.width.toFloat() else 1f
        val targetW = (src.width * ratio).toInt().coerceAtLeast(64)
        val targetH = (src.height * ratio).toInt().coerceAtLeast(64)
        val scaled = Bitmap.createScaledBitmap(src, targetW, targetH, true)

        val baos = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        scaled.compress(format, quality, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    private fun buildModePrompt(): String {
        return when (solveMode) {
            0 -> "أنت مساعد حل فوري فائق السرعة. اقرأ السؤال الموجود في الصورة وأعطِ الإجابة الصحيحة النهائية فقط في سطر واحد مختصر جداً ومباشر بدون أي مقدمات أو شرح أو رموز."
            1 -> "أنتِ معلمة ومساعدة ذكية تشرحين للطالب باللهجة السورية العامية الحلوة والبسيطة والمختصرة جداً، كأنك جالسة معه وتشرحين له بعفوية ووضوح. وضّحي شو موجود بالصورة أو اشرحي فكرة السؤال والحل بجمل قصيرة وسلسة وممتعة تخلّي الواحد يحب يفهم. وإذا كانت الورقة باللغة الإنجليزية أو أي لغة أجنبية، ترجميها واشرحي معناها باللهجة السورية ببساطة واختصار. ممنوع استخدام أي رموز أو نجوم أو تعداد نقطي أو تنسيق، واكتبي فقط بنقاط وفواصل طبيعية ليُقرأ الكلام بصوت أنثوي واقعي."
            else -> "أنتِ مساعدة دراسية تحلين أوراق الأسئلة والأتمتة بدقة. اقرئي جميع الأسئلة في الورقة، واذكري رقم كل سؤال مع الإجابة الصحيحة وتوضيح قصير جداً باللهجة السورية العامية البسيطة لكل نقطة. تجنبي الرموز والنجوم المعقدة."
        }
    }

    private fun dispatchToGemini(base64Image: String, mimeType: String, isInstantMode: Boolean) {
        if (isRequestInFlight) return
        if (!isInstantMode && !checkAndConsumeQuota()) return

        isRequestInFlight = true
        runOnUiThread {
            tvStatus.text = if (isInstantMode) "⚡ جاري الحل الفوري..." else "🎙️ جاري التحليل والشرح..."
            if (!isInstantMode) {
                tvResultBody.text = "لحظة من فضلك، عم اقرأ الصورة وجهّزلك الشرح..."
                expandTopPanel(true)
            }
        }

        Thread {
            var successText: String? = null
            var lastErrorCode = 0

            val keysSnapshot = apiKeys.toList()
            for (key in keysSnapshot) {
                try {
                    val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("x-goog-api-key", key)
                        connectTimeout = 15000
                        readTimeout = if (isInstantMode) 12000 else 35000
                        doOutput = true
                    }

                    val inlineObj = JSONObject().apply {
                        put("mime_type", mimeType)
                        put("data", base64Image)
                    }
                    val partsArr = JSONArray().apply {
                        put(JSONObject().put("text", buildModePrompt()))
                        put(JSONObject().put("inline_data", inlineObj))
                    }
                    val body = JSONObject().apply {
                        put("contents", JSONArray().put(JSONObject().put("parts", partsArr)))
                        put("generationConfig", JSONObject().apply {
                            put("temperature", if (isInstantMode) 0.1 else 0.45)
                            put("maxOutputTokens", if (isInstantMode) 120 else 900)
                        })
                    }

                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

                    val code = conn.responseCode
                    lastErrorCode = code
                    if (code == 200) {
                        val resp = conn.inputStream.bufferedReader().readText()
                        val candidates = JSONObject(resp).optJSONArray("candidates")
                        if (candidates != null && candidates.length() > 0) {
                            val parts = candidates.getJSONObject(0)
                                .getJSONObject("content")
                                .getJSONArray("parts")
                            val sb = StringBuilder()
                            for (i in 0 until parts.length()) {
                                sb.append(parts.getJSONObject(i).optString("text", ""))
                            }
                            val cleaned = sb.toString().replace(Regex("[*#`~]"), "").trim()
                            if (cleaned.isNotEmpty()) {
                                successText = cleaned
                                break
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            isRequestInFlight = false
            runOnUiThread {
                if (successText != null) {
                    val finalAnswer = successText!!
                    lastAnswerText = finalAnswer
                    if (isInstantMode) consumeSilentQuota()

                    tvStatus.text = if (isInstantMode) "✅ تم الحل الفوري" else "✅ جاهز"
                    tvResultBody.text = finalAnswer
                    saveHistoryItem(
                        modeTitle = when (solveMode) {
                            0 -> "حل فوري"
                            1 -> "مساعد الشرح"
                            else -> "ورقة أتمتة"
                        },
                        content = finalAnswer
                    )

                    if (!isInstantMode) {
                        expandTopPanel(true)
                        speakWithGeminiFemaleVoice(finalAnswer)
                    } else {
                        speakFastDeviceFemale(finalAnswer)
                    }
                } else {
                    tvStatus.text = "⚠️ تعذر الاتصال ($lastErrorCode)"
                    if (!isInstantMode) {
                        tvResultBody.text = "تأكد من اتصال الإنترنت أو جرب مرة ثانية."
                    }
                }
            }
        }.start()
    }

    private fun speakFastDeviceFemale(text: String) {
        if (isMuted) return
        val clean = text.replace(Regex("[*#_•`~\\[\\]()]"), "").trim()
        if (clean.isEmpty()) return
        try {
            tts?.setSpeechRate(1.22f)
            tts?.setPitch(1.12f)
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "EVA_INSTANT")
        } catch (_: Exception) {}
    }

    private fun speakWithGeminiFemaleVoice(rawText: String) {
        if (isMuted) return
        val cleanText = rawText
            .replace(Regex("[*#_•`~\\[\\]()]"), "")
            .replace("\n", "، ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isEmpty()) return

        runOnUiThread {
            btnStopExplain.visibility = View.VISIBLE
        }

        Thread {
            var played = false
            val keysSnapshot = apiKeys.toList()
            for (key in keysSnapshot) {
                try {
                    val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("x-goog-api-key", key)
                        connectTimeout = 15000
                        readTimeout = 28000
                        doOutput = true
                    }

                    val body = JSONObject().apply {
                        put("contents", JSONArray().put(JSONObject().apply {
                            put("parts", JSONArray().put(JSONObject().apply {
                                put("text", "اقرئي النص التالي بصوت فتاة سورية دافئة وعفوية وواقعية وبنبرة طبيعية سلسة: $cleanText")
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
                    tts?.setSpeechRate(1.04f)
                    tts?.setPitch(1.08f)
                    tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "EVA_FALLBACK")
                }
            }
        }.start()
    }

    private fun stopSpeechAndCollapse() {
        try {
            geminiMediaPlayer?.stop()
            geminiMediaPlayer?.release()
        } catch (_: Exception) {}
        geminiMediaPlayer = null
        try {
            tts?.stop()
        } catch (_: Exception) {}
        runOnUiThread {
            btnStopExplain.visibility = View.GONE
            expandTopPanel(false)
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
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[20] = 1; header[22] = 1
        header[24] = (sampleRate and 0xff).toByte(); header[25] = (sampleRate shr 8 and 0xff).toByte()
        header[26] = (sampleRate shr 16 and 0xff).toByte(); header[27] = (sampleRate shr 24 and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte(); header[29] = (byteRate shr 8 and 0xff).toByte()
        header[30] = (byteRate shr 16 and 0xff).toByte(); header[31] = (byteRate shr 24 and 0xff).toByte()
        header[32] = 2; header[34] = 16
        header[36] = 'd'.code.toByte(); header[37] = 'a'.toByte(); header[38] = 't'.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (pcmData.size and 0xff).toByte(); header[41] = (pcmData.size shr 8 and 0xff).toByte()
        header[42] = (pcmData.size shr 16 and 0xff).toByte(); header[43] = (pcmData.size shr 24 and 0xff).toByte()
        return header + pcmData
    }
    private fun showModernHistoryBottomSheet() {
        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(24))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F172A"))
                cornerRadii = floatArrayOf(dp(26).toFloat(), dp(26).toFloat(), dp(26).toFloat(), dp(26).toFloat(), 0f, 0f, 0f, 0f)
            }
        }

        // مقبض السحب العلوي
        val handle = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(5)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(16)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#334155"))
                cornerRadius = dp(4).toFloat()
            }
        }
        root.addView(handle)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
        }

        val titleTv = TextView(this).apply {
            text = "📚 سجل الإجابات الذكي"
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(titleTv)

        val btnClearAll = TextView(this).apply {
            text = "مسح الكل"
            textSize = 13f
            setTextColor(Color.parseColor("#F87171"))
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A1215"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                prefs.edit().remove("history_list").apply()
                Toast.makeText(this@MainActivity, "تم مسح السجل بالكامل", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
        header.addView(btnClearAll)
        root.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380))
        }
        val listLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val rawHistory = prefs.getString("history_list", "[]") ?: "[]"
        val arr = try { org.json.JSONArray(rawHistory) } catch (_: Exception) { org.json.JSONArray() }

        if (arr.length() == 0) {
            val emptyTv = TextView(this).apply {
                text = "لا توجد إجابات محفوظة بعد.\nالتقط أي سؤال وسيُحفظ هنا تلقائياً!"
                textSize = 14.5f
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(48), dp(16), dp(48))
            }
            listLayout.addView(emptyTv)
        } else {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val modeStr = item.optString("mode", "حل فوري")
                val timeStr = item.optString("time", "")
                val ansStr = item.optString("answer", "")

                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#1E293B"))
                        cornerRadius = dp(16).toFloat()
                        setStroke(1, Color.parseColor("#334155"))
                    }
                }

                val topRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val badge = TextView(this).apply {
                    text = "$modeStr • $timeStr"
                    textSize = 12f
                    setTextColor(Color.parseColor("#38BDF8"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val copyItemBtn = TextView(this).apply {
                    text = "نسخ"
                    textSize = 12f
                    setTextColor(Color.parseColor("#34D399"))
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#064E3B"))
                        cornerRadius = dp(10).toFloat()
                    }
                    setOnClickListener {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("EvaAnswer", ansStr))
                        Toast.makeText(this@MainActivity, "تم النسخ ✓", Toast.LENGTH_SHORT).show()
                    }
                }
                topRow.addView(badge)
                topRow.addView(copyItemBtn)
                card.addView(topRow)

                val bodyTv = TextView(this).apply {
                    text = ansStr
                    textSize = 14f
                    setTextColor(Color.parseColor("#F1F5F9"))
                    setPadding(0, dp(8), 0, 0)
                }
                card.addView(bodyTv)
                listLayout.addView(card)
            }
        }

        scroll.addView(listLayout)
        root.addView(scroll)
        dialog.setContentView(root)
        dialog.show()
    }

    private fun showModernSettingsBottomSheet() {
        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(26))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F172A"))
                cornerRadii = floatArrayOf(dp(26).toFloat(), dp(26).toFloat(), dp(26).toFloat(), dp(26).toFloat(), 0f, 0f, 0f, 0f)
            }
        }

        val handle = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(5)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(16)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#334155"))
                cornerRadius = dp(4).toFloat()
            }
        }
        root.addView(handle)

        val titleTv = TextView(this).apply {
            text = "⚙️ الإعدادات واشتراك VIP"
            textSize = 18.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(14))
        }
        root.addView(titleTv)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(420))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // بطاقة حالة الاشتراك وكود الجهاز
        val vipCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(18).toFloat()
                setStroke(1, Color.parseColor("#F59E0B"))
            }
        }

        val devId = getEvaDeviceId()
        val statusText = if (isProActive()) {
            val exp = prefs.getLong("pro_expiry", 0L)
            val daysLeft = ((exp - System.currentTimeMillis()) / (1000L * 60 * 60 * 24)).coerceAtLeast(1)
            "👑 اشتراك VIP مفعّل (متبقي $daysLeft يوم)"
        } else {
            val rem = (10 - prefs.getInt("trial_used", 0)).coerceAtLeast(0)
            "🎁 الباقة المجانية (متبقي $rem محاولات)"
        }

        val statusTv = TextView(this).apply {
            text = statusText
            textSize = 15f
            setTextColor(Color.parseColor("#FBBF24"))
            typeface = Typeface.DEFAULT_BOLD
        }
        vipCard.addView(statusTv)

        val devRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(12))
        }
        val devTv = TextView(this).apply {
            text = "كود جهازك: $devId"
            textSize = 14f
            setTextColor(Color.parseColor("#38BDF8"))
            typeface = Typeface.MONOSPACE
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnCopyDev = TextView(this).apply {
            text = "نسخ الكود"
            textSize = 12.5f
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0284C7"))
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("DeviceID", devId))
                Toast.makeText(this@MainActivity, "تم نسخ كود الجهاز: $devId", Toast.LENGTH_SHORT).show()
            }
        }
        devRow.addView(devTv)
        devRow.addView(btnCopyDev)
        vipCard.addView(devRow)

        val codeInput = EditText(this).apply {
            hint = "أدخل شيفرة التفعيل PRO-XXXX-XXXX"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            textSize = 14.5f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F172A"))
                cornerRadius = dp(12).toFloat()
                setStroke(1, Color.parseColor("#475569"))
            }
        }
        vipCard.addView(codeInput)

        val btnActivate = TextView(this).apply {
            text = "تفعيل اشتراك VIP الآن"
            textSize = 14.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.parseColor("#10B981"), Color.parseColor("#059669"))).apply {
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                val entered = codeInput.text.toString().trim().uppercase()
                if (verifyVipCode(devId, entered)) {
                    val expiry = System.currentTimeMillis() + (90L * 24 * 60 * 60 * 1000)
                    prefs.edit().putLong("pro_expiry", expiry).apply()
                    updateTrialBadge()
                    Toast.makeText(this@MainActivity, "🎉 مبروك! تم تفعيل VIP لمدة 3 شهور بنجاح", Toast.LENGTH_LONG).show()
                    dialog.dismiss()
                } else {
                    Toast.makeText(this@MainActivity, "❌ كود التفعيل غير صحيح لهذا الجهاز", Toast.LENGTH_SHORT).show()
                }
            }
        }
        vipCard.addView(btnActivate)

        val btnBuyTg = TextView(this).apply {
            text = "💬 طلب كود التفعيل عبر تلغرام ($offerTitle - $offerPrice)"
            textSize = 13f
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(12), dp(10), dp(4))
            setOnClickListener {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/$salesBotUsername")))
                } catch (_: Exception) {}
            }
        }
        vipCard.addView(btnBuyTg)
        content.addView(vipCard)

        // بطاقة طريقة الاستخدام الحديثة
        val guideCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(18).toFloat()
            }
        }
        val guideTitle = TextView(this).apply {
            text = "📖 دليل الاستخدام السريع"
            textSize = 15.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        }
        guideCard.addView(guideTitle)

        val guideBody = TextView(this).apply {
            text = "• ⚡ حل فوري: وجّه الكاميرا على أي سؤال ليقرأه ويحله تلقائياً بأقصى سرعة.\n" +
                   "• 🎙️ مساعد الشرح: يشرح لك أي سؤال أو يترجم أي ورقة أجنبية بصوت طبيعي وبالعامية السورية الحلوة.\n" +
                   "• 📄 ورقة أتمتة: يحل ورقة الأسئلة الكاملة دفعة واحدة.\n" +
                   "• ❄️ زر التجميد: يثبّت صورة الكاميرا لتقرأ براحتك بدون تحريك اليد.\n" +
                   "• ⏹ إيقاف الشرح: يوقف الصوت ويطوي البوكس العلوي فوراً بأي لحظة."
            textSize = 13.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        guideCard.addView(guideBody)
        content.addView(guideCard)

        val footerTv = TextView(this).apply {
            text = "Eva AI v2.5 • تطوير: وسام حوا (@$channelUsername)"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(4))
        }
        content.addView(footerTv)

        scroll.addView(content)
        root.addView(scroll)
        dialog.setContentView(root)
        dialog.show()
    }

    private fun verifyVipCode(deviceId: String, enteredCode: String): Boolean {
        return try {
            val raw = "$deviceId|90D|WESAM_EVA_AI_2026_PRO_SECRET"
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { "%02X".format(it) }
            val expected = "PRO-${hex.substring(0, 4)}-${hex.substring(4, 8)}"
            enteredCode == expected
        } catch (_: Exception) {
            false
        }
    }

    private fun saveToHistory(modeName: String, answer: String) {
        try {
            val raw = prefs.getString("history_list", "[]") ?: "[]"
            val oldArr = org.json.JSONArray(raw)
            val newArr = org.json.JSONArray()
            val timeStr = java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date())
            val obj = JSONObject().apply {
                put("mode", modeName)
                put("time", timeStr)
                put("answer", answer)
            }
            newArr.put(obj)
            for (i in 0 until minOf(oldArr.length(), 49)) {
                newArr.put(oldArr.getJSONObject(i))
            }
            prefs.edit().putString("history_list", newArr.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}


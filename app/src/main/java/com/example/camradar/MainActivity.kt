package com.example.camradar

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.pdf.PdfDocument
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.text.InputType
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.PathParser
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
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
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    // قائمة مفاتيح API لتوزيع الضغط العالي تلقائياً بين المستخدمين
    private fun decodeKey(b64: String): String =
        String(android.util.Base64.decode(b64, android.util.Base64.DEFAULT), Charsets.UTF_8).trim()

    private val apiKeys = mutableListOf(
        decodeKey("QVEuQWI4Uk42S0tpUzJYOHVXYXAtN1JQOHd5OWpIQmxRWVVUcHQ2bmtrVHNwaEIyaHlSM0E="),
        decodeKey("QVEuQWI4Uk42SjBST3M5Y0x2cFJWbktTSmFtZ255NTJpNEpIeWRUeEdTQVNZSVYydnlsOFE="),
        decodeKey("QVEuQWI4Uk42S3FIYzN2NVRINmItczU5a0lZT3VGTk84ZmxuU0ZUSkRYb2dIWEpVaVd3YlE="),
        decodeKey("QVEuQWI4Uk42THFoaDNmcFJUUU4wWG5ubzE5UTRCZ2hISTluT3RRUFN0OENkdXlyems2TUE="),
        decodeKey("QVEuQWI4Uk42S01jcktUZlhHSTZ2QXVzUUhGRmxlV2g0SFpiZVRwQUYzWGFYSWs3UGVab3c=")
    )

    // بناء روابط تلغرام ديناميكياً لضمان عدم اقتطاعها أبداً
    private val telegramBase = "https://" + "t.me/"
    private val telegramSalesUrl = telegramBase + "EvaAI_Sales_bot"
    private var telegramChannelUrl = telegramBase + "EvaAI_App"
    // رابط ملف التحكم السحابي الدائم
    private val remoteConfigUrl = "https://githubusercontent.com"

    private var currentKeyIndex = 0
    private var currentOfferTitle = "اشتراك Eva AI VIP لمدة 3 شهور"
    private var currentOfferPrice = "2$ فقط"
    private var sponsorBannerText = ""
    private var sponsorBannerLink = ""
    private val fullRemoteConfigUrl = "https://githubusercontent.com" + "wessamhawa1995-maker/CamRadarPro/main/config.json"

    // ألوان الهوية البصرية المستخرجة من ملف SVG
    private val colorEmerald = Color.parseColor("#42B777")
    private val colorTeal = Color.parseColor("#489A9B")
    private val colorRoyalBlue = Color.parseColor("#4F7CBE")
    private val colorNeonCyan = Color.parseColor("#00E5FF")
    private val colorGoldVip = Color.parseColor("#FFD54F")

    // إعدادات النظام والباقات
    private val dailyFreeLimit = 10
    private var solveMode = 0 // 0 = مباشر، 1 = شرح، 2 = أتمتة
    private var isFlashOn = false
    private var isMuted = false
    private var isHumanVoiceInExplain = true
    private var isSoundEffectsEnabled = true
    private var isAnswerExpanded = false
    private var lastSpokenText = ""
    private var fullExplanationText = ""
    private var currentExamRawText = ""
    private var deviceRotationDegrees = 0

    private var cameraControl: Camera? = null
    private var orientationListener: OrientationEventListener? = null

    private lateinit var rootLayout: FrameLayout
    private lateinit var viewFinder: PreviewView
    private lateinit var galleryImageView: ImageView
    private lateinit var btnCloseGallery: TextView
    private lateinit var scanBoxView: InteractiveScanBox
    private lateinit var topCapsule: LinearLayout
    private lateinit var sponsorBannerBox: LinearLayout
    private lateinit var tvSponsorText: TextView
    private lateinit var expandedExplanationBox: LinearLayout
    private lateinit var tvExpandedText: TextView
    private lateinit var btnExpandToggle: TextView
    private lateinit var historyDrawer: LinearLayout
    private lateinit var historyListContainer: LinearLayout

    private lateinit var examSheetOverlay: FrameLayout
    private lateinit var examSheetCard: LinearLayout
    private lateinit var examSheetContainer: LinearLayout

    private lateinit var settingsOverlay: FrameLayout
    private lateinit var settingsCard: LinearLayout
    private lateinit var settingsContentContainer: LinearLayout

    private lateinit var paywallOverlay: FrameLayout
    private lateinit var paywallCard: LinearLayout
    private lateinit var tvPaywallOffer: TextView
    private lateinit var tvDeviceCodeDisplay: TextView
    private lateinit var etActivationCode: EditText

    private lateinit var splashOverlay: FrameLayout
    private lateinit var splashLogoView: PureSvgLogoView

    private lateinit var btnFlashIcon: FlashIconView
    private lateinit var btnSoundIcon: SoundWaveIconView
    private lateinit var btnHistoryIcon: HistoryIconView
    private lateinit var btnSettingsIcon: SettingsIconView
    private lateinit var zoomWheelView: ZoomWheelView
    private lateinit var btnFloatingStopSpeech: TextView
    private lateinit var modeSwitcherView: LiquidModeSwitcherView
    private lateinit var btnRadarCircle: RadarButtonView
    private lateinit var btnScanLogo: LogoShutterButtonView
    private lateinit var btnGalleryCircle: GalleryButtonView
    private lateinit var tvAnswer: TextView
    private lateinit var tvSpeed: TextView

    private var tts: TextToSpeech? = null
    private val toneGen = ToneGenerator(AudioManager.STREAM_SYSTEM, 85)
    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val networkExecutor = Executors.newCachedThreadPool()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var isRadarRunning = false
    private var isProcessingRequest = false
    private var isHistoryExpanded = false
    private var activeGalleryBitmap: Bitmap? = null
    private var lastFrameSignature = ""
    private var lastSolvedSignature = ""
    private var stablePaperFrames = 0
    private var radarPulseAnimator: ObjectAnimator? = null

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            loadGalleryImageForCropping(uri)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        loadLocalPreferences()
        setupProGlobalUI()
        setupOrientationSensor()
        playCinematicSplash()
        fetchRemoteConfig()

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                configureHighQualityArabicVoice()
            }
        }

        btnRadarCircle.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            animateSpringPress(btnRadarCircle)
            if (isHistoryExpanded) closeHistorySmoothly()
            if (activeGalleryBitmap != null) closeGalleryPreview()

            if (!canPerformScan()) {
                showPaywallOverlay()
                return@setOnClickListener
            }

            isRadarRunning = !isRadarRunning
            playUiSound(if (isRadarRunning) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_ACK)
            btnRadarCircle.setActive(isRadarRunning)
            scanBoxView.setRadarActive(isRadarRunning)
            if (isRadarRunning) {
                lastSolvedSignature = ""
                stablePaperFrames = 0
                startRadarPulse()
                startRadarLoop()
            } else {
                stopRadarPulse()
                scanBoxView.setBoxStateColor(if (solveMode == 2) colorNeonCyan else colorEmerald)
            }
        }

        btnScanLogo.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            playUiSound(ToneGenerator.TONE_CDMA_PIP)
            animateSpringPress(btnScanLogo)
            btnScanLogo.triggerOutwardRipple()
            if (isHistoryExpanded) closeHistorySmoothly()
            if (!canPerformScan()) {
                showPaywallOverlay()
                return@setOnClickListener
            }
            if (!isProcessingRequest) captureAndAnalyze(forceSend = true)
        }

        btnGalleryCircle.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            playUiSound(ToneGenerator.TONE_PROP_ACK)
            animateSpringPress(btnGalleryCircle)
            if (isHistoryExpanded) closeHistorySmoothly()
            if (!isProcessingRequest) {
                pickImageLauncher.launch("image/*")
            }
        }

        btnCloseGallery.setOnClickListener {
            playUiSound(ToneGenerator.TONE_PROP_ACK)
            closeGalleryPreview()
        }

        btnFlashIcon.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            playUiSound(ToneGenerator.TONE_PROP_ACK)
            animateSpringPress(btnFlashIcon)
            isFlashOn = !isFlashOn
            cameraControl?.cameraControl?.enableTorch(isFlashOn)
            btnFlashIcon.setActive(isFlashOn)
        }

        btnSoundIcon.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            playUiSound(ToneGenerator.TONE_PROP_ACK)
            animateSpringPress(btnSoundIcon)
            if ((solveMode == 1 || solveMode == 2) && lastSpokenText.isNotBlank() && !isMuted) {
                speakSmartText(lastSpokenText, isExplainMode = (solveMode == 1))
                btnSoundIcon.triggerWavePulse()
            } else {
                isMuted = !isMuted
                btnSoundIcon.setMuted(isMuted)
                if (isMuted) {
                    tts?.stop()
                } else if (lastSpokenText.isNotBlank() && solveMode == 0) {
                    speakSmartText(lastSpokenText, isExplainMode = false)
                    btnSoundIcon.triggerWavePulse()
                }
            }
            }
        btnHistoryIcon.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            playUiSound(ToneGenerator.TONE_PROP_ACK)
            animateSpringPress(btnHistoryIcon)
            toggleHistoryDrawer()
        }

        btnSettingsIcon.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            playUiSound(ToneGenerator.TONE_PROP_ACK)
            animateSpringPress(btnSettingsIcon)
            if (isHistoryExpanded) closeHistorySmoothly()
            openSettingsOverlay()
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 101)
        }
    }
    private fun loadLocalPreferences() {
        val prefs = getSharedPreferences("EvaAIPrefs", Context.MODE_PRIVATE)
        isHumanVoiceInExplain = prefs.getBoolean("human_voice_explain", true)
        isSoundEffectsEnabled = prefs.getBoolean("sound_effects", true)
    }

    private fun configureHighQualityArabicVoice() {
        val engine = tts ?: return
        val arabicLocale = Locale("ar")
        engine.language = arabicLocale
        try {
            val voices = engine.voices
            if (voices != null) {
                // اختيار أعلى صوت عربي جودةً (أصوات Google العصبية/عالية الدقة)
                val bestArabicVoice = voices
                    .filter { it.locale.language == "ar" }
                    .maxByOrNull { v ->
                        var score = v.quality
                        if (!v.isNetworkConnectionRequired) score += 50
                        if (v.name.contains("arc", ignoreCase = true) || v.name.contains("ard", ignoreCase = true)) score += 100
                        score
                    }
                if (bestArabicVoice != null) {
                    engine.voice = bestArabicVoice
                }
            }
        } catch (_: Exception) {
        }
        engine.setPitch(0.98f)
        engine.setSpeechRate(1.15f)
        engine.speak("", TextToSpeech.QUEUE_FLUSH, null, "warmup")
    }

    private var geminiMediaPlayer: android.media.MediaPlayer? = null

      private fun stopAllSpeech() {
        try {
            geminiMediaPlayer?.stop()
            geminiMediaPlayer?.release()
        } catch (_: Exception) {}
        geminiMediaPlayer = null
        tts?.stop()
        runOnUiThread {
            if (::btnFloatingStopSpeech.isInitialized) {
                btnFloatingStopSpeech.visibility = View.GONE
            }
        }
    }

    private fun speakSmartText(text: String, isExplainMode: Boolean) {
        if (isMuted) return
        val cleanText = text
            .replace(Regex("[*#_•`~\\[\\]()]"), "")
            .replace("\n", "، ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isEmpty()) return

        if (isExplainMode || solveMode == 2) {
            runOnUiThread {
                if (::btnFloatingStopSpeech.isInitialized) {
                    btnFloatingStopSpeech.visibility = View.VISIBLE
                }
            }
            networkExecutor.execute {
                val part1 = "https://" + "generativelanguage."
                val part2 = "googleapis" + ".com"
                val part3 = "/v1beta/models/"
                val part4 = "gemini-2.5-flash-preview-tts:generateContent"
                val ttsEndpoint = part1 + part2 + part3 + part4
                var played = false

                for (key in apiKeys) {
                    try {
                        val url = URL(ttsEndpoint)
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
                                    put("text", "اقرئي النص التالي بصوت بنت سورية طبيعية وهادئة وبأسلوب عفوي بدون تكلف: $cleanText")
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
                            val b64 = JSONObject(resp).getJSONArray("candidates").getJSONObject(0)
                                .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
                                .getJSONObject("inlineData").getString("data")
                            val pcm = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                            val wav = if (pcm.size > 4 && pcm[0] == 'R'.code.toByte()) pcm else buildWavHeader(pcm, 24000) + pcm
                            val file = java.io.File(cacheDir, "eva_tts.wav")
                            file.writeBytes(wav)

                            runOnUiThread {
                                try {
                                    stopAllSpeech()
                                    if (::btnFloatingStopSpeech.isInitialized) {
                                        btnFloatingStopSpeech.visibility = View.VISIBLE
                                    }
                                    geminiMediaPlayer = android.media.MediaPlayer().apply {
                                        setAudioAttributes(
                                            android.media.AudioAttributes.Builder()
                                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                                                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                                                .build()
                                        )
                                        setDataSource(file.absolutePath)
                                        setOnCompletionListener {
                                            if (::btnFloatingStopSpeech.isInitialized) {
                                                btnFloatingStopSpeech.visibility = View.GONE
                                            }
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
                        if (::btnFloatingStopSpeech.isInitialized) {
                            btnFloatingStopSpeech.visibility = View.GONE
                        }
                    }
                }
            }
        } else {
            val engine = tts ?: return
            engine.setPitch(1.18f)
            engine.setSpeechRate(1.55f)
            engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "eva_speech")
        }
    }

    private fun buildWavHeader(pcmData: ByteArray, sampleRate: Int): ByteArray {
        val totalLen = pcmData.size + 36
        val byteRate = sampleRate * 2
        return byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            (totalLen and 0xff).toByte(), (totalLen shr 8 and 0xff).toByte(), (totalLen shr 16 and 0xff).toByte(), (totalLen shr 24 and 0xff).toByte(),
            'W'.code.toByte(), 'A'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte(),
            'f'.code.toByte(), 'm'.code.toByte(), 't'.code.toByte(), ' '.code.toByte(),
            16, 0, 0, 0, 1, 0, 1, 0,
            (sampleRate and 0xff).toByte(), (sampleRate shr 8 and 0xff).toByte(), (sampleRate shr 16 and 0xff).toByte(), (sampleRate shr 24 and 0xff).toByte(),
            (byteRate and 0xff).toByte(), (byteRate shr 8 and 0xff).toByte(), (byteRate shr 16 and 0xff).toByte(), (byteRate shr 24 and 0xff).toByte(),
            2, 0, 16, 0,
            'd'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'a'.code.toByte(),
            (pcmData.size and 0xff).toByte(), (pcmData.size shr 8 and 0xff).toByte(), (pcmData.size shr 16 and 0xff).toByte(), (pcmData.size shr 24 and 0xff).toByte()
        )
    }

    private fun fetchRemoteConfig() {
        if (fullRemoteConfigUrl.isBlank()) return
        networkExecutor.execute {
            try {
                val fixedUrl = fullRemoteConfigUrl.replace(
                    "https://githubusercontent.com",
                    "https://githubusercontent.com"
                )
                val conn = (URL(fixedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 6000
                }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val title = json.optString("offer_title", currentOfferTitle)
                    val price = json.optString("offer_price", currentOfferPrice)
                    val chUser = json.optString("channel_username", "")
                    val spEnabled = json.optBoolean("sponsor_enabled", false)
                    val spText = json.optString("sponsor_text", "")
                    val spUser = json.optString("sponsor_username", "")

                    val extraKeysArr = json.optJSONArray("extra_keys")
                    if (extraKeysArr != null && extraKeysArr.length() > 0) {
                        apiKeys.clear()
                        for (i in 0 until extraKeysArr.length()) {
                            val rawItem = extraKeysArr.optString(i).trim()
                            val k = if (rawItem.startsWith("AQ.") || rawItem.startsWith("AIza")) {
                                rawItem
                            } else {
                                try {
                                    String(Base64.decode(rawItem, Base64.DEFAULT), Charsets.UTF_8).trim()
                                } catch (e: Exception) {
                                    ""
                                }
                            }
                            if (k.isNotEmpty() && !apiKeys.contains(k)) {
                                apiKeys.add(k)
                            }
                        }
                    }


                    mainHandler.post {
                        currentOfferTitle = title
                        currentOfferPrice = price
                        if (chUser.isNotBlank()) telegramChannelUrl = telegramBase + chUser
                        if (spEnabled && spText.isNotBlank()) {
                            sponsorBannerText = spText
                            sponsorBannerLink = if (spUser.startsWith("http")) spUser else if (spUser.isNotBlank()) telegramBase + spUser else telegramSalesUrl
                            tvSponsorText.text = sponsorBannerText
                            sponsorBannerBox.visibility = View.VISIBLE
                        } else {
                            sponsorBannerBox.visibility = View.GONE
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun setupOrientationSensor() {
        orientationListener = object : OrientationEventListener(this, SensorManager.SENSOR_DELAY_UI) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                deviceRotationDegrees = when (orientation) {
                    in 60..120 -> 270
                    in 240..300 -> 90
                    in 150..210 -> 180
                    else -> 0
                }
            }
        }
        if (orientationListener?.canDetectOrientation() == true) {
            orientationListener?.enable()
        }
    }

    private fun playUiSound(toneType: Int) {
        if (!isSoundEffectsEnabled) return
        try {
            toneGen.startTone(toneType, 45)
        } catch (_: Exception) {
        }
    }

    private fun setupProGlobalUI() {
        rootLayout = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            setOnClickListener {
                if (isHistoryExpanded) closeHistorySmoothly()
            }
        }

        viewFinder = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener {
                if (isHistoryExpanded) closeHistorySmoothly()
            }
        }
        rootLayout.addView(viewFinder)

        galleryImageView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.parseColor("#080B10"))
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootLayout.addView(galleryImageView)

        scanBoxView = InteractiveScanBox(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootLayout.addView(scanBoxView)

        btnCloseGallery = TextView(this).apply {
            text = "إغلاق الصورة"
            setTextColor(Color.WHITE)
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(34, 15, 34, 15)
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DD141B29"))
                cornerRadius = 42f
                setStroke(2, colorNeonCyan)
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply { bottomMargin = 355 }
        }
        rootLayout.addView(btnCloseGallery)

        // الحاوية العلوية المدمجة
        val topStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            ).apply { setMargins(26, 48, 26, 0) }
        }

        // شريط أيقونات التحكم العلوي الاحترافي (فلاش، موجة صوتية، سجل، إعدادات)
        val topActionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 0, 4, 14)
        }

        btnFlashIcon = FlashIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(110, 110)
        }

        val topSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        btnSoundIcon = SoundWaveIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(110, 110).apply { marginEnd = 14 }
        }

        btnHistoryIcon = HistoryIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(110, 110).apply { marginEnd = 14 }
        }

        btnSettingsIcon = SettingsIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(110, 110)
        }

        topActionRow.addView(btnFlashIcon)
        topActionRow.addView(topSpacer)
        topActionRow.addView(btnSoundIcon)
        topActionRow.addView(btnHistoryIcon)
        topActionRow.addView(btnSettingsIcon)
        topStack.addView(topActionRow)
        // كبسولة عرض النتيجة الأرحب والأكثر تفاعلية
        val glassOuter = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#A61E293B"), Color.parseColor("#DC0B101B"))
        ).apply {
            cornerRadius = 44f
            setStroke(2, Color.parseColor("#55FFFFFF"))
        }
        val glassInnerHighlight = GradientDrawable().apply {
            setColor(Color.parseColor("#33151E2E"))
            cornerRadius = 42f
            setStroke(1, Color.parseColor("#4442B777"))
        }

        topCapsule = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 28, 32, 28)
            background = LayerDrawable(arrayOf(glassOuter, glassInnerHighlight))
            elevation = 24f
            isClickable = true
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val clockIcon = ClockIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(38, 38).apply { marginEnd = 8 }
        }
        tvSpeed = TextView(this).apply {
            text = "0.00s"
            setTextColor(colorEmerald)
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }

        val divider = View(this).apply {
            setBackgroundColor(Color.parseColor("#38FFFFFF"))
            layoutParams = LinearLayout.LayoutParams(2, 42).apply { setMargins(12, 0, 12, 0) }
        }

        val btnStopSpeech = TextView(this).apply {
            text = "⏹ إيقاف"
            textSize = 13f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(24, 10, 24, 10)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E53935"))
                cornerRadius = 30f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 10 }
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                stopAllSpeech()
            }
        }

        btnExpandToggle = TextView(this).apply {
            text = "▾ المزيد"
            setTextColor(colorNeonCyan)
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(24, 10, 24, 10)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2600E5FF"))
                cornerRadius = 30f
                setStroke(1, Color.parseColor("#6600E5FF"))
                }
                            visibility = View.GONE
            setOnClickListener { toggleExpandedExplanation() }

            }

        tvAnswer = TextView(this).apply {
            text = "Eva AI جاهز للفحص"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setLineSpacing(5f, 1.12f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                if (solveMode == 2 && currentExamRawText.isNotBlank()) {
                    openExamSheetViewer(currentExamRawText)
                } else if (fullExplanationText.length > 55 && solveMode == 1) {
                    toggleExpandedExplanation()
                } else {
                    val txt = fullExplanationText.ifBlank { text.toString() }
                    if (txt.isNotBlank() && !txt.contains("جاهز")) {
                        playUiSound(ToneGenerator.TONE_PROP_BEEP)
                        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("Answer", txt))
                        Toast.makeText(this@MainActivity, "تم نسخ النتيجة", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        val questionIcon = QuestionIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(40, 40).apply { marginStart = 10 }
        }

        headerRow.addView(clockIcon)
        headerRow.addView(tvSpeed)
        headerRow.addView(divider)
        headerRow.addView(btnExpandToggle)
        headerRow.addView(tvAnswer)
        headerRow.addView(questionIcon)
        topCapsule.addView(headerRow)

        // صندوق الشرح المفصل
        expandedExplanationBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, 16, 0, 4)
        }
        val expCardInner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 18, 22, 18)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A0E1522"))
                cornerRadius = 28f
                setStroke(1, Color.parseColor("#44489A9B"))
            }
        }
        val expScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 420)
        }
        tvExpandedText = TextView(this).apply {
            setTextColor(Color.parseColor("#E6F4F1"))
            textSize = 15.5f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            gravity = Gravity.END
            setLineSpacing(9f, 1.22f)
            setOnClickListener {
                playUiSound(ToneGenerator.TONE_PROP_BEEP)
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Explanation", text.toString()))
                Toast.makeText(this@MainActivity, "تم نسخ الشرح بالكامل", Toast.LENGTH_SHORT).show()
            }
        }
        expScroll.addView(tvExpandedText)
        expCardInner.addView(expScroll)
        expandedExplanationBox.addView(expCardInner)
        topCapsule.addView(expandedExplanationBox)

        // درج السجل المتمدد
        historyDrawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, 16, 0, 4)
        }
        val hLine = View(this).apply {
            setBackgroundColor(Color.parseColor("#26FFFFFF"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 2).apply {
                bottomMargin = 14
            }
        }
        historyDrawer.addView(hLine)

        val historyScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 580)
        }
        historyListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        historyScroll.addView(historyListContainer)
        historyDrawer.addView(historyScroll)

        topCapsule.addView(historyDrawer)
        topStack.addView(topCapsule)

        // شريط إعلان الرعاة والشركات المحلية القابل للتحكم عن بُعد
        sponsorBannerBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(22, 12, 22, 12)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC121A28"))
                cornerRadius = 26f
                setStroke(1, colorGoldVip)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 12 }
            setOnClickListener {
                if (sponsorBannerLink.isNotBlank()) openExternalUrl(sponsorBannerLink)
            }
        }
        val adBadge = TextView(this).apply {
            text = "إعلان"
            setTextColor(Color.BLACK)
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(12, 4, 12, 4)
            background = GradientDrawable().apply {
                setColor(colorGoldVip)
                cornerRadius = 12f
            }
        }
        tvSponsorText = TextView(this).apply {
            text = ""
            setTextColor(Color.WHITE)
            textSize = 12.5f
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 12
            }
        }
        sponsorBannerBox.addView(adBadge)
        sponsorBannerBox.addView(tvSponsorText)
        topStack.addView(sponsorBannerBox)

        rootLayout.addView(topStack)
        // حاوية التحكم السفلية
        val bottomDock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply { bottomMargin = 22 }
        }

        // 1. عجلة الزوم التفاعلية (1.0x -> 5.0x)
        zoomWheelView = ZoomWheelView(this).apply {
            layoutParams = LinearLayout.LayoutParams(540, 74).apply { bottomMargin = 14 }
            onZoomChanged = { zoomVal ->
                cameraControl?.cameraControl?.setZoomRatio(zoomVal)
            }
        }
                btnFloatingStopSpeech = TextView(this).apply {
            text = "✕"
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            visibility = View.GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E53935"))
                setStroke(2, Color.parseColor("#66FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(96, 96).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = 14
            }
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                stopAllSpeech()
            }
        }
        bottomDock.addView(btnFloatingStopSpeech)

        bottomDock.addView(zoomWheelView)

        // 2. مبدّل الأوضاع الانسيابي (مباشر | شرح | أتمتة)
        modeSwitcherView = LiquidModeSwitcherView(this).apply {
            layoutParams = LinearLayout.LayoutParams(520, 76).apply { bottomMargin = 18 }
            onModeSelected = { newMode ->
                solveMode = newMode
                stablePaperFrames = 0
                if (isAnswerExpanded) toggleExpandedExplanation()
                btnExpandToggle.visibility = View.GONE
                when (newMode) {
                    0 -> {
                        scanBoxView.setAutomationPreset(false)
                        tvAnswer.text = "وضع الإجابة المباشرة السريعة"
                    }
                    1 -> {
                        scanBoxView.setAutomationPreset(false)
                        tvAnswer.text = "وضع الشرح الشامل (دواء، منتج، جهاز، مسألة)"
                    }
                    2 -> {
                        scanBoxView.setAutomationPreset(true)
                        tvAnswer.text = "وجّه الكاميرا نحو ورقة الأتمتة"
                    }
                }
            }
        }
        bottomDock.addView(modeSwitcherView)

        // 3. الأزرار الدائرية الرئيسية (الرادار - اللوجو - الاستديو)
        val mainButtonsRow = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                235
            )
        }

        btnRadarCircle = RadarButtonView(this).apply {
            layoutParams = FrameLayout.LayoutParams(134, 134, Gravity.CENTER_VERTICAL or Gravity.START).apply {
                marginStart = 88
            }
        }

        btnScanLogo = LogoShutterButtonView(this).apply {
            layoutParams = FrameLayout.LayoutParams(225, 225, Gravity.CENTER)
        }

        btnGalleryCircle = GalleryButtonView(this).apply {
            layoutParams = FrameLayout.LayoutParams(134, 134, Gravity.CENTER_VERTICAL or Gravity.END).apply {
                marginEnd = 88
            }
        }

        mainButtonsRow.addView(btnRadarCircle)
        mainButtonsRow.addView(btnScanLogo)
        mainButtonsRow.addView(btnGalleryCircle)
        bottomDock.addView(mainButtonsRow)
        rootLayout.addView(bottomDock)
        // نافذة عرض ورقة الأتمتة الكاملة المحلولة (Exam Sheet Viewer)
        examSheetOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#E606090F"))
            visibility = View.GONE
            alpha = 0f
            elevation = 35f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener { closeOverlaySmoothly(examSheetOverlay, examSheetCard) }
        }

        examSheetCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 28)
            isClickable = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#F5141C2B"), Color.parseColor("#F80A0E17"))
            ).apply {
                cornerRadius = 46f
                setStroke(2, Color.parseColor("#5542B777"))
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ).apply { setMargins(24, 62, 24, 62) }
        }

        val sheetHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 16)
        }
        val btnCloseSheet = CloseIconButtonView(this).apply {
            layoutParams = LinearLayout.LayoutParams(66, 66)
            setOnClickListener {
                playUiSound(ToneGenerator.TONE_PROP_ACK)
                animateSpringPress(this)
                closeOverlaySmoothly(examSheetOverlay, examSheetCard)
            }
        }
        val btnReadSheet = MiniSpeakerIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(66, 66).apply { marginStart = 12 }
            setOnClickListener {
                playUiSound(ToneGenerator.TONE_PROP_ACK)
                animateSpringPress(this)
                if (lastSpokenText.isNotBlank()) {
                    speakSmartText(lastSpokenText, isExplainMode = true)
                }
            }
        }
        val sheetTitle = TextView(this).apply {
            text = "ورقة الأتمتة المحلولة"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        sheetHeader.addView(btnCloseSheet)
        sheetHeader.addView(btnReadSheet)
        sheetHeader.addView(sheetTitle)
        examSheetCard.addView(sheetHeader)

        // شريط تصدير الورقة كملف PDF أو صورة في الاستديو
        val exportBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }

        val btnSavePdf = createActionPillButton("حفظ كملف PDF", colorRoyalBlue) {
            if (currentExamRawText.isNotBlank()) exportExamSheetAsPdf(currentExamRawText)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 10
            }
        }

        val btnSaveImg = createActionPillButton("حفظ كصورة", colorEmerald) {
            if (currentExamRawText.isNotBlank()) exportExamSheetAsImage(currentExamRawText)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 10
            }
        }

        exportBar.addView(btnSavePdf)
        exportBar.addView(btnSaveImg)
        examSheetCard.addView(exportBar)

        val sheetScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        examSheetContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        sheetScroll.addView(examSheetContainer)
        examSheetCard.addView(sheetScroll)
        examSheetOverlay.addView(examSheetCard)
        rootLayout.addView(examSheetOverlay)

        // نافذة الإعدادات والحساب الزجاجية الاحترافية (Settings Overlay)
        settingsOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#E606090F"))
            visibility = View.GONE
            alpha = 0f
            elevation = 40f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener { closeOverlaySmoothly(settingsOverlay, settingsCard) }
        }

        settingsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 28)
            isClickable = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#F5141C2B"), Color.parseColor("#F80A0E17"))
            ).apply {
                cornerRadius = 46f
                setStroke(2, Color.parseColor("#55489A9B"))
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ).apply { setMargins(26, 70, 26, 70) }
        }

        val settingsHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 20)
        }
        val btnCloseSettings = CloseIconButtonView(this).apply {
            layoutParams = LinearLayout.LayoutParams(66, 66)
            setOnClickListener {
                playUiSound(ToneGenerator.TONE_PROP_ACK)
                animateSpringPress(this)
                closeOverlaySmoothly(settingsOverlay, settingsCard)
            }
        }
        val settingsTitle = TextView(this).apply {
            text = "الإعدادات والحساب"
            setTextColor(Color.WHITE)
            textSize = 19f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        settingsHeader.addView(btnCloseSettings)
        settingsHeader.addView(settingsTitle)
        settingsCard.addView(settingsHeader)

        val settingsScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        settingsContentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        settingsScroll.addView(settingsContentContainer)
        settingsCard.addView(settingsScroll)
        settingsOverlay.addView(settingsCard)
        rootLayout.addView(settingsOverlay)
        // نافذة الترقية وتفعيل كود VIP (Paywall Overlay)
        paywallOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#EC06090F"))
            visibility = View.GONE
            alpha = 0f
            elevation = 50f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener { closeOverlaySmoothly(paywallOverlay, paywallCard) }
        }

        paywallCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(32, 34, 32, 34)
            isClickable = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#F8172236"), Color.parseColor("#FA0B101B"))
            ).apply {
                cornerRadius = 46f
                setStroke(2, colorGoldVip)
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply { setMargins(32, 0, 32, 0) }
        }

        val crownView = CrownIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(90, 90).apply { bottomMargin = 14 }
        }
        paywallCard.addView(crownView)

        paywallCard.addView(TextView(this).apply {
            text = "انتهت المحاولات المجانية اليومية"
            setTextColor(Color.WHITE)
            textSize = 18.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 8)
        })

        tvPaywallOffer = TextView(this).apply {
            text = "$currentOfferTitle • $currentOfferPrice"
            setTextColor(colorGoldVip)
            textSize = 15.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 18)
        }
        paywallCard.addView(tvPaywallOffer)

        // بطاقة رقم الجهاز الفريد لنسخه وإرساله لبوت المبيعات
        val deviceBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(22, 16, 22, 16)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A0E1522"))
                cornerRadius = 24f
                setStroke(1, colorNeonCyan)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 16 }
            setOnClickListener {
                val devId = getDeviceUniqueId()
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("DeviceID", devId))
                Toast.makeText(this@MainActivity, "تم نسخ كود الجهاز: $devId", Toast.LENGTH_SHORT).show()
            }
        }
        val copyTag = TextView(this).apply {
            text = "نسخ"
            setTextColor(Color.BLACK)
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setPadding(18, 8, 18, 8)
            background = GradientDrawable().apply {
                setColor(colorNeonCyan)
                cornerRadius = 16f
            }
        }
        tvDeviceCodeDisplay = TextView(this).apply {
            text = "كود جهازك: ${getDeviceUniqueId()}"
            setTextColor(Color.WHITE)
            textSize = 14.5f
            typeface = Typeface.create("monospace", Typeface.BOLD)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        deviceBox.addView(copyTag)
        deviceBox.addView(tvDeviceCodeDisplay)
        paywallCard.addView(deviceBox)

        // زر طلب الكود عبر بوت تلغرام مباشرة
        val btnBuyTelegram = createActionPillButton("شراء كود التفعيل عبر تلغرام", colorRoyalBlue) {
            val devId = getDeviceUniqueId()
            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("DeviceID", devId))
            Toast.makeText(this, "تم نسخ كود جهازك، أرسله لبوت المبيعات", Toast.LENGTH_LONG).show()
            openExternalUrl(telegramSalesUrl)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 18 }
        }
        paywallCard.addView(btnBuyTelegram)

        // خانة إدخال كود التفعيل
        etActivationCode = EditText(this).apply {
            hint = "أدخل كود التفعيل هنا..."
            setHintTextColor(Color.parseColor("#88A0B4C8"))
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            setPadding(24, 20, 24, 20)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#221C273B"))
                cornerRadius = 24f
                setStroke(1, Color.parseColor("#55FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14 }
        }
        paywallCard.addView(etActivationCode)

        val btnActivateNow = createActionPillButton("تفعيل الاشتراك الآن", colorEmerald) {
            val entered = etActivationCode.text.toString().trim().uppercase(Locale.US)
            if (verifyAndActivateVipCode(entered)) {
                playUiSound(ToneGenerator.TONE_PROP_BEEP2)
                Toast.makeText(this, "تم تفعيل اشتراك Eva AI VIP لمدة 3 شهور بنجاح!", Toast.LENGTH_LONG).show()
                closeOverlaySmoothly(paywallOverlay, paywallCard)
            } else {
                playUiSound(ToneGenerator.TONE_PROP_NACK)
                Toast.makeText(this, "كود التفعيل غير صحيح أو منتهي الصلاحية", Toast.LENGTH_SHORT).show()
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14 }
        }
        paywallCard.addView(btnActivateNow)

        val btnClosePaywall = TextView(this).apply {
            text = "إغلاق"
            setTextColor(Color.parseColor("#90A4AE"))
            textSize = 13.5f
            setPadding(24, 10, 24, 10)
            setOnClickListener { closeOverlaySmoothly(paywallOverlay, paywallCard) }
        }
        paywallCard.addView(btnClosePaywall)

        paywallOverlay.addView(paywallCard)
        rootLayout.addView(paywallOverlay)

        // شاشة البداية السينمائية السوداء باسم Eva AI
        splashOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#04060A"))
            elevation = 60f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val splashCenterBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        splashLogoView = PureSvgLogoView(this).apply {
            layoutParams = LinearLayout.LayoutParams(420, 420)
        }
        splashCenterBox.addView(splashLogoView)


        splashOverlay.addView(splashCenterBox)

        val splashBottomSignature = TextView(this).apply {
            text = "Designed & Developed by Wessam Hawa"
            setTextColor(Color.parseColor("#88A8C4D8"))
            textSize = 12f
            typeface = Typeface.create("sans-serif-light", Typeface.ITALIC)
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply { bottomMargin = 64 }
        }
        splashOverlay.addView(splashBottomSignature)
        rootLayout.addView(splashOverlay)

        setContentView(rootLayout)
    }
    private fun createActionPillButton(title: String, bgColor: Int, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 14.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(24, 18, 24, 18)
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 26f
            }
            setOnClickListener {
                playUiSound(ToneGenerator.TONE_PROP_ACK)
                animateSpringPress(this)
                onClick()
            }
        }
    }

    private fun openExternalUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "تعذر فتح الرابط: $url", Toast.LENGTH_SHORT).show()
        }
    }

    // --- منظومة الاشتراكات، المحاولات اليومية، وأكواد الـ 3 شهور ---

    private fun getDeviceUniqueId(): String {
        val rawId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "EVA_DEFAULT"
        val digest = MessageDigest.getInstance("SHA-256").digest(("EVA_DEV_$rawId").toByteArray())
        val hex = digest.joinToString("") { "%02X".format(it) }
        return "EVA-" + hex.substring(0, 6)
    }

    private fun isVipActive(): Boolean {
        val prefs = getSharedPreferences("EvaAIPrefs", Context.MODE_PRIVATE)
        val expiryMillis = prefs.getLong("vip_expiry_millis", 0L)
        return System.currentTimeMillis() < expiryMillis
    }

    private fun getRemainingVipDays(): Int {
        val prefs = getSharedPreferences("EvaAIPrefs", Context.MODE_PRIVATE)
        val expiryMillis = prefs.getLong("vip_expiry_millis", 0L)
        val diff = expiryMillis - System.currentTimeMillis()
        return if (diff <= 0L) 0 else (diff / (1000L * 60L * 60L * 24L)).toInt() + 1
    }

    private fun getRemainingDailyScans(): Int {
        if (isVipActive()) return 999
        val prefs = getSharedPreferences("EvaAIPrefs", Context.MODE_PRIVATE)
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val savedDate = prefs.getString("usage_date", "")
        val usedCount = if (savedDate == todayStr) prefs.getInt("usage_count", 0) else 0
        return (dailyFreeLimit - usedCount).coerceAtLeast(0)
    }

    private fun canPerformScan(): Boolean {
        return isVipActive() || getRemainingDailyScans() > 0
    }

    private fun incrementDailyUsage() {
        if (isVipActive()) return
        val prefs = getSharedPreferences("EvaAIPrefs", Context.MODE_PRIVATE)
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val savedDate = prefs.getString("usage_date", "")
        val currentUsed = if (savedDate == todayStr) prefs.getInt("usage_count", 0) else 0
        prefs.edit()
            .putString("usage_date", todayStr)
            .putInt("usage_count", currentUsed + 1)
            .apply()
    }

    private fun verifyAndActivateVipCode(inputCode: String): Boolean {
        val devId = getDeviceUniqueId()
        // خوارزمية التحقق من كود الـ 3 شهور المرتبط برقم الجهاز
        val validSignature = computeVipSignature(devId, "90D")
        if (inputCode == validSignature) {
            val prefs = getSharedPreferences("EvaAIPrefs", Context.MODE_PRIVATE)
            val ninetyDaysMillis = 90L * 24L * 60L * 60L * 1000L
            prefs.edit()
                .putLong("vip_expiry_millis", System.currentTimeMillis() + ninetyDaysMillis)
                .putString("activated_code", inputCode)
                .apply()
            return true
        }
        return false
    }

    private fun computeVipSignature(deviceId: String, planTag: String): String {
        val secretSalt = "WESAM_EVA_AI_2026_PRO_SECRET"
        val raw = "$deviceId|$planTag|$secretSalt"
        val hash = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val hex = hash.joinToString("") { "%02X".format(it) }
        return "PRO-" + hex.substring(0, 4) + "-" + hex.substring(4, 8)
    }

    private fun showPaywallOverlay() {
        isRadarRunning = false
        btnRadarCircle.setActive(false)
        scanBoxView.setRadarActive(false)
        stopRadarPulse()

        tvPaywallOffer.text = "$currentOfferTitle • $currentOfferPrice"
        tvDeviceCodeDisplay.text = "كود جهازك: ${getDeviceUniqueId()}"
        openOverlaySmoothly(paywallOverlay, paywallCard)
    }
    private fun openSettingsOverlay() {
        settingsContentContainer.removeAllViews()
        val prefs = getSharedPreferences("EvaAIPrefs", Context.MODE_PRIVATE)
        val vip = isVipActive()

        // 1. بطاقة حالة الحساب والاشتراك
        val accountCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 22, 24, 22)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (vip) intArrayOf(Color.parseColor("#38FFD54F"), Color.parseColor("#221C273B"))
                else intArrayOf(Color.parseColor("#331C273B"), Color.parseColor("#44101B29"))
            ).apply {
                cornerRadius = 32f
                setStroke(2, if (vip) colorGoldVip else colorNeonCyan)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 20 }
        }

        val statusHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val statusCrown = CrownIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(52, 52)
        }
        val statusTitle = TextView(this).apply {
            text = if (vip) "اشتراك Eva AI VIP مفعل (${getRemainingVipDays()} يوم متبقي)" else "الباقة المجانية (${getRemainingDailyScans()} / $dailyFreeLimit محاولات اليوم)"
            setTextColor(if (vip) colorGoldVip else Color.WHITE)
            textSize = 15.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 12
            }
        }
        statusHeader.addView(statusCrown)
        statusHeader.addView(statusTitle)
        accountCard.addView(statusHeader)

        val devIdStr = getDeviceUniqueId()
        accountCard.addView(TextView(this).apply {
            text = "كود الجهاز الفريد: $devIdStr (اضغط للنسخ)"
            setTextColor(colorNeonCyan)
            textSize = 13.5f
            typeface = Typeface.create("monospace", Typeface.BOLD)
            gravity = Gravity.END
            setPadding(0, 12, 0, 16)
            setOnClickListener {
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("DeviceID", devIdStr))
                Toast.makeText(this@MainActivity, "تم نسخ كود الجهاز", Toast.LENGTH_SHORT).show()
            }
        })

        if (!vip) {
            val upgradeBtn = createActionPillButton("تفعيل VIP ($currentOfferTitle - $currentOfferPrice)", colorEmerald) {
                closeOverlaySmoothly(settingsOverlay, settingsCard)
                mainHandler.postDelayed({ showPaywallOverlay() }, 240)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            accountCard.addView(upgradeBtn)
        }
        settingsContentContainer.addView(accountCard)

        // 2. بطاقة إعدادات الصوت والأداء
        val voiceCard = createSettingsSectionCard("التحكم بالصوت والتفاعل")
        voiceCard.addView(createToggleRow("القراءة بالصوت البشري في وضع الشرح", isHumanVoiceInExplain) { enabled ->
            isHumanVoiceInExplain = enabled
            prefs.edit().putBoolean("human_voice_explain", enabled).apply()
        })
        voiceCard.addView(createToggleRow("المؤثرات الصوتية عند النقر", isSoundEffectsEnabled) { enabled ->
            isSoundEffectsEnabled = enabled
            prefs.edit().putBoolean("sound_effects", enabled).apply()
        })
        settingsContentContainer.addView(voiceCard)

        // 3. بطاقة دليل الاستخدام السريع
        val guideCard = createSettingsSectionCard("دليل استخدام Eva AI")
        guideCard.addView(createGuideItem("مباشر:", "للحل الفوري السريع للأسئلة والمسائل بأقل كلمات."))
        guideCard.addView(createGuideItem("شرح:", "محلل ذكي شامل يشرح المسائل خطوة بخطوة، ويتعرف على الأدوية، منتجات العناية، الأعشاب، والأجهزة بصوت بشري."))
        guideCard.addView(createGuideItem("أتمتة:", "لتصوير ورقة امتحانية كاملة وحل جميع أسئلتها مع إمكانية حفظها كملف PDF أو صورة."))
        settingsContentContainer.addView(guideCard)

        // 4. بطاقة التواصل والقناة الرسمية
        val supportCard = createSettingsSectionCard("القناة الرسمية والدعم الفني")
        val btnOpenChannel = createActionPillButton("انضم لقناة Eva AI على تلغرام", colorRoyalBlue) {
            openExternalUrl(telegramChannelUrl)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 }
        }
        val btnOpenSupport = createActionPillButton("تواصل مع المبيعات والدعم الفني", colorTeal) {
            openExternalUrl(telegramSalesUrl)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        supportCard.addView(btnOpenChannel)
        supportCard.addView(btnOpenSupport)

        supportCard.addView(TextView(this).apply {
            text = "Eva AI v2.0 • Developed by Wessam Hawa"
            setTextColor(Color.parseColor("#88A8C4D8"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 4)
        })
        settingsContentContainer.addView(supportCard)

        openOverlaySmoothly(settingsOverlay, settingsCard)
    }

    private fun createSettingsSectionCard(sectionTitle: String): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 20)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#24151E2E"))
                cornerRadius = 30f
                setStroke(1, Color.parseColor("#38FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 18 }

            addView(TextView(this@MainActivity).apply {
                text = sectionTitle
                setTextColor(colorTeal)
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                gravity = Gravity.END
                setPadding(0, 0, 0, 14)
            })
        }
    }

    private fun createToggleRow(label: String, initialState: Boolean, onToggle: (Boolean) -> Unit): LinearLayout {
        var state = initialState
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 10, 0, 10)

            val pill = TextView(this@MainActivity).apply {
                text = if (state) "مفعل" else "متوقف"
                setTextColor(Color.WHITE)
                textSize = 12f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(20, 8, 20, 8)
                background = GradientDrawable().apply {
                    setColor(if (state) colorEmerald else Color.parseColor("#44546E7A"))
                    cornerRadius = 20f
                }
            }

            val tvLbl = TextView(this@MainActivity).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 14.5f
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = 12
                }
            }

            setOnClickListener {
                state = !state
                playUiSound(ToneGenerator.TONE_PROP_ACK)
                pill.text = if (state) "مفعل" else "متوقف"
                pill.background = GradientDrawable().apply {
                    setColor(if (state) colorEmerald else Color.parseColor("#44546E7A"))
                    cornerRadius = 20f
                }
                onToggle(state)
            }

            addView(pill)
            addView(tvLbl)
        }
    }

    private fun createGuideItem(modeTitle: String, modeDesc: String): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 8, 0, 12)
            addView(TextView(this@MainActivity).apply {
                text = modeTitle
                setTextColor(colorNeonCyan)
                textSize = 14.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                gravity = Gravity.END
            })
            addView(TextView(this@MainActivity).apply {
                text = modeDesc
                setTextColor(Color.parseColor("#DCE8E5"))
                textSize = 13.5f
                gravity = Gravity.END
                setLineSpacing(5f, 1.15f)
            })
        }
    }

    private fun openOverlaySmoothly(overlay: FrameLayout, card: LinearLayout) {
        overlay.alpha = 0f
        card.scaleX = 0.92f
        card.scaleY = 0.92f
        card.translationY = 45f
        overlay.visibility = View.VISIBLE

        overlay.animate().alpha(1f).setDuration(250).start()
        card.animate()
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(290)
            .setInterpolator(OvershootInterpolator(1.08f))
            .start()
    }

    private fun closeOverlaySmoothly(overlay: FrameLayout, card: LinearLayout) {
        tts?.stop()
        card.animate()
            .scaleX(0.92f)
            .scaleY(0.92f)
            .translationY(40f)
            .setDuration(210)
            .start()
        overlay.animate()
            .alpha(0f)
            .setDuration(210)
            .withEndAction {
                overlay.visibility = View.GONE
                card.scaleX = 1f
                card.scaleY = 1f
                card.translationY = 0f
            }
            .start()
    }

    private fun toggleExpandedExplanation() {
        val transition = AutoTransition().apply {
            duration = 260
            interpolator = DecelerateInterpolator()
        }
        TransitionManager.beginDelayedTransition(topCapsule, transition)
        isAnswerExpanded = !isAnswerExpanded
        if (isAnswerExpanded) {
            expandedExplanationBox.visibility = View.VISIBLE
            tvAnswer.visibility = View.GONE
            btnExpandToggle.text = "▴ طيّ"
        } else {
            expandedExplanationBox.visibility = View.GONE
            tvAnswer.visibility = View.VISIBLE
            btnExpandToggle.text = "▾ المزيد"
        }
    }

    private fun playCinematicSplash() {
        splashLogoView.background = null
        splashLogoView.alpha = 0f
        splashLogoView.scaleX = 0.65f
        splashLogoView.scaleY = 0.65f

        splashLogoView.animate()
            .alpha(1f)
            .scaleX(1.08f)
            .scaleY(1.08f)
            .setDuration(600)
            .setInterpolator(OvershootInterpolator(1.4f))
            .withEndAction {
                // حركة نبض وتوهج AI مستمرة خلال لحظة الفتح
                splashLogoView.animate()
                    .scaleX(0.96f)
                    .scaleY(0.96f)
                    .alpha(0.75f)
                    .setDuration(420)
                    .withEndAction {
                        splashLogoView.animate()
                            .scaleX(1.05f)
                            .scaleY(1.05f)
                            .alpha(1f)
                            .setDuration(420)
                            .start()
                    }.start()
            }.start()

        mainHandler.postDelayed({
            splashOverlay.animate()
                .alpha(0f)
                .setDuration(450)
                .withEndAction { splashOverlay.visibility = View.GONE }
                .start()
        }, 1650)
    }

                        .alpha(0f)
                        .setDuration(450)
                        .withEndAction { splashOverlay.visibility = View.GONE }
                        .start()
                }, 650)
            }
            .start()
    }

    private fun startRadarPulse() {
        radarPulseAnimator?.cancel()
        val scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.13f, 1f)
        val scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.13f, 1f)
        radarPulseAnimator = ObjectAnimator.ofPropertyValuesHolder(btnRadarCircle, scaleX, scaleY).apply {
            duration = 800
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun stopRadarPulse() {
        radarPulseAnimator?.cancel()
        btnRadarCircle.scaleX = 1f
        btnRadarCircle.scaleY = 1f
    }

    private fun animateSpringPress(target: View) {
        target.animate().scaleX(0.86f).scaleY(0.86f).setDuration(80).withEndAction {
            target.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(180)
                .setInterpolator(OvershootInterpolator(1.8f))
                .start()
        }.start()
    }
    private fun loadGalleryImageForCropping(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri)
            val bmp = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()
            if (bmp == null) {
                Toast.makeText(this, "تعذر قراءة الصورة", Toast.LENGTH_SHORT).show()
                return
            }

            if (isRadarRunning) {
                isRadarRunning = false
                btnRadarCircle.setActive(false)
                scanBoxView.setRadarActive(false)
                stopRadarPulse()
            }

            activeGalleryBitmap = bmp
            galleryImageView.setImageBitmap(bmp)
            galleryImageView.visibility = View.VISIBLE
            // إخفاء عجلة الزوم تلقائياً عند فتح صورة من الاستديو لمنع أي تداخل بصري
            zoomWheelView.visibility = View.GONE
            btnCloseGallery.visibility = View.VISIBLE
            scanBoxView.setBoxStateColor(colorNeonCyan)
            tvAnswer.text = "حدّد المطلوب واضغط اللوجو"
        } catch (e: Exception) {
            Toast.makeText(this, "خطأ في تحميل الصورة", Toast.LENGTH_SHORT).show()
        }
    }

    private fun closeGalleryPreview() {
        activeGalleryBitmap = null
        galleryImageView.setImageBitmap(null)
        galleryImageView.visibility = View.GONE
        btnCloseGallery.visibility = View.GONE
        // إعادة إظهار عجلة الزوم عند العودة للكاميرا المباشرة
        zoomWheelView.visibility = View.VISIBLE
        scanBoxView.setBoxStateColor(if (solveMode == 2) colorNeonCyan else colorEmerald)
        tvAnswer.text = "Eva AI جاهز للفحص"
    }

    private fun startRadarLoop() {
        if (!isRadarRunning) return
        if (!canPerformScan()) {
            showPaywallOverlay()
            return
        }
        if (!isProcessingRequest && activeGalleryBitmap == null) {
            captureAndAnalyze(forceSend = false)
        }
        mainHandler.postDelayed({ startRadarLoop() }, 250)
    }

    private fun captureAndAnalyze(forceSend: Boolean) {
        val galleryBmp = activeGalleryBitmap
        if (galleryBmp != null) {
            val cropped = cropFromDisplayedGalleryImage(galleryBmp)
            val label = when (solveMode) {
                2 -> "ورقة أتمتة (استديو)"
                1 -> "شرح مفصل (استديو)"
                else -> "استديو"
            }
            sendToGeminiFast(cropped, "GAL_" + System.currentTimeMillis(), sourceLabel = label)
            return
        }

        val fullBitmap = viewFinder.bitmap ?: return
        val rotatedFull = rotateBitmapIfLandscape(fullBitmap)

        // في وضع الأتمتة (2): كشف حواف الورقة تلقائياً ورسم الإطار حولها
        if (solveMode == 2) {
            val detectedPaper = detectDocumentBounds(rotatedFull)
            if (detectedPaper != null) {
                scanBoxView.updateAutoDetectedPaperRect(detectedPaper)
                val paperCrop = cropNormalizedArea(rotatedFull, detectedPaper, targetW = 1400)
                val currentSig = computeImageSignature(paperCrop)

                if (!forceSend) {
                    if (isSameFrame(currentSig, lastFrameSignature)) {
                        stablePaperFrames++
                        if (stablePaperFrames >= 4 && !isSameFrame(currentSig, lastSolvedSignature)) {
                            stablePaperFrames = 0
                            playUiSound(ToneGenerator.TONE_CDMA_PIP)
                            sendToGeminiFast(paperCrop, currentSig, sourceLabel = "ورقة أتمتة")
                        }
                    } else {
                        stablePaperFrames = 0
                        lastFrameSignature = currentSig
                    }
                } else {
                    sendToGeminiFast(paperCrop, currentSig, sourceLabel = "ورقة أتمتة")
                }
                return
            } else {
                scanBoxView.updateAutoDetectedPaperRect(null)
                if (!forceSend) return
            }
        }

        val cropped = cropScanBoxArea(rotatedFull)
        val currentSig = computeImageSignature(cropped)

        if (!forceSend) {
            if (isSameFrame(currentSig, lastFrameSignature)) return
            lastFrameSignature = currentSig
            if (isSameFrame(currentSig, lastSolvedSignature)) return
        }

        // في وضع الشرح الشامل (1) عند الضغط اليدوي: يرسل مباشرة للتعرف على الأدوية، الأعشاب، الأجهزة، أو المسائل
        if (solveMode == 1 && forceSend) {
            sendToGeminiFast(cropped, currentSig, sourceLabel = "شرح وتحليل ذكي")
            return
        }

        val inputImage = InputImage.fromBitmap(cropped, 0)
        textRecognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                val detected = visionText.text.trim()
                val hasQuestionMark = detected.contains("؟") || detected.contains("?")
                val hasContent = detected.length >= 3

                if (forceSend || hasQuestionMark || hasContent) {
                    val label = when (solveMode) {
                        2 -> "ورقة أتمتة"
                        1 -> "شرح وتحليل ذكي"
                        else -> "كاميرا"
                    }
                    sendToGeminiFast(cropped, currentSig, sourceLabel = label)
                }
            }
            .addOnFailureListener {
                if (forceSend) {
                    val label = when (solveMode) {
                        2 -> "ورقة أتمتة"
                        1 -> "شرح وتحليل ذكي"
                        else -> "كاميرا"
                    }
                    sendToGeminiFast(cropped, currentSig, sourceLabel = label)
                }
            }
    }

    private fun detectDocumentBounds(bmp: Bitmap): RectF? {
        val w = 96
        val h = 128
        val small = Bitmap.createScaledBitmap(bmp, w, h, false)
        var minX = w
        var maxX = 0
        var minY = h
        var maxY = 0
        var brightPixels = 0

        for (y in 8 until h - 8) {
            for (x in 6 until w - 6) {
                val p = small.getPixel(x, y)
                val lum = (Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11) / 100
                if (lum > 145) {
                    brightPixels++
                    minX = min(minX, x)
                    maxX = max(maxX, x)
                    minY = min(minY, y)
                    maxY = max(maxY, y)
                }
            }
        }

        val areaRatio = brightPixels.toFloat() / (w * h)
        if (areaRatio < 0.18f || areaRatio > 0.92f) return null
        if ((maxX - minX) < w * 0.35f || (maxY - minY) < h * 0.25f) return null

        return RectF(
            (minX.toFloat() / w).coerceIn(0.03f, 0.90f),
            (minY.toFloat() / h).coerceIn(0.14f, 0.85f),
            (maxX.toFloat() / w).coerceIn(0.10f, 0.97f),
            (maxY.toFloat() / h).coerceIn(0.20f, 0.74f)
        )
    }

    private fun rotateBitmapIfLandscape(bmp: Bitmap): Bitmap {
        if (deviceRotationDegrees == 0) return bmp
        val matrix = Matrix().apply { postRotate(deviceRotationDegrees.toFloat()) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
    }

    private fun cropNormalizedArea(source: Bitmap, rect: RectF, targetW: Int): Bitmap {
        val left = (source.width * rect.left).toInt().coerceIn(0, source.width - 50)
        val top = (source.height * rect.top).toInt().coerceIn(0, source.height - 50)
        val safeW = (source.width * rect.width()).toInt().coerceIn(50, source.width - left)
        val safeH = (source.height * rect.height()).toInt().coerceIn(50, source.height - top)

        val cropped = Bitmap.createBitmap(source, left, top, safeW, safeH)
        val targetH = (safeH * (targetW.toFloat() / safeW)).toInt().coerceAtLeast(50)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        return if (solveMode == 1) scaled else applyHighContrast(scaled)
    }
    private fun cropFromDisplayedGalleryImage(bmp: Bitmap): Bitmap {
        val viewW = galleryImageView.width.toFloat().coerceAtLeast(1f)
        val viewH = galleryImageView.height.toFloat().coerceAtLeast(1f)
        val imgRatio = bmp.width.toFloat() / bmp.height.toFloat()
        val viewRatio = viewW / viewH

        var dispW = viewW
        var dispH = viewH
        var offsetX = 0f
        var offsetY = 0f

        if (imgRatio > viewRatio) {
            dispH = viewW / imgRatio
            offsetY = (viewH - dispH) / 2f
        } else {
            dispW = viewH * imgRatio
            offsetX = (viewW - dispW) / 2f
        }

        val boxPx = scanBoxView.getPixelRect()
        val relL = ((boxPx.left - offsetX) / dispW).coerceIn(0f, 0.95f)
        val relT = ((boxPx.top - offsetY) / dispH).coerceIn(0f, 0.95f)
        val relR = ((boxPx.right - offsetX) / dispW).coerceIn(relL + 0.05f, 1f)
        val relB = ((boxPx.bottom - offsetY) / dispH).coerceIn(relT + 0.05f, 1f)

        val left = (bmp.width * relL).toInt().coerceIn(0, bmp.width - 40)
        val top = (bmp.height * relT).toInt().coerceIn(0, bmp.height - 40)
        val safeW = (bmp.width * (relR - relL)).toInt().coerceIn(40, bmp.width - left)
        val safeH = (bmp.height * (relB - relT)).toInt().coerceIn(40, bmp.height - top)

        val cropped = Bitmap.createBitmap(bmp, left, top, safeW, safeH)
        val targetW = if (solveMode == 2) 1400 else 640
        val targetH = (safeH * (targetW.toFloat() / safeW)).toInt().coerceAtLeast(50)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        return if (solveMode == 1) scaled else applyHighContrast(scaled)
    }

    private fun cropScanBoxArea(source: Bitmap): Bitmap {
        val rect = scanBoxView.getNormalizedRect()
        val targetW = when (solveMode) {
            2 -> 1400
            1 -> 640
            else -> 460
        }
        return cropNormalizedArea(source, rect, targetW)
    }

    private fun applyHighContrast(src: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint()
        val cm = ColorMatrix(
            floatArrayOf(
                1.45f, 0f, 0f, 0f, -35f,
                0f, 1.45f, 0f, 0f, -35f,
                0f, 0f, 1.45f, 0f, -35f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val grayMatrix = ColorMatrix().apply { setSaturation(0f) }
        cm.postConcat(grayMatrix)
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return output
    }

    private fun computeImageSignature(bmp: Bitmap): String {
        val tiny = Bitmap.createScaledBitmap(bmp, 16, 16, false)
        val sb = StringBuilder()
        for (y in 0 until 16) {
            for (x in 0 until 16) {
                val pixel = tiny.getPixel(x, y)
                val lum = (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3
                sb.append(if (lum > 128) '1' else '0')
            }
        }
        return sb.toString()
    }

    private fun isSameFrame(sig1: String, sig2: String): Boolean {
        if (sig1.length != 256 || sig2.length != 256) return false
        var diff = 0
        for (i in 0 until 256) {
            if (sig1[i] != sig2[i]) diff++
        }
        return diff <= 18
    }

    private fun sendToGeminiFast(bitmap: Bitmap, signature: String, sourceLabel: String) {
        if (!canPerformScan()) {
            mainHandler.post { showPaywallOverlay() }
            return
        }

        isProcessingRequest = true
        val startTime = System.currentTimeMillis()
        mainHandler.post {
            scanBoxView.setBoxStateColor(colorGoldVip)
            btnScanLogo.setScanning(true)
            when (solveMode) {
                2 -> tvAnswer.text = "جارٍ حل جميع أسئلة الورقة..."
                1 -> tvAnswer.text = "جارٍ التحليل والشرح المفصل..."
            }
        }

        networkExecutor.execute {
            try {
                val stream = ByteArrayOutputStream()
                val quality = when (solveMode) {
                    2 -> 80
                    1 -> 68
                    else -> 48
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, stream)
                } else {
                    @Suppress("DEPRECATION")
                    bitmap.compress(Bitmap.CompressFormat.WEBP, quality, stream)
                }
                val base64Img = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)

                var responseText: String? = null
                var lastError = ""
                val startIdx = (System.nanoTime().toInt() and 0x7FFFFFFF) % apiKeys.size
                for (attempt in apiKeys.indices) {
                    val key = apiKeys[(startIdx + attempt) % apiKeys.size]
                    val result = callGeminiApi(key, base64Img)
                    if (result.startsWith("OK:")) {
                        responseText = result.removePrefix("OK:")
                        break
                    } else {
                        lastError = result
                        currentKeyIndex = (currentKeyIndex + 1) % apiKeys.size
                    }
                }

                val elapsedSec = (System.currentTimeMillis() - startTime) / 1000.0
                if (!responseText.isNullOrBlank()) {
                    val cleanAns = responseText.trim()
                    lastSpokenText = cleanAns
                    incrementDailyUsage()

                    if (!isMuted) {
                        when (solveMode) {
                            0 -> speakSmartText(cleanAns, isExplainMode = false)
                            1 -> speakSmartText(cleanAns, isExplainMode = true)
                        }
                    }

                    saveAnswerToStorage(cleanAns, sourceLabel, elapsedSec, isExamSheet = (solveMode == 2))

                    mainHandler.post {
                        isProcessingRequest = false
                        lastSolvedSignature = signature
                        scanBoxView.setBoxStateColor(if (solveMode == 2) colorNeonCyan else colorEmerald)
                        btnScanLogo.setScanning(false)
                        playUiSound(ToneGenerator.TONE_PROP_BEEP)

                        if (solveMode == 2) {
                            fullExplanationText = ""
                            currentExamRawText = cleanAns
                            btnExpandToggle.visibility = View.GONE
                            val qCount = cleanAns.split("===").count { it.trim().isNotEmpty() }
                            tvAnswer.text = "تم حل الورقة ($qCount أسئلة) • اضغط للعرض"
                            openExamSheetViewer(cleanAns)
                        } else {
                            fullExplanationText = cleanAns
                            tvAnswer.text = cleanAns
                            if (cleanAns.length > 55) {
                                tvExpandedText.text = cleanAns
                                btnExpandToggle.visibility = View.VISIBLE
                                if (solveMode == 1 && !isAnswerExpanded) {
                                    toggleExpandedExplanation()
                                }
                            } else {
                                btnExpandToggle.visibility = View.GONE
                                if (isAnswerExpanded) toggleExpandedExplanation()
                            }
                        }
                        tvSpeed.text = String.format(Locale.US, "%.2fs", elapsedSec)
                        if (isHistoryExpanded) refreshHistoryDrawerItems()
                    }
                } else {
                    mainHandler.post {
                        isProcessingRequest = false
                        scanBoxView.setBoxStateColor(Color.parseColor("#FF5252"))
                        btnScanLogo.setScanning(false)
                        tvAnswer.text = lastError
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isProcessingRequest = false
                    scanBoxView.setBoxStateColor(Color.parseColor("#FF5252"))
                    btnScanLogo.setScanning(false)
                    tvAnswer.text = "خطأ شبكة"
                }
            }
        }
    }
    private fun callGeminiApi(apiKey: String, base64Image: String): String {
        val h2 = "generativelanguage" + ".googleapis.com"
        val path = "/v1beta/models/gemini-3.5-flash-lite:generateContent"

        val promptText = when (solveMode) {
            2 -> "أنت مساعد امتحانات فائق الدقة. اقرأ وحل جميع أسئلة الأتمتة الموجودة في هذه الصورة بالكامل من السؤال الأول وحتى آخر سؤال دون استثناء أو اختصار (حتى لو كانت 10 أو 20 سؤالاً). التزم بنفس ترتيب الورقة تماماً. اكتب كل سؤال وخياراته وتحته سطر يبدأ بكلمة (الجواب الصحيح:) متبوعاً برمز ونص الإجابة الصحيحة، وافصل بين كل سؤال والذي يليه بسطر: ==="
            1 -> "أنتِ مساعدة ذكية سريعة باللهجة السورية العامية الحلوة. ممنوع السلام أو الترحيب أو الخاتمات أو أي كلام زائد نهائياً! " +
                 "اشرحي الشيء الظاهر بالكاميرا بجملة واحدة أو جملتين قصيرتين جداً ومباشرتين فقط (مثلاً: هاد كيبورد لابتوب مضيء للشغل بالليل). " +
                 "وإذا كان سؤالاً دراسياً أعطي الجواب الصح والسبب المختصر في سطرين فقط، وإذا كانت ورقة أجنبية ترجمي فكرتها بجملتين بالعامية السورية بدون رموز أو نجوم."
            else -> "إذا كانت الصورة مسألة رياضية احسبها بدقة وأعطِ الناتج النهائي الصحيح فقط. وإذا كانت سؤالاً عادياً اكتب الإجابة الصحيحة فقط بأقل كلمات ممكنة. إذا لم يوجد سؤال اكتب: لا يوجد سؤال."
        }

        val maxTokens = when (solveMode) {
            2 -> 4500
            1 -> 650
            else -> 45
        }

        return try {
            val url = URL("https://$h2$path")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey)
                setRequestProperty("Connection", "keep-alive")
                connectTimeout = 15000
                readTimeout = if (solveMode == 2) 45000 else 12000
                doOutput = true
            }

            val payload = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", promptText))
                        put(JSONObject().put("inlineData", JSONObject().apply {
                            put("mimeType", "image/webp")
                            put("data", base64Image)
                        }))
                    })
                }))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.0)
                    put("maxOutputTokens", maxTokens)
                })
            }

            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            if (code == 200) {
                val resp = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(resp)
                val ans = json.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                "OK:$ans"
            } else {
                val errStream = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                val msg = try {
                    JSONObject(errStream).getJSONObject("error").getString("message")
                } catch (e: Exception) {
                    "HTTP $code"
                }
                "[$code] $msg"
            }
        } catch (e: Exception) {
            e.javaClass.simpleName
        }
    }
    private fun saveAnswerToStorage(answer: String, source: String, speed: Double, isExamSheet: Boolean = false) {
        if (answer.contains("لا يوجد سؤال")) return
        val prefs = getSharedPreferences("CamRadarHistory", Context.MODE_PRIVATE)
        val existing = prefs.getString("records", "[]") ?: "[]"
        val array = JSONArray(existing)

        val timeStr = SimpleDateFormat("hh:mm a • dd/MM", Locale("ar")).format(Date())
        val item = JSONObject().apply {
            put("answer", answer)
            put("source", source)
            put("time", timeStr)
            put("speed", String.format(Locale.US, "%.2fs", speed))
            put("isExam", isExamSheet)
        }

        val updated = JSONArray()
        updated.put(item)
        for (i in 0 until minOf(array.length(), 49)) {
            updated.put(array.getJSONObject(i))
        }
        prefs.edit().putString("records", updated.toString()).apply()
    }

    private fun exportExamSheetAsPdf(rawSheetText: String) {
        try {
            val pdfDoc = PdfDocument()
            val pageW = 595
            val pageH = 842
            var pageNum = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
            var page = pdfDoc.startPage(pageInfo)
            var canvas = page.canvas

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1B5E20")
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 13f
                textAlign = Paint.Align.RIGHT
            }
            val ansPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0D47A1")
                textSize = 13.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }

            var y = 55f
            canvas.drawText("Eva AI - ورقة الأتمتة المحلولة", pageW - 40f, y, titlePaint)
            y += 35f

            val blocks = rawSheetText.split("===").map { it.trim() }.filter { it.isNotEmpty() }
            for ((idx, block) in blocks.withIndex()) {
                val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
                for (line in lines) {
                    val isAns = line.contains("الجواب الصحيح")
                    val p = if (isAns) ansPaint else textPaint
                    val displayLine = if (line == lines.first()) "${idx + 1}) $line" else line
                    val chunks = displayLine.chunked(68)
                    for (chunk in chunks) {
                        if (y > pageH - 50f) {
                            pdfDoc.finishPage(page)
                            pageNum++
                            pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
                            page = pdfDoc.startPage(pageInfo)
                            canvas = page.canvas
                            y = 50f
                        }
                        canvas.drawText(chunk, pageW - 40f, y, p)
                        y += 22f
                    }
                }
                y += 14f
            }
            pdfDoc.finishPage(page)

            val fileName = "EvaAI_Exam_${System.currentTimeMillis()}.pdf"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/EvaAI")
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    contentResolver.openOutputStream(uri)?.use { pdfDoc.writeTo(it) }
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "EvaAI")
                if (!dir.exists()) dir.mkdirs()
                FileOutputStream(File(dir, fileName)).use { pdfDoc.writeTo(it) }
            }
            pdfDoc.close()
            playUiSound(ToneGenerator.TONE_PROP_BEEP2)
            Toast.makeText(this, "تم حفظ ملف PDF في التنزيلات (Downloads/EvaAI)", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "تعذر حفظ ملف PDF", Toast.LENGTH_SHORT).show()
        }
    }

    private fun exportExamSheetAsImage(rawSheetText: String) {
        try {
            val blocks = rawSheetText.split("===").map { it.trim() }.filter { it.isNotEmpty() }
            val allLines = mutableListOf<Pair<String, Boolean>>()
            for ((idx, block) in blocks.withIndex()) {
                val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
                for (line in lines) {
                    val isAns = line.contains("الجواب الصحيح")
                    val prefixed = if (line == lines.first()) "${idx + 1}) $line" else line
                    for (chunk in prefixed.chunked(56)) {
                        allLines.add(Pair(chunk, isAns))
                    }
                }
                allLines.add(Pair("", false))
            }

            val imgW = 1080
            val imgH = (220 + allLines.size * 44).coerceIn(800, 9000)
            val bmp = Bitmap.createBitmap(imgW, imgH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.parseColor("#0A0E17"))

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorEmerald
                textSize = 36f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val qPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 28f
                textAlign = Paint.Align.RIGHT
            }
            val aPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorNeonCyan
                textSize = 29f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }

            var y = 85f
            canvas.drawText("Eva AI • ورقة الأتمتة المحلولة", imgW - 55f, y, headerPaint)
            y += 65f

            for ((lineTxt, isAns) in allLines) {
                if (lineTxt.isNotEmpty()) {
                    canvas.drawText(lineTxt, imgW - 55f, y, if (isAns) aPaint else qPaint)
                }
                y += 42f
            }

            val fileName = "EvaAI_Sheet_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/EvaAI")
                }
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                contentResolver.openOutputStream(uri)?.use {
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, it)
                }
                playUiSound(ToneGenerator.TONE_PROP_BEEP2)
                Toast.makeText(this, "تم حفظ الصورة في الاستديو (Pictures/EvaAI)", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "تعذر حفظ الصورة", Toast.LENGTH_SHORT).show()
        }
    }
    private fun openExamSheetViewer(rawSheetText: String) {
        currentExamRawText = rawSheetText
        lastSpokenText = rawSheetText.replace("===", " . ")
        examSheetContainer.removeAllViews()
        val blocks = rawSheetText.split("===").map { it.trim() }.filter { it.isNotEmpty() }

        for ((index, block) in blocks.withIndex()) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val ansLineIndex = lines.indexOfFirst { it.contains("الجواب الصحيح") }

            val qCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(28, 22, 28, 22)
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.parseColor("#221C273B"), Color.parseColor("#33121927"))
                ).apply {
                    cornerRadius = 30f
                    setStroke(1, Color.parseColor("#44489A9B"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 20 }
            }

            val qTopRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val btnSpeakQuestion = MiniSpeakerIconView(this).apply {
                layoutParams = LinearLayout.LayoutParams(56, 56)
                setOnClickListener {
                    playUiSound(ToneGenerator.TONE_PROP_ACK)
                    animateSpringPress(this)
                    speakSmartText(block, isExplainMode = true)
                }
            }

            val qNumberLabel = TextView(this).apply {
                text = "السؤال ${index + 1}"
                setTextColor(colorNeonCyan)
                textSize = 13.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            qTopRow.addView(btnSpeakQuestion)
            qTopRow.addView(qNumberLabel)
            qCard.addView(qTopRow)

            val questionBody = if (ansLineIndex > 0) {
                lines.subList(0, ansLineIndex).joinToString("\n")
            } else {
                block
            }

            qCard.addView(TextView(this).apply {
                text = questionBody
                setTextColor(Color.WHITE)
                textSize = 15.5f
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                gravity = Gravity.END
                setLineSpacing(8f, 1.18f)
                setPadding(0, 10, 0, 16)
            })

            if (ansLineIndex >= 0) {
                val correctAnsText = lines.subList(ansLineIndex, lines.size).joinToString(" ")
                val ansRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(20, 14, 20, 14)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#3842B777"))
                        cornerRadius = 22f
                        setStroke(2, colorEmerald)
                    }
                    setOnClickListener {
                        playUiSound(ToneGenerator.TONE_PROP_BEEP)
                        animateSpringPress(this)
                        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("Ans", correctAnsText))
                        Toast.makeText(this@MainActivity, "تم نسخ الجواب", Toast.LENGTH_SHORT).show()
                    }
                }

                val ansTextView = TextView(this).apply {
                    text = correctAnsText
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val checkIcon = CheckBadgeIconView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(42, 42).apply { marginStart = 12 }
                }

                ansRow.addView(ansTextView)
                ansRow.addView(checkIcon)
                qCard.addView(ansRow)
            }

            examSheetContainer.addView(qCard)
        }

        openOverlaySmoothly(examSheetOverlay, examSheetCard)
    }

    private fun toggleHistoryDrawer() {
        if (isHistoryExpanded) {
            closeHistorySmoothly()
        } else {
            openHistorySmoothly()
        }
    }

    private fun openHistorySmoothly() {
        val transition = AutoTransition().apply {
            duration = 280
            interpolator = DecelerateInterpolator()
        }
        TransitionManager.beginDelayedTransition(topCapsule, transition)
        refreshHistoryDrawerItems()
        historyDrawer.alpha = 0f
        historyDrawer.visibility = View.VISIBLE
        historyDrawer.animate().alpha(1f).setDuration(260).start()
        isHistoryExpanded = true
    }

    private fun closeHistorySmoothly() {
        if (!isHistoryExpanded) return
        isHistoryExpanded = false
        historyDrawer.animate()
            .alpha(0f)
            .setDuration(190)
            .withEndAction {
                val transition = AutoTransition().apply {
                    duration = 240
                    interpolator = DecelerateInterpolator()
                }
                TransitionManager.beginDelayedTransition(topCapsule, transition)
                historyDrawer.visibility = View.GONE
                historyDrawer.alpha = 1f
            }
            .start()
    }
    private fun refreshHistoryDrawerItems() {
        historyListContainer.removeAllViews()
        val prefs = getSharedPreferences("CamRadarHistory", Context.MODE_PRIVATE)
        val array = JSONArray(prefs.getString("records", "[]") ?: "[]")

        if (array.length() == 0) {
            historyListContainer.addView(TextView(this).apply {
                text = "لا توجد سجلات محفوظة بعد"
                setTextColor(Color.parseColor("#90A4AE"))
                textSize = 14.5f
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                gravity = Gravity.CENTER
                setPadding(0, 42, 0, 42)
            })
            return
        }

        val headerAction = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 0, 8, 16)
        }
        val titleLbl = TextView(this).apply {
            text = "سجل الفحوصات المحفوظة (${array.length()})"
            setTextColor(colorTeal)
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val clearBtn = TextView(this).apply {
            text = "مسح الكل"
            setTextColor(Color.parseColor("#FF8A80"))
            textSize = 12.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(16, 8, 16, 8)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#22FF5252"))
                cornerRadius = 18f
            }
            setOnClickListener {
                playUiSound(ToneGenerator.TONE_PROP_ACK)
                prefs.edit().remove("records").apply()
                refreshHistoryDrawerItems()
                Toast.makeText(this@MainActivity, "تم مسح السجل", Toast.LENGTH_SHORT).show()
            }
        }
        headerAction.addView(clearBtn)
        headerAction.addView(titleLbl)
        historyListContainer.addView(headerAction)

        val displayCount = minOf(array.length(), 20)
        for (i in 0 until displayCount) {
            val obj = array.getJSONObject(i)
            val ansText = obj.getString("answer")
            val sourceName = obj.getString("source")
            val timeVal = obj.getString("time")
            val speedVal = obj.getString("speed")
            val isExam = obj.optBoolean("isExam", ansText.contains("==="))
            val isExplain = sourceName.contains("شرح")

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(24, 18, 24, 18)
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    when {
                        isExam -> intArrayOf(Color.parseColor("#33172B3A"), Color.parseColor("#44101B29"))
                        isExplain -> intArrayOf(Color.parseColor("#331B2A26"), Color.parseColor("#44101B20"))
                        else -> intArrayOf(Color.parseColor("#2B1C2738"), Color.parseColor("#38131A26"))
                    }
                ).apply {
                    cornerRadius = 26f
                    setStroke(1, when {
                        isExam -> colorNeonCyan
                        isExplain -> colorTeal
                        else -> Color.parseColor("#4442B777")
                    })
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 14 }
                setOnClickListener {
                    playUiSound(ToneGenerator.TONE_PROP_BEEP)
                    animateSpringPress(this)
                    if (isExam) {
                        closeHistorySmoothly()
                        openExamSheetViewer(ansText)
                    } else {
                        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("Answer", ansText))
                        Toast.makeText(this@MainActivity, "تم نسخ النتيجة", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val topContentRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val titleTv = TextView(this).apply {
                text = if (isExam) {
                    val qCount = ansText.split("===").count { it.trim().isNotEmpty() }
                    "ورقة أتمتة محلولة ($qCount أسئلة) • اضغط للفتح والتصدير"
                } else {
                    ansText
                }
                setTextColor(if (isExam) colorNeonCyan else Color.WHITE)
                textSize = 15f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                gravity = Gravity.END
                maxLines = if (isExam) 2 else 4
                ellipsize = android.text.TextUtils.TruncateAt.END
                setLineSpacing(5f, 1.12f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            topContentRow.addView(titleTv)

            if (isExam) {
                val docIcon = SheetDocIconView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(44, 44).apply { marginStart = 12 }
                }
                topContentRow.addView(docIcon)
            }

            card.addView(topContentRow)
            card.addView(TextView(this).apply {
                text = "$sourceName  •  $speedVal  •  $timeVal"
                setTextColor(Color.parseColor("#80CBC4"))
                textSize = 11.5f
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                gravity = Gravity.END
                setPadding(0, 8, 0, 0)
            })
            historyListContainer.addView(card)
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(viewFinder.surfaceProvider)
            }
            try {
                cameraProvider.unbindAll()
                cameraControl = cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            } catch (e: Exception) {
                Toast.makeText(this, "خطأ في تشغيل الكاميرا", Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        }
    }

    override fun onDestroy() {
        isRadarRunning = false
        orientationListener?.disable()
        radarPulseAnimator?.cancel()
        tts?.stop()
        tts?.shutdown()
        toneGen.release()
        networkExecutor.shutdown()
        super.onDestroy()
    }
        inner class InteractiveScanBox(context: Context) : View(context) {
        private var boxRect = RectF()
        private var autoPaperRect: RectF? = null
        private var isAutomationMode = false
        private var initialized = false
        private var activeHandle = 0
        private var lastX = 0f
        private var lastY = 0f
        private var strokeColor = colorEmerald
        private var radarActive = false
        private var scanWaveY = 0f

        private val waveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2000
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                scanWaveY = it.animatedValue as Float
                invalidate()
            }
        }

        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 14f
            color = strokeColor
            alpha = 55
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = strokeColor
            alpha = 180
        }
        private val cornerBracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 8f
            strokeCap = Paint.Cap.ROUND
            color = Color.WHITE
        }
        private val handleGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = strokeColor
        }
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        fun setBoxStateColor(color: Int) {
            strokeColor = color
            glowPaint.color = color
            glowPaint.alpha = 55
            borderPaint.color = color
            borderPaint.alpha = 180
            handleGlowPaint.color = color
            invalidate()
        }

        fun setRadarActive(active: Boolean) {
            radarActive = active
            if (active) {
                if (!waveAnimator.isStarted) waveAnimator.start()
            } else {
                waveAnimator.cancel()
            }
            invalidate()
        }

        fun updateAutoDetectedPaperRect(normRect: RectF?) {
            if (normRect == null || width == 0 || height == 0) {
                autoPaperRect = null
            } else {
                autoPaperRect = RectF(
                    normRect.left * width,
                    normRect.top * height,
                    normRect.right * width,
                    normRect.bottom * height
                )
            }
            invalidate()
        }

        fun setAutomationPreset(isFullPage: Boolean) {
            isAutomationMode = isFullPage
            autoPaperRect = null
            if (width == 0 || height == 0) return
            if (isFullPage) {
                boxRect.set(width * 0.06f, height * 0.17f, width * 0.94f, height * 0.68f)
                setBoxStateColor(colorNeonCyan)
            } else {
                val bw = width * 0.82f
                val bh = height * 0.30f
                boxRect.set((width - bw) / 2f, (height - bh) / 2f, (width + bw) / 2f, (height + bh) / 2f)
                setBoxStateColor(colorEmerald)
            }
            invalidate()
        }

        fun getPixelRect(): RectF = RectF(boxRect)

        fun getNormalizedRect(): RectF {
            if (width == 0 || height == 0) return RectF(0.1f, 0.3f, 0.9f, 0.65f)
            return RectF(
                boxRect.left / width,
                boxRect.top / height,
                boxRect.right / width,
                boxRect.bottom / height
            )
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (!initialized && w > 0 && h > 0) {
                val bw = w * 0.82f
                val bh = h * 0.30f
                boxRect.set((w - bw) / 2f, (h - bh) / 2f, (w + bw) / 2f, (h + bh) / 2f)
                initialized = true
            }
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            val activeRect = if (isAutomationMode && activeGalleryBitmap == null && autoPaperRect != null) {
                autoPaperRect!!
            } else {
                boxRect
            }

            canvas.save()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                canvas.clipOutRect(activeRect)
            } else {
                @Suppress("DEPRECATION")
                canvas.clipRect(activeRect, Region.Op.DIFFERENCE)
            }

            val step = 64f
            gridPaint.color = if (radarActive) Color.parseColor("#2E42B777") else Color.parseColor("#16489A9B")
            var gx = 0f
            while (gx < width) {
                canvas.drawLine(gx, 0f, gx, height.toFloat(), gridPaint)
                gx += step
            }
            var gy = 0f
            while (gy < height) {
                canvas.drawLine(0f, gy, width.toFloat(), gy, gridPaint)
                gy += step
            }

            if (radarActive) {
                val wy = scanWaveY * height
                wavePaint.shader = LinearGradient(
                    0f, wy - 100f, 0f, wy + 100f,
                    intArrayOf(Color.TRANSPARENT, Color.parseColor("#3842B777"), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, wy - 100f, width.toFloat(), wy + 100f, wavePaint)
            }
            canvas.restore()

            canvas.drawRoundRect(activeRect, 30f, 30f, glowPaint)
            canvas.drawRoundRect(activeRect, 30f, 30f, borderPaint)

            val bLen = 42f
            canvas.drawLine(activeRect.left, activeRect.top + bLen, activeRect.left, activeRect.top + 16f, cornerBracketPaint)
            canvas.drawLine(activeRect.left + 16f, activeRect.top, activeRect.left + bLen, activeRect.top, cornerBracketPaint)

            canvas.drawLine(activeRect.right - bLen, activeRect.top, activeRect.right - 16f, activeRect.top, cornerBracketPaint)
            canvas.drawLine(activeRect.right, activeRect.top + 16f, activeRect.right, activeRect.top + bLen, cornerBracketPaint)

            canvas.drawLine(activeRect.left, activeRect.bottom - bLen, activeRect.left, activeRect.bottom - 16f, cornerBracketPaint)
            canvas.drawLine(activeRect.left + 16f, activeRect.bottom, activeRect.left + bLen, activeRect.bottom, cornerBracketPaint)

            canvas.drawLine(activeRect.right - bLen, activeRect.bottom, activeRect.right - 16f, activeRect.bottom, cornerBracketPaint)
            canvas.drawLine(activeRect.right, activeRect.bottom - 16f, activeRect.right, activeRect.bottom - bLen, cornerBracketPaint)

            if (!isAutomationMode || activeGalleryBitmap != null || autoPaperRect == null) {
                val r = 11f
                canvas.drawCircle(activeRect.left, activeRect.top, r, handleGlowPaint)
                canvas.drawCircle(activeRect.right, activeRect.top, r, handleGlowPaint)
                canvas.drawCircle(activeRect.left, activeRect.bottom, r, handleGlowPaint)
                canvas.drawCircle(activeRect.right, activeRect.bottom, r, handleGlowPaint)
            }
        }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.action == MotionEvent.ACTION_DOWN && isHistoryExpanded) {
                closeHistorySmoothly()
                return true
            }

            val x = event.x
            val y = event.y
            val touchRadius = 65f

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    activeHandle = when {
                        abs(x - boxRect.left) < touchRadius && abs(y - boxRect.top) < touchRadius -> 1
                        abs(x - boxRect.right) < touchRadius && abs(y - boxRect.top) < touchRadius -> 2
                        abs(x - boxRect.left) < touchRadius && abs(y - boxRect.bottom) < touchRadius -> 3
                        abs(x - boxRect.right) < touchRadius && abs(y - boxRect.bottom) < touchRadius -> 4
                        boxRect.contains(x, y) -> 5
                        else -> 0
                    }
                    lastX = x
                    lastY = y
                    return activeHandle != 0
                }
                MotionEvent.ACTION_MOVE -> {
                    if (activeHandle == 0) return false
                    val dx = x - lastX
                    val dy = y - lastY
                    val minSize = 150f

                    when (activeHandle) {
                        1 -> {
                            boxRect.left = (boxRect.left + dx).coerceIn(20f, boxRect.right - minSize)
                            boxRect.top = (boxRect.top + dy).coerceIn(170f, boxRect.bottom - minSize)
                        }
                        2 -> {
                            boxRect.right = (boxRect.right + dx).coerceIn(boxRect.left + minSize, width - 20f)
                            boxRect.top = (boxRect.top + dy).coerceIn(170f, boxRect.bottom - minSize)
                        }
                        3 -> {
                            boxRect.left = (boxRect.left + dx).coerceIn(20f, boxRect.right - minSize)
                            boxRect.bottom = (boxRect.bottom + dy).coerceIn(boxRect.top + minSize, height - 390f)
                        }
                        4 -> {
                            boxRect.right = (boxRect.right + dx).coerceIn(boxRect.left + minSize, width - 20f)
                            boxRect.bottom = (boxRect.bottom + dy).coerceIn(boxRect.top + minSize, height - 390f)
                        }
                        5 -> {
                            val newL = (boxRect.left + dx).coerceIn(20f, width - 20f - boxRect.width())
                            val newT = (boxRect.top + dy).coerceIn(170f, height - 390f - boxRect.height())
                            boxRect.offsetTo(newL, newT)
                        }
                    }
                    lastX = x
                    lastY = y
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP -> activeHandle = 0
            }
            return super.onTouchEvent(event)
        }
    }


    inner class CrownIconView(context: Context) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#2AFFD54F")
        }
        private val crownPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colorGoldVip
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.45f
            canvas.drawCircle(cx, cy, r, bgPaint)

            val w = r * 0.52f
            val h = r * 0.38f
            val path = Path().apply {
                moveTo(cx - w, cy + h)
                lineTo(cx - w, cy - h * 0.4f)
                lineTo(cx - w * 0.45f, cy + h * 0.15f)
                lineTo(cx, cy - h)
                lineTo(cx + w * 0.45f, cy + h * 0.15f)
                lineTo(cx + w, cy - h * 0.4f)
                lineTo(cx + w, cy + h)
                close()
            }
            canvas.drawPath(path, crownPaint)
        }
    }

    inner class SettingsIconView(context: Context) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#8C121822")
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#44FFFFFF")
        }
        private val gearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.8f
            strokeCap = Paint.Cap.ROUND
            color = colorGoldVip
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.45f
            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r, borderPaint)

            val innerR = r * 0.24f
            val outerR = r * 0.42f
            canvas.drawCircle(cx, cy, innerR, gearPaint)
            for (i in 0 until 8) {
                val angle = Math.toRadians(i * 45.0)
                val sx = cx + (kotlin.math.cos(angle) * (innerR + 2f)).toFloat()
                val sy = cy + (kotlin.math.sin(angle) * (innerR + 2f)).toFloat()
                val ex = cx + (kotlin.math.cos(angle) * outerR).toFloat()
                val ey = cy + (kotlin.math.sin(angle) * outerR).toFloat()
                canvas.drawLine(sx, sy, ex, ey, gearPaint)
            }
        }
        }
    inner class SheetDocIconView(context: Context) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#2200E5FF")
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = colorNeonCyan
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.45f
            canvas.drawCircle(cx, cy, r, bgPaint)

            val w = r * 0.42f
            val h = r * 0.52f
            canvas.drawRoundRect(cx - w, cy - h, cx + w, cy + h, 6f, 6f, strokePaint)
            canvas.drawLine(cx - w * 0.5f, cy - h * 0.35f, cx + w * 0.5f, cy - h * 0.35f, strokePaint)
            canvas.drawLine(cx - w * 0.5f, cy, cx + w * 0.5f, cy, strokePaint)
            canvas.drawLine(cx - w * 0.5f, cy + h * 0.35f, cx + w * 0.15f, cy + h * 0.35f, strokePaint)
        }
    }

    inner class MiniSpeakerIconView(context: Context) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#2A42B777")
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#6642B777")
        }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.8f
            strokeCap = Paint.Cap.ROUND
            color = colorEmerald
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.44f
            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r, borderPaint)

            val heights = floatArrayOf(8f, 16f, 11f)
            val spacing = 8f
            val startX = cx - spacing
            for (i in heights.indices) {
                val bx = startX + i * spacing
                canvas.drawLine(bx, cy - heights[i] / 2f, bx, cy + heights[i] / 2f, p)
            }
        }
    }

    inner class CloseIconButtonView(context: Context) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#2AFF5252")
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#66FF5252")
        }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#FF8A80")
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.44f
            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r, borderPaint)

            val d = r * 0.34f
            canvas.drawLine(cx - d, cy - d, cx + d, cy + d, p)
            canvas.drawLine(cx + d, cy - d, cx - d, cy + d, p)
        }
    }

    inner class CheckBadgeIconView(context: Context) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colorEmerald
        }
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.44f
            canvas.drawCircle(cx, cy, r, bgPaint)

            val path = Path().apply {
                moveTo(cx - r * 0.42f, cy + r * 0.02f)
                lineTo(cx - r * 0.10f, cy + r * 0.34f)
                lineTo(cx + r * 0.44f, cy - r * 0.30f)
            }
            canvas.drawPath(path, tickPaint)
        }
    }
    inner class FlashIconView(context: Context) : View(context) {
        private var isActive = false
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        private val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        fun setActive(active: Boolean) {
            isActive = active
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.45f

            bgPaint.color = if (isActive) Color.parseColor("#44FFD54F") else Color.parseColor("#8C121822")
            borderPaint.color = if (isActive) Color.parseColor("#FFD54F") else Color.parseColor("#44FFFFFF")
            boltPaint.color = if (isActive) Color.parseColor("#FFD54F") else Color.WHITE

            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r, borderPaint)

            val s = r * 0.48f
            val boltPath = Path().apply {
                moveTo(cx + s * 0.15f, cy - s)
                lineTo(cx - s * 0.45f, cy + s * 0.10f)
                lineTo(cx - s * 0.02f, cy + s * 0.10f)
                lineTo(cx - s * 0.18f, cy + s)
                lineTo(cx + s * 0.48f, cy - s * 0.12f)
                lineTo(cx + s * 0.04f, cy - s * 0.12f)
                close()
            }
            canvas.drawPath(boltPath, boltPaint)
        }
    }

    inner class SoundWaveIconView(context: Context) : View(context) {
        private var muted = false
        private var wavePhase = 0f

        private val pulseAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 650
            repeatCount = 2
            addUpdateListener {
                wavePhase = it.animatedValue as Float
                invalidate()
            }
        }

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
        }
        private val slashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#FF5252")
        }

        fun setMuted(isMutedState: Boolean) {
            muted = isMutedState
            invalidate()
        }

        fun triggerWavePulse() {
            pulseAnim.cancel()
            pulseAnim.start()
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.45f

            bgPaint.color = if (muted) Color.parseColor("#33FF5252") else Color.parseColor("#8C121822")
            borderPaint.color = if (muted) Color.parseColor("#88FF5252") else Color.parseColor("#4442B777")
            barPaint.color = if (muted) Color.parseColor("#90A4AE") else colorEmerald

            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r, borderPaint)

            val pulseBoost = if (!muted && pulseAnim.isRunning) kotlin.math.sin(wavePhase * Math.PI).toFloat() * 7f else 0f
            val heights = floatArrayOf(10f, 18f + pulseBoost, 24f - pulseBoost * 0.5f, 16f + pulseBoost, 10f)
            val spacing = 9.5f
            val startX = cx - spacing * 2f

            for (i in heights.indices) {
                val bx = startX + i * spacing
                val halfH = heights[i] / 2f
                canvas.drawLine(bx, cy - halfH, bx, cy + halfH, barPaint)
            }

            if (muted) {
                val off = r * 0.42f
                canvas.drawLine(cx - off, cy - off, cx + off, cy + off, slashPaint)
            }
        }
    }

    inner class HistoryIconView(context: Context) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#8C121822")
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#44FFFFFF")
        }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
            color = colorNeonCyan
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.45f
            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r, borderPaint)

            val box = r * 0.42f
            canvas.drawRoundRect(cx - box, cy - box, cx + box, cy + box, 8f, 8f, p)
            canvas.drawLine(cx - box * 0.5f, cy - box * 0.35f, cx + box * 0.5f, cy - box * 0.35f, p)
            canvas.drawLine(cx - box * 0.5f, cy, cx + box * 0.5f, cy, p)
            canvas.drawLine(cx - box * 0.5f, cy + box * 0.35f, cx + box * 0.2f, cy + box * 0.35f, p)
        }
    }

    inner class ClockIconView(context: Context) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.2f
            strokeCap = Paint.Cap.ROUND
            color = colorEmerald
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.38f
            canvas.drawCircle(cx, cy + 2f, r, p)
            canvas.drawLine(cx - 5f, cy - r - 3f, cx + 5f, cy - r - 3f, p)
            canvas.drawLine(cx, cy + 2f, cx, cy - r * 0.45f, p)
            canvas.drawLine(cx, cy + 2f, cx + r * 0.45f, cy + 4f, p)
        }
    }

    inner class QuestionIconView(context: Context) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.2f
            color = colorRoyalBlue
        }
        private val txtP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorRoyalBlue
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            canvas.drawCircle(cx, cy, width * 0.4f, p)
            canvas.drawText("؟", cx, cy + 8f, txtP)
        }
    }
    inner class ZoomWheelView(context: Context) : View(context) {
        var onZoomChanged: ((Float) -> Unit)? = null
        private var zoomValue = 1.0f
        private var lastTouchX = 0f

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#88121822")
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#33FFFFFF")
        }
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#66FFFFFF")
        }
        private val activeTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
            color = colorNeonCyan
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            canvas.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, bgPaint)
            canvas.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, borderPaint)

            val totalTicks = 25
            val padding = 44f
            val usableW = w - padding * 2f
            val progress = (zoomValue - 1.0f) / 4.0f
            val indicatorX = padding + progress * usableW

            for (i in 0..totalTicks) {
                val tx = padding + (i.toFloat() / totalTicks) * usableW
                val dist = abs(tx - indicatorX)
                val isMain = i % 6 == 0
                val tickH = if (isMain) 18f else 10f
                val p = if (dist < 22f) activeTickPaint else tickPaint
                canvas.drawLine(tx, h - 14f - tickH, tx, h - 14f, p)
            }

            canvas.drawText(String.format(Locale.US, "%.1fx", zoomValue), indicatorX, 30f, textPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    lastTouchX = event.x
                    updateZoomFromX(event.x)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(event.x - lastTouchX) > 4f) {
                        lastTouchX = event.x
                        updateZoomFromX(event.x)
                    }
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private fun updateZoomFromX(x: Float) {
            val padding = 44f
            val usableW = (width - padding * 2f).coerceAtLeast(1f)
            val ratio = ((x - padding) / usableW).coerceIn(0f, 1f)
            val newZoom = 1.0f + ratio * 4.0f
            val rounded = (Math.round(newZoom * 10f) / 10f)
            if (rounded != zoomValue) {
                zoomValue = rounded
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onZoomChanged?.invoke(zoomValue)
                invalidate()
            }
        }
    }

    inner class LiquidModeSwitcherView(context: Context) : View(context) {
        var onModeSelected: ((Int) -> Unit)? = null
        private val labels = listOf("مباشر", "شرح", "أتمتة")
        private var selectedIndex = 0
        private var pillPosition = 0f

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#99121822")
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#44FFFFFF")
        }
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val activeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        private val inactiveTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A0B4C8")
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            canvas.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, bgPaint)
            canvas.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, borderPaint)

            val segW = w / 3f
            val pad = 7f
            val pillLeft = pillPosition * segW + pad
            val pillRight = pillLeft + segW - pad * 2f

            pillPaint.shader = LinearGradient(
                pillLeft, 0f, pillRight, 0f,
                intArrayOf(colorEmerald, colorRoyalBlue),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(pillLeft, pad, pillRight, h - pad, (h - pad * 2f) / 2f, (h - pad * 2f) / 2f, pillPaint)

            val textY = h / 2f + 10f
            for (i in labels.indices) {
                val cx = segW * i + segW / 2f
                canvas.drawText(labels[i], cx, textY, if (i == selectedIndex) activeTextPaint else inactiveTextPaint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.action == MotionEvent.ACTION_DOWN) {
                val segW = width / 3f
                val clicked = (event.x / segW).toInt().coerceIn(0, 2)
                if (clicked != selectedIndex) {
                    selectedIndex = clicked
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    playUiSound(ToneGenerator.TONE_PROP_ACK)
                    ValueAnimator.ofFloat(pillPosition, clicked.toFloat()).apply {
                        duration = 260
                        interpolator = OvershootInterpolator(1.1f)
                        addUpdateListener {
                            pillPosition = it.animatedValue as Float
                            invalidate()
                        }
                        start()
                    }
                    onModeSelected?.invoke(clicked)
                }
                return true
            }
            return super.onTouchEvent(event)
        }
    }
    inner class PureSvgLogoView(context: Context) : View(context) {
        private val rawSvgPath = PathParser.createPathFromPathData(
            "M283.1,421.6h-54.2l-5.4-17.5c-16.9-55.1-59.8-98.2-114.8-115.4l-17.4-5.4v-54.6l17.4-5.4c55-17.2,97.9-60.3,114.8-115.4l5.4-17.5h54.2l5.4,17.5c16.9,55.1,59.9,98.2,114.8,115.4l17.4,5.4v54.6l-17.4,5.4c-55,17.2-97.9,60.3-114.8,115.4l-5.4,17.5ZM159.1,256c41.6,21.4,75.5,55.3,96.9,96.9,21.4-41.6,55.3-75.5,96.9-96.9-41.6-21.4-75.5-55.3-96.9-96.9-21.4,41.6-55.3,75.5-96.9,96.9Z"
        )
        private val scaledPath = Path()
        private val scaleMatrix = Matrix()
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w > 0 && h > 0) {
                val targetSize = w * 0.78f
                val scale = targetSize / 512f
                scaleMatrix.reset()
                scaleMatrix.setScale(scale, scale)
                scaleMatrix.postTranslate((w - targetSize) / 2f, (h - targetSize) / 2f)
                scaledPath.reset()
                rawSvgPath.transform(scaleMatrix, scaledPath)
            }
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            glowPaint.shader = RadialGradient(
                cx, cy, width * 0.5f,
                intArrayOf(Color.parseColor("#3842B777"), Color.parseColor("#184F7CBE"), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, width * 0.5f, glowPaint)

            logoPaint.shader = LinearGradient(
                cx - width * 0.35f, cy, cx + width * 0.35f, cy,
                intArrayOf(colorEmerald, colorRoyalBlue),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawPath(scaledPath, logoPaint)
        }
    }

    inner class LogoShutterButtonView(context: Context) : View(context) {
        private var scanning = false
        private var sweepAngle = 0f
        private var rippleProgress = 0f
        private var isRippling = false
        private var ambientGlowFactor = 0.5f

        private val rawSvgPath = PathParser.createPathFromPathData(
            "M283.1,421.6h-54.2l-5.4-17.5c-16.9-55.1-59.8-98.2-114.8-115.4l-17.4-5.4v-54.6l17.4-5.4c55-17.2,97.9-60.3,114.8-115.4l5.4-17.5h54.2l5.4,17.5c16.9,55.1,59.9,98.2,114.8,115.4l17.4,5.4v54.6l-17.4,5.4c-55,17.2-97.9,60.3-114.8,115.4l-5.4,17.5ZM159.1,256c41.6,21.4,75.5,55.3,96.9,96.9,21.4-41.6,55.3-75.5,96.9-96.9-41.6-21.4-75.5-55.3-96.9-96.9-21.4,41.6-55.3,75.5-96.9,96.9Z"
        )
        private val scaledLogoPath = Path()
        private val scaleMatrix = Matrix()

        private val ambientAnimator = ValueAnimator.ofFloat(0.4f, 1.0f).apply {
            duration = 1800
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                ambientGlowFactor = it.animatedValue as Float
                invalidate()
            }
            start()
        }

        private val spinAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 1200
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                sweepAngle = it.animatedValue as Float
                invalidate()
            }
        }

        private val rippleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 600
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                rippleProgress = it.animatedValue as Float
                isRippling = rippleProgress < 0.99f
                invalidate()
            }
        }

        private val outwardRipplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        private val neonAuraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val glassBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#D40E1420")
        }
        private val glassRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#66FFFFFF")
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 7f
            strokeCap = Paint.Cap.ROUND
        }
        private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        fun triggerOutwardRipple() {
            rippleAnimator.cancel()
            rippleAnimator.start()
        }

        fun setScanning(active: Boolean) {
            scanning = active
            if (active) {
                if (!spinAnimator.isStarted) spinAnimator.start()
            } else {
                spinAnimator.cancel()
                sweepAngle = 0f
            }
            invalidate()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w > 0 && h > 0) {
                val targetSize = w * 0.52f
                val scale = targetSize / 512f
                scaleMatrix.reset()
                scaleMatrix.setScale(scale, scale)
                scaleMatrix.postTranslate((w - targetSize) / 2f, (h - targetSize) / 2f)
                scaledLogoPath.reset()
                rawSvgPath.transform(scaleMatrix, scaledLogoPath)
            }
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.37f

            val auraAlpha = (70 + (ambientGlowFactor * 75)).toInt().coerceIn(0, 200)
            neonAuraPaint.shader = RadialGradient(
                cx, cy, width * 0.50f,
                intArrayOf(
                    Color.argb(auraAlpha, 66, 183, 119),
                    Color.argb(auraAlpha / 2, 0, 229, 255),
                    Color.TRANSPARENT
                ),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, width * 0.50f, neonAuraPaint)

            if (isRippling) {
                val expandR = r + (width * 0.13f) * rippleProgress
                val alphaVal = ((1f - rippleProgress) * 240).toInt().coerceIn(0, 255)
                outwardRipplePaint.color = colorNeonCyan
                outwardRipplePaint.alpha = alphaVal
                outwardRipplePaint.strokeWidth = 9f * (1f - rippleProgress * 0.6f)
                canvas.drawCircle(cx, cy, expandR, outwardRipplePaint)
            }

            canvas.drawCircle(cx, cy, r, glassBgPaint)
            canvas.drawCircle(cx, cy, r - 4f, glassRimPaint)

            canvas.save()
            if (scanning) canvas.rotate(sweepAngle, cx, cy)
            ringPaint.shader = SweepGradient(
                cx, cy,
                intArrayOf(colorEmerald, colorNeonCyan, colorRoyalBlue, colorEmerald),
                null
            )
            canvas.drawCircle(cx, cy, r, ringPaint)
            canvas.restore()

            logoPaint.shader = LinearGradient(
                cx - r * 0.5f, cy, cx + r * 0.5f, cy,
                intArrayOf(colorEmerald, colorRoyalBlue),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawPath(scaledLogoPath, logoPaint)
        }
    }
    inner class RadarButtonView(context: Context) : View(context) {
        private var isActive = false
        private var radarAngle = 0f

        private val sweepAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 1600
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                radarAngle = it.animatedValue as Float
                invalidate()
            }
        }

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
        }
        private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        fun setActive(active: Boolean) {
            isActive = active
            if (active) {
                if (!sweepAnimator.isStarted) sweepAnimator.start()
            } else {
                sweepAnimator.cancel()
                radarAngle = 0f
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.43f

            val mainColor = if (isActive) colorEmerald else colorTeal
            bgPaint.color = if (isActive) Color.parseColor("#4442B777") else Color.parseColor("#A8121822")
            strokePaint.color = mainColor

            canvas.drawCircle(cx, cy, r, bgPaint)

            if (isActive) {
                canvas.save()
                canvas.rotate(radarAngle, cx, cy)
                beamPaint.shader = SweepGradient(
                    cx, cy,
                    intArrayOf(Color.TRANSPARENT, Color.parseColor("#8842B777"), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.25f, 0.5f)
                )
                canvas.drawCircle(cx, cy, r * 0.92f, beamPaint)
                canvas.restore()
            }

            canvas.drawCircle(cx, cy, r, strokePaint)
            canvas.drawCircle(cx, cy, r * 0.62f, strokePaint)
            canvas.drawCircle(cx, cy, r * 0.26f, strokePaint)
            canvas.drawLine(cx, cy, cx + r * 0.68f, cy - r * 0.48f, strokePaint)
        }
    }

    inner class GalleryButtonView(context: Context) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#A8121822")
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = colorRoyalBlue
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.43f

            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r, strokePaint)

            val box = r * 0.42f
            canvas.drawRoundRect(cx - box, cy - box * 0.85f, cx + box, cy + box * 0.85f, 10f, 10f, strokePaint)
            canvas.drawCircle(cx - box * 0.42f, cy - box * 0.32f, 5f, strokePaint)

            val mountain = Path().apply {
                moveTo(cx - box * 0.85f, cy + box * 0.65f)
                lineTo(cx - box * 0.15f, cy + box * 0.05f)
                lineTo(cx + box * 0.25f, cy + box * 0.45f)
                lineTo(cx + box * 0.55f, cy + box * 0.15f)
                lineTo(cx + box * 0.85f, cy + box * 0.65f)
            }
            canvas.drawPath(mountain, strokePaint)
        }
    }
}

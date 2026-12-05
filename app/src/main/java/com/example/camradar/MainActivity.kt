package com.example.camradar

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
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
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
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
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.text.TextUtils
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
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
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    companion object {
        private const val PREFS_NAME = "EvaAI_Pro_Prefs_v25"
        private const val REMOTE_CONFIG_URL = "https://raw.githubusercontent.com/wessamhawa1995-maker/CamRadarPro/main/config.json"
        private const val VIP_SECRET_SALT = "WESAM_EVA_AI_2026_PRO_SECRET"
        private const val FREE_TRIAL_LIMIT = 10
        private const val CAMERA_PERM_CODE = 101
    }

    private fun decodeKey(b64: String): String =
        String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8).trim()

    private val apiKeys = CopyOnWriteArrayList(listOf(
        decodeKey("QVEuQWI4Uk42S0tpUzJYOHVXYXAtN1JQOHd5OWpIQmxRWVVUcHQ2bmtrVHNwaEIyaHlSM0E="),
        decodeKey("QVEuQWI4Uk42SjBST3M5Y0x2cFJWbktTSmFtZ255NTJpNEpIeWRUeEdTQVNZSVYydnlsOFE="),
        decodeKey("QVEuQWI4Uk42S3FIYzN2NVRINmItczU5a0lZT3VGTk84ZmxuU0ZUSkRYb2dIWEpVaVd3YlE="),
        decodeKey("QVEuQWI4Uk42THFoaDNmcFJUUU4wWG5ubzE5UTRCZ2hISTluT3RRUFN0OENkdXlyems2TUE="),
        decodeKey("QVEuQWI4Uk42S01jcktUZlhHSTZ2QXVzUUhGRmxlV2g0SFpiZVRwQUYzWGFYSWs3UGVab3c=")
    ))

    private val keyRoundRobin = AtomicInteger(0)

    // إعدادات السحابة القابلة للتحديث عن بعد
    private var offerTitle = "اشتراك Eva AI VIP لمدة 3 شهور"
    private var offerPrice = "2$ فقط"
    private var channelUsername = "EvaAI_App"
    private var sponsorEnabled = false
    private var sponsorText = "إعلانك هنا • تواصل معنا للإعلان داخل تطبيق Eva AI"
    private var sponsorUsername = "EvaAI_Sales_bot"

    private fun telegramChannelUrl(): String = "https://t.me/$channelUsername"
    private fun telegramSalesUrl(): String = "https://t.me/$sponsorUsername"

    // عناصر الواجهة الرئيسية
    private lateinit var rootContainer: FrameLayout
    private lateinit var previewView: PreviewView
    private lateinit var frozenImageView: ImageView
    private lateinit var scanBoxView: InteractiveScanBox
    private lateinit var radarFlashOverlay: View

    // البوكس العلوي التفاعلي
    private lateinit var topInteractiveBox: LinearLayout
    private lateinit var topBoxHeaderRow: LinearLayout
    private lateinit var tvModeBadge: TextView
    private lateinit var tvStatusMini: TextView
    private lateinit var expandArrowView: ExpandChevronView
    private lateinit var topBoxBodyScroll: ScrollView
    private lateinit var tvResultBody: TextView
    private lateinit var topBoxActionsRow: LinearLayout
    private lateinit var btnStopExplain: TextView
    private lateinit var btnCopyResult: TextView
    private lateinit var btnExportExamSheet: TextView

    // الأزرار العلوية المكبرة
    private lateinit var btnSettingsTop: FrameLayout
    private lateinit var btnHistoryTop: FrameLayout
    private lateinit var btnSoundTop: FrameLayout
    private lateinit var soundIconView: SoundWaveIconView
    private lateinit var btnFlashTop: FrameLayout
    private lateinit var flashIconView: FlashBoltIconView
    private lateinit var btnFreezeTop: FrameLayout
    private lateinit var freezeIconView: FreezeSnowIconView

    // شريط الأوضاع السفلي وأزرار التحكم
    private lateinit var pillInstant: TextView
    private lateinit var pillExplain: TextView
    private lateinit var pillExam: TextView
    private lateinit var btnCaptureMain: FrameLayout
    private lateinit var btnGalleryMain: FrameLayout
    private lateinit var zoomWheelView: ZoomSliderView
    private lateinit var tvTrialCounter: TextView

    // شاشة البداية (Splash)
    private lateinit var splashOverlay: FrameLayout

    // متغيرات الحالة والمحركات
    private var cameraProvider: ProcessCameraProvider? = null
    private var cameraInstance: Camera? = null
    private var imageCapture: ImageCapture? = null
    private lateinit var cameraExecutor: ExecutorService

    private var solveMode = 0 // 0 = حل فوري، 1 = مساعد الشرح، 2 = ورقة أتمتة
    private var isMuted = false
    private var isFlashOn = false
    private var isFrozen = false
    private var isTopBoxExpanded = false
    private val isRequestRunning = AtomicBoolean(false)

    private var lastFrameSignature: LongArray? = null
    private var lastCaptureTimestamp = 0L
    private var lastFullAnswerText = ""
    private var currentFrozenBitmap: Bitmap? = null

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var geminiMediaPlayer: MediaPlayer? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val textRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    data class HistoryRecord(
        val id: String,
        val modeLabel: String,
        val timestamp: String,
        val content: String
    )

    private val historyRecords = mutableListOf<HistoryRecord>()

    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            handleGalleryUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#070B12")
        window.navigationBarColor = Color.parseColor("#070B12")

        cameraExecutor = Executors.newSingleThreadExecutor()
        loadSavedData()
        initFastDeviceTts()
        buildModernInterface()
        fetchRemoteCloudConfig()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCameraSession()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), CAMERA_PERM_CODE)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERM_CODE && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startCameraSession()
        } else {
            Toast.makeText(this, "يرجى منح إذن الكاميرا ليتمكن Eva AI من مسح الأسئلة", Toast.LENGTH_LONG).show()
        }
    }

    private fun initFastDeviceTts() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                tts?.language = Locale("ar")
                val femaleArabicVoice = tts?.voices?.firstOrNull {
                    it.locale.language == "ar" &&
                    (it.name.contains("female", true) || it.name.contains("ar-xa-x-ard", true) || !it.name.contains("male", true))
                }
                if (femaleArabicVoice != null) {
                    tts?.voice = femaleArabicVoice
                }
                // صوت أنثوي سريع وواضح للوضع الفوري
                tts?.setSpeechRate(1.18f)
                tts?.setPitch(1.12f)
            }
        }
    }

    private fun loadSavedData() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains("device_id")) {
            val randomHex = UUID.randomUUID().toString().replace("-", "").substring(0, 6).uppercase()
            prefs.edit().putString("device_id", "EVA-$randomHex").apply()
        }
        val rawHistory = prefs.getString("history_json", "[]") ?: "[]"
        try {
            val arr = JSONArray(rawHistory)
            historyRecords.clear()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                historyRecords.add(
                    HistoryRecord(
                        id = obj.optString("id"),
                        modeLabel = obj.optString("mode"),
                        timestamp = obj.optString("time"),
                        content = obj.optString("content")
                    )
                )
            }
        } catch (_: Exception) {}
    }

    private fun saveRecordToHistory(modeTitle: String, answerText: String) {
        if (answerText.isBlank()) return
        val sdf = SimpleDateFormat("yyyy/MM/dd • hh:mm a", Locale("ar"))
        val record = HistoryRecord(
            id = UUID.randomUUID().toString(),
            modeLabel = modeTitle,
            timestamp = sdf.format(Date()),
            content = answerText.trim()
        )
        historyRecords.add(0, record)
        if (historyRecords.size > 60) {
            historyRecords.removeAt(historyRecords.lastIndex)
        }
        try {
            val arr = JSONArray()
            for (item in historyRecords) {
                arr.put(JSONObject().apply {
                    put("id", item.id)
                    put("mode", item.modeLabel)
                    put("time", item.timestamp)
                    put("content", item.content)
                })
            }
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("history_json", arr.toString())
                .apply()
        } catch (_: Exception) {}
    }

    private fun getDeviceId(): String {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString("device_id", "EVA-000000") ?: "EVA-000000"
    }

    private fun isVipActive(): Boolean {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val expiry = prefs.getLong("vip_expiry_ms", 0L)
        return System.currentTimeMillis() < expiry
    }

    private fun getRemainingVipDays(): Int {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val expiry = prefs.getLong("vip_expiry_ms", 0L)
        val diff = expiry - System.currentTimeMillis()
        return if (diff > 0) (diff / (1000L * 60 * 60 * 24)).toInt() + 1 else 0
    }

    private fun getRemainingFreeTrials(): Int {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val used = prefs.getInt("used_trials", 0)
        return max(0, FREE_TRIAL_LIMIT - used)
    }

    private fun consumeTrialIfNeeded(): Boolean {
        if (isVipActive()) return true
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val used = prefs.getInt("used_trials", 0)
        if (used >= FREE_TRIAL_LIMIT) {
            runOnUiThread {
                updateTrialBadge()
                showModernVipBottomSheet()
            }
            return false
        }
        prefs.edit().putInt("used_trials", used + 1).apply()
        runOnUiThread { updateTrialBadge() }
        return true
    }

    private fun verifyAndActivateVipCode(inputCode: String): Boolean {
        val cleanInput = inputCode.trim().uppercase()
        val devId = getDeviceId().uppercase()
        val raw = "$devId|90D|$VIP_SECRET_SALT"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02X".format(it) }
        val expectedCode = "PRO-${hex.substring(0, 4)}-${hex.substring(4, 8)}"
        if (cleanInput == expectedCode) {
            val ninetyDaysMs = 90L * 24 * 60 * 60 * 1000
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong("vip_expiry_ms", System.currentTimeMillis() + ninetyDaysMs)
                .apply()
            updateTrialBadge()
            return true
        }
        return false
    }

    private fun fetchRemoteCloudConfig() {
        Thread {
            try {
                val url = URL("$REMOTE_CONFIG_URL?t=${System.currentTimeMillis()}")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                if (conn.responseCode == 200) {
                    val text = conn.inputStream.bufferedReader().readText()
                    val json = JSONObject(text)
                    offerTitle = json.optString("offer_title", offerTitle)
                    offerPrice = json.optString("offer_price", offerPrice)
                    channelUsername = json.optString("channel_username", channelUsername)
                    sponsorEnabled = json.optBoolean("sponsor_enabled", sponsorEnabled)
                    sponsorText = json.optString("sponsor_text", sponsorText)
                    sponsorUsername = json.optString("sponsor_username", sponsorUsername)

                    val extraKeysArr = json.optJSONArray("extra_keys")
                    if (extraKeysArr != null && extraKeysArr.length() > 0) {
                        val freshKeys = mutableListOf<String>()
                        for (i in 0 until extraKeysArr.length()) {
                            val rawItem = extraKeysArr.optString(i).trim()
                            val k = if (rawItem.startsWith("AQ.") || rawItem.startsWith("AIza")) {
                                rawItem
                            } else {
                                try {
                                    decodeKey(rawItem)
                                } catch (_: Exception) {
                                    ""
                                }
                            }
                            if (k.isNotEmpty() && !freshKeys.contains(k)) {
                                freshKeys.add(k)
                            }
                        }
                        if (freshKeys.isNotEmpty()) {
                            apiKeys.clear()
                            apiKeys.addAll(freshKeys)
                        }
                    }
                }
            } catch (_: Exception) {}
        }.start()
    }

    private fun startCameraSession() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                // محلل الرادار السريع جداً في وضع "حل فوري"
                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    processRadarFrame(imageProxy)
                }

                cameraProvider?.unbindAll()
                cameraInstance = cameraProvider?.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture,
                    imageAnalysis
                )
            } catch (_: Exception) {}
        }, ContextCompat.getMainExecutor(this))
    }

    private fun processRadarFrame(imageProxy: ImageProxy) {
        try {
            // الرادار التلقائي السريع يعمل حصراً في وضع "حل فوري" (solveMode == 0)
            if (solveMode != 0 || isFrozen || isRequestRunning.get()) {
                imageProxy.close()
                return
            }
            val now = System.currentTimeMillis()
            // فاصل زمني قصير جداً (850ms) للانتقال الفوري بين سؤال وآخر
            if (now - lastCaptureTimestamp < 850L) {
                imageProxy.close()
                return
            }

            val bmp = imageProxyToBitmap(imageProxy)
            imageProxy.close()
            if (bmp == null) return

            val cropped = cropToScanBox(bmp)
            val sig = computeImageSignature(cropped)
            if (lastFrameSignature != null && isSameFrame(lastFrameSignature!!, sig)) {
                return
            }

            // التحقق السريع عبر ML Kit من وجود نص حقيقي قبل الإرسال
            val inputImg = InputImage.fromBitmap(cropped, 0)
            textRecognizer.process(inputImg)
                .addOnSuccessListener { visionText ->
                    val clean = visionText.text.trim()
                    if (clean.length >= 4 && !isRequestRunning.get() && solveMode == 0 && !isFrozen) {
                        lastFrameSignature = sig
                        lastCaptureTimestamp = System.currentTimeMillis()
                        triggerCaptureFeedback()
                        val fastBytes = compressToGrayscaleWebP(cropped)
                        sendImageToGemini(fastBytes, "image/webp", mode = 0)
                    }
                }
        } catch (_: Exception) {
            try { imageProxy.close() } catch (_: Exception) {}
        }
    }

    private fun imageProxyToBitmap(proxy: ImageProxy): Bitmap? {
        return try {
            val bmp = proxy.toBitmap()
            val rot = proxy.imageInfo.rotationDegrees
            if (rot != 0) {
                val matrix = Matrix().apply { postRotate(rot.toFloat()) }
                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
            } else {
                bmp
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun cropToScanBox(source: Bitmap): Bitmap {
        return try {
            val norm = scanBoxView.getNormalizedRect()
            val left = (norm.left * source.width).toInt().coerceIn(0, source.width - 10)
            val top = (norm.top * source.height).toInt().coerceIn(0, source.height - 10)
            val width = (norm.width() * source.width).toInt().coerceIn(10, source.width - left)
            val height = (norm.height() * source.height).toInt().coerceIn(10, source.height - top)
            Bitmap.createBitmap(source, left, top, width, height)
        } catch (_: Exception) {
            source
        }
    }

    // ضغط الصورة لأبيض وأسود بصيغة WebP خفيفة جداً لأقصى سرعة في الوضع الفوري
    private fun compressToGrayscaleWebP(src: Bitmap): ByteArray {
        val maxDim = 680
        val scale = min(1f, maxDim.toFloat() / max(src.width, src.height))
        val targetW = max(1, (src.width * scale).toInt())
        val targetH = max(1, (src.height * scale).toInt())
        val scaled = Bitmap.createScaledBitmap(src, targetW, targetH, true)

        val grayBmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(grayBmp)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        canvas.drawBitmap(scaled, 0f, 0f, paint)

        val out = ByteArrayOutputStream()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            grayBmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 62, out)
        } else {
            @Suppress("DEPRECATION")
            grayBmp.compress(Bitmap.CompressFormat.WEBP, 62, out)
        }
        return out.toByteArray()
    }

    // ضغط عالي الوضوح لوضع الشرح وورقة الأتمتة
    private fun compressHighQualityJpeg(src: Bitmap): ByteArray {
        val maxDim = 1280
        val scale = min(1f, maxDim.toFloat() / max(src.width, src.height))
        val targetW = max(1, (src.width * scale).toInt())
        val targetH = max(1, (src.height * scale).toInt())
        val scaled = Bitmap.createScaledBitmap(src, targetW, targetH, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return out.toByteArray()
    }

    private fun computeImageSignature(bmp: Bitmap): LongArray {
        val small = Bitmap.createScaledBitmap(bmp, 9, 8, true)
        val sig = LongArray(8)
        for (y in 0 until 8) {
            var rowBits = 0L
            for (x in 0 until 8) {
                val p1 = small.getPixel(x, y)
                val p2 = small.getPixel(x + 1, y)
                val g1 = (Color.red(p1) * 3 + Color.green(p1) * 6 + Color.blue(p1)) / 10
                val g2 = (Color.red(p2) * 3 + Color.green(p2) * 6 + Color.blue(p2)) / 10
                if (g1 > g2) {
                    rowBits = rowBits or (1L shl x)
                }
            }
            sig[y] = rowBits
        }
        return sig
    }

    private fun isSameFrame(s1: LongArray, s2: LongArray): Boolean {
        var diff = 0
        for (i in 0 until min(s1.size, s2.size)) {
            diff += java.lang.Long.bitCount(s1[i] xor s2[i])
        }
        return diff <= 7
    }

    // ومضة خضراء ناعمة + اهتزاز خفيف عند التقاط السؤال
    private fun triggerCaptureFeedback() {
        runOnUiThread {
            try {
                radarFlashOverlay.alpha = 0.42f
                radarFlashOverlay.animate().alpha(0f).setDuration(260).start()
                scanBoxView.triggerSuccessPulse()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(32, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v.vibrate(VibrationEffect.createOneShot(32, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        v.vibrate(32)
                    }
                }
            } catch (_: Exception) {}
        }
    }
    // =========================================================================
    // الجزء الثاني (Part 2): بناء الواجهة العصرية، البوكس العلوي التفاعلي، والأزرار
    // =========================================================================

    private fun setupProGlobalUI() {
        val rootLayout = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#070B12"))
        }

        // 1. معاينة الكاميرا الكاملة
        previewView = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        rootLayout.addView(previewView)

        // 2. إطار المسح التفاعلي الذكي مع ومضة التنبيه الخضراء
        scanBoxView = InteractiveScanBox(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootLayout.addView(scanBoxView)

        // 3. شريط الأدوات العلوي بأزرار كبيرة وعصرية
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(36), dp(16), dp(10))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }

        val brandTitle = TextView(this).apply {
            text = "Eva AI"
            textSize = 22f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setShadowLayer(8f, 0f, 2f, Color.parseColor("#80000000"))
        }

        val vipBadge = TextView(this).apply {
            text = if (isProActive()) "VIP" else "FREE"
            textSize = 11f
            setTextColor(if (isProActive()) Color.parseColor("#070B12") else Color.parseColor("#00E5FF"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(3), dp(10), dp(3))
            background = GradientDrawable().apply {
                setColor(if (isProActive()) Color.parseColor("#FFD54F") else Color.parseColor("#2600E5FF"))
                cornerRadius = dp(12).toFloat()
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.marginStart = dp(8)
            layoutParams = lp
        }

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        // زر الفلاش المكبّر
        btnFlashIcon = FlashIconView(this).apply {
            layoutParams = createTopBtnParams()
            background = createGlassCircleBg()
            setOnClickListener { toggleFlash() }
        }

        // زر الصوت السريع المكبّر
        btnSoundIcon = SoundIconView(this).apply {
            layoutParams = createTopBtnParams()
            background = createGlassCircleBg()
            setOnClickListener {
                isMuted = !isMuted
                setMuted(isMuted)
                if (isMuted) {
                    stopAllSpeechOnly()
                }
            }
        }

        // زر السجل العصري المكبّر
        btnHistoryIcon = HistoryIconView(this).apply {
            layoutParams = createTopBtnParams()
            background = createGlassCircleBg()
            setOnClickListener { showModernHistorySheet() }
        }

        // زر الإعدادات ودليل الاستخدام المكبّر
        btnSettingsIcon = SettingsIconView(this).apply {
            layoutParams = createTopBtnParams()
            background = createGlassCircleBg()
            setOnClickListener { showModernSettingsSheet() }
        }

        topBar.addView(brandTitle)
        topBar.addView(vipBadge)
        topBar.addView(spacer)
        topBar.addView(btnFlashIcon)
        topBar.addView(btnSoundIcon)
        topBar.addView(btnHistoryIcon)
        topBar.addView(btnSettingsIcon)
        rootLayout.addView(topBar)

        // 4. البوكس العلوي التفاعلي الكبير (كبسولة النتيجة والشرح)
        resultCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6101827"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#4D00E5FF"))
            }
            elevation = dp(12).toFloat()
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
            lp.setMargins(dp(14), dp(96), dp(14), 0)
            layoutParams = lp
            setOnClickListener { toggleResultCardExpand() }
        }

        val cardHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        statusBadgeText = TextView(this).apply {
            text = "جاهز للمسح الفوري"
            textSize = 13f
            setTextColor(Color.parseColor("#00E5FF"))
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        // زر إيقاف الشرح الصوتي الفوري وإغلاق البوكس
        btnStopExplain = TextView(this).apply {
            text = "⏹ إيقاف الشرح"
            textSize = 12.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(6), dp(12), dp(6))
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E53935"))
                cornerRadius = dp(16).toFloat()
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.marginEnd = dp(8)
            layoutParams = lp
            setOnClickListener {
                stopAllSpeechAndCollapse()
            }
        }

        // زر نسخ الشرح أو الإجابة بلمسة واحدة
        btnCopyAnswer = TextView(this).apply {
            text = "نسخ"
            textSize = 12.5f
            setTextColor(Color.parseColor("#00E5FF"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(6), dp(12), dp(6))
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2600E5FF"))
                cornerRadius = dp(16).toFloat()
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.marginEnd = dp(8)
            layoutParams = lp
            setOnClickListener {
                copyCurrentResult()
            }
        }

        // مؤشر التوسيع والطي الواضح والعصري
        expandIndicatorText = TextView(this).apply {
            text = "توسيع ⌄"
            textSize = 12.5f
            setTextColor(Color.parseColor("#FFD54F"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1FFFFFFF"))
                cornerRadius = dp(14).toFloat()
            }
        }

        cardHeader.addView(statusBadgeText)
        cardHeader.addView(btnStopExplain)
        cardHeader.addView(btnCopyAnswer)
        cardHeader.addView(expandIndicatorText)
        resultCard.addView(cardHeader)

        // حاوية نص النتيجة القابلة للتمرير عند التوسيع
        answerScrollView = ScrollView(this).apply {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(78)
            )
            lp.topMargin = dp(8)
            layoutParams = lp
            isVerticalScrollBarEnabled = true
        }

        answerResultText = TextView(this).apply {
            text = "وجّه الكاميرا نحو أي سؤال أو نص واضغط للبدء..."
            textSize = 16.5f
            setTextColor(Color.WHITE)
            setLineSpacing(dp(4).toFloat(), 1.15f)
            setOnClickListener { toggleResultCardExpand() }
        }

        answerScrollView.addView(answerResultText)
        resultCard.addView(answerScrollView)

        // مقبض سحب سفلي واضح يوضح تفاعلية البوكس
        val dragPill = View(this).apply {
            val lp = LinearLayout.LayoutParams(dp(44), dp(4))
            lp.gravity = Gravity.CENTER_HORIZONTAL
            lp.topMargin = dp(8)
            layoutParams = lp
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#66FFFFFF"))
                cornerRadius = dp(4).toFloat()
            }
        }
        resultCard.addView(dragPill)
        rootLayout.addView(resultCard)

        // 5. شريط التحكم السفلي (الأوضاع الثلاثة + زر التثبيت + الاستوديو + الرادار)
        val bottomContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(12), dp(16), dp(26))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.TRANSPARENT, Color.parseColor("#D9070B12"), Color.parseColor("#F5070B12"))
            )
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }

        // شريط اختيار الأوضاع بالمصطلحات الجديدة العصرية
        val modePillBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC141E30"))
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(16)
            layoutParams = lp
        }

        tabInstantMode = createModeTab("⚡ حل فوري", 0)
        tabExplainMode = createModeTab("🎙️ مساعد الشرح", 1)
        tabSheetMode = createModeTab("📄 ورقة أتمتة", 2)

        modePillBar.addView(tabInstantMode)
        modePillBar.addView(tabExplainMode)
        modePillBar.addView(tabSheetMode)
        bottomContainer.addView(modePillBar)

        // صف الأزرار السفلية الرئيسية
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // زر استيراد صورة من الاستوديو
        val btnGallery = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#26FFFFFF"))
                cornerRadius = dp(20).toFloat()
            }
            val icon = GalleryButtonView(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
            }
            val lbl = TextView(this@MainActivity).apply {
                text = "الاستوديو"
                textSize = 11.5f
                setTextColor(Color.WHITE)
            }
            addView(icon)
            addView(lbl)
            setOnClickListener { openGalleryPicker() }
        }

        // زر الرادار المركزي الكبير
        btnRadarCapture = RadarButtonView(this).apply {
            val lp = LinearLayout.LayoutParams(dp(82), dp(82))
            lp.setMargins(dp(24), 0, dp(24), 0)
            layoutParams = lp
            setOnClickListener { handleRadarButtonTap() }
        }

        // زر تثبيت الشاشة (Freeze Frame) لقراءة الشرح براحة
        btnFreezeFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#26FFFFFF"))
                cornerRadius = dp(20).toFloat()
            }
            val iconTxt = TextView(this@MainActivity).apply {
                text = "❄️"
                textSize = 19f
                gravity = Gravity.CENTER
            }
            freezeLabelText = TextView(this@MainActivity).apply {
                text = "تثبيت"
                textSize = 11.5f
                setTextColor(Color.WHITE)
            }
            addView(iconTxt)
            addView(freezeLabelText)
            setOnClickListener { toggleFreezeCamera() }
        }

        actionRow.addView(btnGallery)
        actionRow.addView(btnRadarCapture)
        actionRow.addView(btnFreezeFrame)
        bottomContainer.addView(actionRow)
        rootLayout.addView(bottomContainer)

        setContentView(rootLayout)
        updateModeTabsUI()
    }

    private fun createTopBtnParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            marginStart = dp(8)
        }
    }

    private fun createGlassCircleBg(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#80101827"))
            setStroke(dp(1), Color.parseColor("#4DFFFFFF"))
        }
    }

    private fun createModeTab(title: String, modeIndex: Int): TextView {
        return TextView(this).apply {
            text = title
            textSize = 13.5f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                solveMode = modeIndex
                stopAllSpeechOnly()
                updateModeTabsUI()
            }
        }
    }

    private fun updateModeTabsUI() {
        val tabs = listOf(tabInstantMode, tabExplainMode, tabSheetMode)
        tabs.forEachIndexed { idx, tv ->
            if (idx == solveMode) {
                tv.setTextColor(Color.parseColor("#070B12"))
                tv.background = GradientDrawable().apply {
                    setColor(Color.parseColor("#00E5FF"))
                    cornerRadius = dp(22).toFloat()
                }
            } else {
                tv.setTextColor(Color.parseColor("#B0BEC5"))
                tv.background = null
            }
        }
        statusBadgeText.text = when (solveMode) {
            0 -> "⚡ وضع الحل الفوري السريع"
            1 -> "🎙️ مساعد الشرح (باللهجة السورية)"
            else -> "📄 وضع حل أوراق الأتمتة"
        }
    }

    private fun toggleResultCardExpand() {
        isResultExpanded = !isResultExpanded
        val targetHeight = if (isResultExpanded) dp(290) else dp(78)
        answerScrollView.layoutParams = answerScrollView.layoutParams.apply {
            height = targetHeight
        }
        expandIndicatorText.text = if (isResultExpanded) "طيّ ⌃" else "توسيع ⌄"
        answerScrollView.requestLayout()
    }

    private fun copyCurrentResult() {
        val txt = answerResultText.text.toString().trim()
        if (txt.isNotEmpty()) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("EvaAI", txt))
            Toast.makeText(this, "تم نسخ النص بنجاح", Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleFreezeCamera() {
        isCameraFrozen = !isCameraFrozen
        if (isCameraFrozen) {
            isAutoRadarRunning = false
            btnRadarCapture.setScanning(false)
            freezeLabelText.text = "متابعة"
            freezeLabelText.setTextColor(Color.parseColor("#00E5FF"))
            statusBadgeText.text = "❄️ الشاشة مثبتة للقراءة"
        } else {
            freezeLabelText.text = "تثبيت"
            freezeLabelText.setTextColor(Color.WHITE)
            updateModeTabsUI()
        }
    }
// =========================================================================
    // 5. محرك الذكاء الاصطناعي (Gemini) + اللهجة السورية + صوت جيمناي الأنثوي
    // =========================================================================
    private fun processCapturedBitmap(bitmap: Bitmap, mode: Int, fromGallery: Boolean) {
        if (!canUseAttempt()) {
            runOnUiThread {
                showModernPaywallBottomSheet()
            }
            return
        }

        isProcessing = true
        lastCaptureTime = System.currentTimeMillis()

        runOnUiThread {
            if (mode == 0) {
                triggerQuickCaptureFeedback()
                tvResultTitle.text = "⚡ جاري الحل الفوري..."
            } else if (mode == 1) {
                tvResultTitle.text = "🎙️ مساعد الشرح يقرأ..."
                expandTopResultBox(true)
            } else {
                tvResultTitle.text = "📄 جاري تحليل ورقة الأتمتة..."
                expandTopResultBox(true)
            }
        }

        Thread {
            try {
                val base64Image = if (mode == 0) {
                    encodeBitmapToFastGrayscaleWebP(bitmap)
                } else {
                    encodeBitmapToHighQualityJpeg(bitmap)
                }
                val mimeType = if (mode == 0) "image/webp" else "image/jpeg"
                val prompt = buildSmartPrompt(mode)

                val responseText = callGeminiVisionApi(base64Image, mimeType, prompt, mode)
                if (responseText.isNotBlank()) {
                    consumeAttemptIfNeeded()
                    val cleanDisplay = responseText.replace("**", "").replace("###", "").trim()

                    runOnUiThread {
                        lastSpokenText = cleanDisplay
                        if (mode == 0) {
                            tvResultTitle.text = "⚡ الحل الفوري"
                            tvResultBody.text = cleanDisplay
                            expandTopResultBox(false)
                            if (!isMuted) {
                                speakFastDeviceVoice(cleanDisplay)
                            }
                        } else if (mode == 1) {
                            tvResultTitle.text = "🎙️ مساعد الشرح الذكي"
                            tvResultBody.text = cleanDisplay
                            expandTopResultBox(true)
                            if (!isMuted) {
                                speakWithGeminiFemaleVoice(cleanDisplay)
                            }
                        } else {
                            tvResultTitle.text = "📄 حل ورقة الأتمتة"
                            tvResultBody.text = cleanDisplay
                            expandTopResultBox(true)
                            showExamExportBottomSheet(cleanDisplay)
                            if (!isMuted) {
                                speakWithGeminiFemaleVoice("تم حل ورقة الأتمتة بالكامل، فيك تحفظها كملف بي دي إف أو صورة من القائمة.")
                            }
                        }
                        saveToLocalHistory(mode, cleanDisplay)
                    }
                } else {
                    runOnUiThread {
                        tvResultTitle.text = "⚠️ تعذر الحصول على رد"
                        tvResultBody.text = "تأكد من اتصال الإنترنت وحاول مرة ثانية."
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvResultTitle.text = "⚠️ خطأ في الاتصال"
                    tvResultBody.text = "صار في مشكلة بالشبكة، جرب تقرب الكاميرا وتعيد المحاولة."
                }
            } finally {
                isProcessing = false
            }
        }.start()
    }

    private fun buildSmartPrompt(mode: Int): String {
        return when (mode) {
            0 -> {
                "أجب على السؤال الموجود في الصورة بأقصى اختصار وسرعة ممكنة. " +
                "اكتب الجواب الصحيح النهائي فقط في سطر واحد أو كلمتين بدون أي مقدمات أو شرح أو رموز."
            }
            1 -> {
                "أنتِ رفيقة ومساعدة ذكية تشرح للمستخدم ما تراه الكاميرا باللهجة السورية العامية الحلوة والبسيطة والعفوية. " +
                "ابدئي بالجواب أو الفكرة الأساسية مباشرة، ثم اشرحي السبب أو المعلومة بجمل قصيرة ومفهومة كأنك تحكين مع شخص قدامك وجهاً لوجه بدون رسميات أو فصحى ثقيلة. " +
                "إذا كانت الورقة أو النص بلغة أجنبية مثل الإنجليزية، ترجمي الفكرة واشرحيها بالسوري العامي بشكل مختصر وممتع. " +
                "ممنوع استخدام أي رموز أو نجوم أو تعداد نقطي أو تنسيق، واستخدمي الفواصل والنقاط فقط ليبدو الكلام طبيعياً عند قراءته صوتياً."
            }
            else -> {
                "أنتِ معلمة خبيرة تحل ورقة الأسئلة والأتمتة بالكامل بدقة عالية. " +
                "رتّبي الإجابات حسب أرقام الأسئلة بوضوح: رقم السؤال ثم الإجابة الصحيحة مباشرة، مع توضيح مختصر جداً باللهجة السورية البسيطة إذا لزم الأمر. " +
                "ممنوع استخدام الرموز المعقدة أو النجوم، واجعلي التنسيق نظيفاً ومرتباً للطباعة في ملف PDF."
            }
        }
    }

    private fun encodeBitmapToFastGrayscaleWebP(src: Bitmap): String {
        val maxDim = 768
        val scale = if (src.width > maxDim || src.height > maxDim) {
            maxDim.toFloat() / maxOf(src.width, src.height)
        } else 1f
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)

        val grayBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(grayBmp)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        canvas.drawBitmap(scaled, 0f, 0f, paint)

        val out = ByteArrayOutputStream()
        @Suppress("DEPRECATION")
        grayBmp.compress(Bitmap.CompressFormat.WEBP, 65, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun encodeBitmapToHighQualityJpeg(src: Bitmap): String {
        val maxDim = 1400
        val scale = if (src.width > maxDim || src.height > maxDim) {
            maxDim.toFloat() / maxOf(src.width, src.height)
        } else 1f
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun callGeminiVisionApi(base64Img: String, mimeType: String, prompt: String, mode: Int): String {
        val model = if (mode == 0) "gemini-2.5-flash-lite" else "gemini-2.5-flash"
        val host = "generativelanguage.googleapis.com"
        val path = "/v1beta/models/$model:generateContent"

        val startIdx = currentKeyIndex.getAndIncrement() % apiKeys.size.coerceAtLeast(1)
        for (attempt in apiKeys.indices) {
            val key = apiKeys[(startIdx + attempt) % apiKeys.size]
            try {
                val url = URL("https://$host$path")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("x-goog-api-key", key)
                    setRequestProperty("Connection", "keep-alive")
                    connectTimeout = if (mode == 0) 8000 else 15000
                    readTimeout = if (mode == 0) 10000 else 35000
                    doOutput = true
                }

                val partsArr = JSONArray().apply {
                    put(JSONObject().put("text", prompt))
                    put(JSONObject().put("inline_data", JSONObject().apply {
                        put("mime_type", mimeType)
                        put("data", base64Img)
                    }))
                }

                val body = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().put("parts", partsArr)))
                    put("generationConfig", JSONObject().apply {
                        put("temperature", if (mode == 0) 0.1 else 0.45)
                        put("maxOutputTokens", if (mode == 0) 120 else 1400)
                    })
                }

                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

                if (conn.responseCode == 200) {
                    val resp = conn.inputStream.bufferedReader().readText()
                    val json = JSONObject(resp)
                    val candidates = json.optJSONArray("candidates")
                    if (candidates != null && candidates.length() > 0) {
                        val content = candidates.getJSONObject(0).optJSONObject("content")
                        val parts = content?.optJSONArray("parts")
                        if (parts != null && parts.length() > 0) {
                            return parts.getJSONObject(0).optString("text", "").trim()
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        return ""
    }

    // =========================================================================
    // 6. نظام الصوت المزدوج (صوت الهاتف السريع للحل الفوري + صوت جيمناي للشرح)
    // =========================================================================
    private fun speakFastDeviceVoice(rawText: String) {
        if (isMuted) return
        val clean = rawText.replace(Regex("[*#_•`~\[\]()]"), "").trim()
        if (clean.isEmpty()) return
        try {
            geminiMediaPlayer?.stop()
            geminiMediaPlayer?.release()
            geminiMediaPlayer = null
        } catch (_: Exception) {}

        tts?.setSpeechRate(1.22f)
        tts?.setPitch(1.08f)
        btnStopExplain.visibility = View.VISIBLE
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "EVA_FAST_TTS")
    }

    private fun speakWithGeminiFemaleVoice(rawText: String) {
        if (isMuted) return
        val cleanText = rawText
            .replace(Regex("[*#_•`~\[\]()]"), "")
            .replace("\n", "، ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isEmpty()) return

        runOnUiThread {
            btnStopExplain.visibility = View.VISIBLE
        }

        Thread {
            var played = false
            val startIdx = currentKeyIndex.getAndIncrement() % apiKeys.size.coerceAtLeast(1)
            for (i in apiKeys.indices) {
                val key = apiKeys[(startIdx + i) % apiKeys.size]
                try {
                    val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("x-goog-api-key", key)
                        connectTimeout = 12000
                        readTimeout = 25000
                        doOutput = true
                    }

                    val body = JSONObject().apply {
                        put("contents", JSONArray().put(JSONObject().apply {
                            put("parts", JSONArray().put(JSONObject().apply {
                                put("text", "اقرئي النص التالي بصوت بنت سورية دافئة وعفوية وبأسلوب شرح طبيعي وسلس: $cleanText")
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

                        val tempFile = File(cacheDir, "eva_gemini_voice.wav")
                        tempFile.writeBytes(wavBytes)

                        runOnUiThread {
                            try {
                                tts?.stop()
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
                    tts?.setSpeechRate(1.05f)
                    tts?.setPitch(1.06f)
                    tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "EVA_FALLBACK_TTS")
                }
            }
        }.start()
    }

    private fun stopAllSpeechAndFoldBox() {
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
            expandTopResultBox(false)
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
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (pcmData.size and 0xff).toByte(); header[41] = (pcmData.size shr 8 and 0xff).toByte()
        header[42] = (pcmData.size shr 16 and 0xff).toByte(); header[43] = (pcmData.size shr 24 and 0xff).toByte()
        return header + pcmData
    }

    // =========================================================================
    // 7. القوائم المنزلقة الحديثة (Modern Bottom Sheets) للسجل والإعدادات والدليل
    // =========================================================================
    private fun createModernBottomSheet(titleText: String, subtitleText: String): Triple<BottomSheetDialog, LinearLayout, ScrollView> {
        val dialog = BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(24))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F172A"))
                cornerRadii = floatArrayOf(dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), 0f, 0f, 0f, 0f)
                setStroke(dp(1), Color.parseColor("#1E293B"))
            }
        }

        // مقبض السحب العصري في الأعلى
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
        root.addView(handle)

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvTitle = TextView(this).apply {
            text = titleText
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        val tvSub = TextView(this).apply {
            text = subtitleText
            textSize = 12.5f
            setTextColor(Color.parseColor("#94A3B8"))
        }
        titleCol.addView(tvTitle)
        titleCol.addView(tvSub)

        val btnClose = TextView(this).apply {
            text = "✕"
            textSize = 16f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                shape = GradientDrawable.OVAL
            }
            setOnClickListener { dialog.dismiss() }
        }

        headerRow.addView(titleCol)
        headerRow.addView(btnClose)
        root.addView(headerRow)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(420))
            isVerticalScrollBarEnabled = false
        }
        val contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(contentContainer)
        root.addView(scroll)

        dialog.setContentView(root)
        return Triple(dialog, contentContainer, scroll)
    }

    private fun showModernHistoryBottomSheet() {
        val (dialog, container, _) = createModernBottomSheet(
            "📚 سجل الحلول والشروحات",
            "جميع الأسئلة والأوراق المحفوظة مرتبة من الأحدث للأقدم"
        )

        val prefs = getSharedPreferences("EvaAI_History", Context.MODE_PRIVATE)
        val rawList = prefs.getString("items_json", "[]") ?: "[]"
        val arr = try { JSONArray(rawList) } catch (_: Exception) { JSONArray() }

        if (arr.length() == 0) {
            val emptyTv = TextView(this).apply {
                text = "لا توجد حلول محفوظة بعد.\nوجّه الكاميرا نحو أي سؤال وستُحفظ الإجابة هنا تلقائياً."
                textSize = 14f
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(40), dp(16), dp(40))
            }
            container.addView(emptyTv)
        } else {
            val btnClearAll = TextView(this).apply {
                text = "🗑️ مسح السجل بالكامل"
                textSize = 13f
                setTextColor(Color.parseColor("#F87171"))
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(12)
                }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1E1B24"))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), Color.parseColor("#7F1D1D"))
                }
                setOnClickListener {
                    prefs.edit().putString("items_json", "[]").apply()
                    dialog.dismiss()
                    Toast.makeText(this@MainActivity, "تم مسح السجل", Toast.LENGTH_SHORT).show()
                }
            }
            container.addView(btnClearAll)

            for (i in arr.length() - 1 downTo 0) {
                val obj = arr.optJSONObject(i) ?: continue
                val modeBadge = obj.optString("mode", "⚡ حل فوري")
                val timeStr = obj.optString("time", "")
                val textBody = obj.optString("text", "")

                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#162032"))
                        cornerRadius = dp(18).toFloat()
                        setStroke(dp(1), Color.parseColor("#26354D"))
                    }
                }

                val topMeta = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val tvBadge = TextView(this).apply {
                    text = "$modeBadge  •  $timeStr"
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#38BDF8"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val btnCopyItem = TextView(this).apply {
                    text = "نسخ"
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#4ADE80"))
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#0F291E"))
                        cornerRadius = dp(10).toFloat()
                    }
                    setOnClickListener {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("EvaAI", textBody))
                        Toast.makeText(this@MainActivity, "تم النسخ للحافظة", Toast.LENGTH_SHORT).show()
                    }
                }
                topMeta.addView(tvBadge)
                topMeta.addView(btnCopyItem)

                val tvContent = TextView(this).apply {
                    text = textBody
                    textSize = 14f
                    setTextColor(Color.parseColor("#F1F5F9"))
                    setPadding(0, dp(8), 0, 0)
                }

                card.addView(topMeta)
                card.addView(tvContent)
                container.addView(card)
            }
        }
        dialog.show()
    }

    private fun showModernSettingsBottomSheet() {
        val (dialog, container, _) = createModernBottomSheet(
            "⚙️ الإعدادات واشتراك VIP",
            "إدارة حسابك، تفعيل العضوية المفتوحة، ودليل الاستخدام"
        )

        // بطاقة حالة الاشتراك وكود الجهاز
        val vipCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#162238"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#38BDF8"))
            }
        }

        val devId = getOrCreateDeviceCode()
        val isVip = checkVipActive()
        val statusText = if (isVip) "👑 عضوية VIP مفعّلة (استخدام غير محدود)" else "🎁 الباقة المجانية (${getRemainingFreeTries()} محاولات متبقية)"

        val tvStatus = TextView(this).apply {
            text = statusText
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (isVip) Color.parseColor("#FACC15") else Color.parseColor("#38BDF8"))
        }

        val devRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        val tvDevCode = TextView(this).apply {
            text = "كود جهازك: $devId"
            textSize = 14f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnCopyDev = TextView(this).apply {
            text = "نسخ الكود"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.BLACK)
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#38BDF8"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("DeviceID", devId))
                Toast.makeText(this@MainActivity, "تم نسخ كود الجهاز: $devId", Toast.LENGTH_SHORT).show()
            }
        }
        devRow.addView(tvDevCode)
        devRow.addView(btnCopyDev)

        val etCode = EditText(this).apply {
            hint = "أدخل كود التفعيل PRO-XXXX-XXXX"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            textSize = 14.5f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B1120"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
        }

        val btnActivate = TextView(this).apply {
            text = "✅ تفعيل اشتراك VIP الآن"
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#16A34A"))
                cornerRadius = dp(14).toFloat()
            }
            setOnClickListener {
                val input = etCode.text.toString().trim().uppercase()
                if (verifyAndSaveVipCode(devId, input)) {
                    Toast.makeText(this@MainActivity, "🎉 مبروك! تم تفعيل عضوية VIP لمدة 90 يوماً", Toast.LENGTH_LONG).show()
                    dialog.dismiss()
                } else {
                    Toast.makeText(this@MainActivity, "❌ كود التفعيل غير صحيح لهذا الجهاز", Toast.LENGTH_SHORT).show()
                }
            }
        }

        vipCard.addView(tvStatus)
        vipCard.addView(devRow)
        vipCard.addView(etCode)
        vipCard.addView(btnActivate)
        container.addView(vipCard)

        // زر دليل الاستخدام التفاعلي
        val btnGuide = TextView(this).apply {
            text = "📖 طريقة الاستخدام ومميزات Eva AI"
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
            setOnClickListener {
                dialog.dismiss()
                showModernGuideBottomSheet()
            }
        }
        container.addView(btnGuide)

        // زر التواصل مع بوت التفعيل
        val btnTelegram = TextView(this).apply {
            text = "💬 طلب كود VIP عبر تلغرام (@$telegramSalesUser)"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0C1E35"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#0284C7"))
            }
            setOnClickListener {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/$telegramSalesUser")))
                } catch (_: Exception) {}
            }
        }
        container.addView(btnTelegram)

        dialog.show()
    }

    private fun showModernGuideBottomSheet() {
        val (dialog, container, _) = createModernBottomSheet(
            "✨ اكتشف قدرات Eva AI",
            "دليل سريع لاستخدام الأوضاع الثلاثة بأعلى كفاءة"
        )

        val steps = listOf(
            Triple("⚡ 1. وضع الحل الفوري", "وجّه الكاميرا نحو أي سؤال أو مسألة؛ سيلتقطها الرادار السريع ويعطيك الإجابة الصحيحة فوراً وينتقل للسؤال التالي تلقائياً.", "#38BDF8"),
            Triple("🎙️ 2. مساعد الشرح الذكي", "رفيقك الشخصي! يشرح لك الحل أو أي شيء أمام الكاميرا باللهجة السورية البسيطة وبصوت طبيعي، ويترجم النصوص الأجنبية فوراً.", "#4ADE80"),
            Triple("📄 3. حل أوراق الأتمتة", "التقط صورة لورقة امتحان أو أسئلة متعددة، وسيقوم التطبيق بحلها كاملة وتجهيزها كملف PDF منسق أو صورة جاهزة للمشاركة.", "#FACC15"),
            Triple("❄️ 4. تجميد الشاشة والصوت", "استخدم زر التجميد لتثبيت صورة الورقة براحتك، وزر الإيقاف الأحمر في البوكس العلوي لإيقاف الشرح الصوتي بأي لحظة.", "#F472B6")
        )

        for ((title, desc, hexColor) in steps) {
            val itemCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#162032"))
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), Color.parseColor(hexColor))
                }
            }
            val tvH = TextView(this).apply {
                text = title
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(hexColor))
            }
            val tvB = TextView(this).apply {
                text = desc
                textSize = 13.5f
                setTextColor(Color.parseColor("#E2E8F0"))
                setPadding(0, dp(6), 0, 0)
            }
            itemCard.addView(tvH)
            itemCard.addView(tvB)
            container.addView(itemCard)
        }

        dialog.show()
    }
    // =========================================================================
    // 7. كلاس التحقق من شيفرة التفعيل (VIP 90 يوماً)
    // =========================================================================
    private fun verifyAndActivatePro(codeInput: String) {
        val cleanCode = codeInput.trim().uppercase()
        if (!cleanCode.startsWith("PRO-") || cleanCode.length != 14) {
            Toast.makeText(this, "صيغة الكود غير صحيحة (مثال: PRO-XXXX-XXXX)", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val raw = "$deviceId|90D|WESAM_EVA_AI_2026_PRO_SECRET"
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { "%02X".format(it) }
            val expected = "PRO-${hex.substring(0, 4)}-${hex.substring(4, 8)}"

            if (cleanCode == expected) {
                isProUser = true
                proExpiryTime = System.currentTimeMillis() + (90L * 24 * 60 * 60 * 1000)
                getSharedPreferences("EvaAIPrefs", Context.MODE_PRIVATE).edit()
                    .putBoolean("is_pro", true)
                    .putLong("pro_expiry", proExpiryTime)
                    .apply()
                updateProBadgeUI()
                Toast.makeText(this, "تم تفعيل اشتراك VIP لمدة 90 يوماً بنجاح! 🎉", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "كود التفعيل غير مطابق لهذا الجهاز!", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "حدث خطأ أثناء التحقق من الكود", Toast.LENGTH_SHORT).show()
        }
    }

    // =========================================================================
    // 8. سجل الإجابات الذكي (حفظ واسترجاع وعرض بستايل حديث)
    // =========================================================================
    private fun saveToHistory(modeTitle: String, answerText: String) {
        try {
            val prefs = getSharedPreferences("EvaAIHistory", Context.MODE_PRIVATE)
            val arr = JSONArray(prefs.getString("items", "[]"))
            val timeStr = SimpleDateFormat("yyyy/MM/dd - hh:mm a", Locale("ar")).format(Date())
            val obj = JSONObject().apply {
                put("mode", modeTitle)
                put("text", answerText)
                put("time", timeStr)
            }
            val newArr = JSONArray().apply { put(obj) }
            for (i in 0 until minOf(arr.length(), 49)) {
                newArr.put(arr.getJSONObject(i))
            }
            prefs.edit().putString("items", newArr.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun showModernHistorySheet() {
        val dialog = BottomSheetDialog(this)
        val container = LinearLayout(this).apply {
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
                setColor(Color.parseColor("#475569"))
                cornerRadius = dp(4).toFloat()
            }
        }
        container.addView(handle)

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
        }
        val titleTv = TextView(this).apply {
            text = "📚 سجل الإجابات والشروحات"
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val clearBtn = TextView(this).apply {
            text = "مسح الكل"
            textSize = 13f
            setTextColor(Color.parseColor("#F87171"))
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                getSharedPreferences("EvaAIHistory", Context.MODE_PRIVATE).edit().remove("items").apply()
                Toast.makeText(this@MainActivity, "تم مسح السجل بالكامل", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
        headerRow.addView(titleTv)
        headerRow.addView(clearBtn)
        container.addView(headerRow)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(420))
        }
        val listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val prefs = getSharedPreferences("EvaAIHistory", Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString("items", "[]"))
        if (arr.length() == 0) {
            listLayout.addView(TextView(this).apply {
                text = "لا توجد إجابات محفوظة بعد.
جرّب تصوير أي سؤال ليتم حفظه هنا تلقائياً!"
                textSize = 14.5f
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(48), dp(16), dp(48))
            })
        } else {
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val modeStr = item.optString("mode", "حل فوري")
                val ansStr = item.optString("text", "")
                val timeStr = item.optString("time", "")

                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(12)
                    }
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#1E293B"))
                        cornerRadius = dp(18).toFloat()
                        setStroke(dp(1), Color.parseColor("#334155"))
                    }
                }

                val metaTv = TextView(this).apply {
                    text = "$modeStr  •  $timeStr"
                    textSize = 12f
                    setTextColor(Color.parseColor("#38BDF8"))
                    typeface = Typeface.DEFAULT_BOLD
                }
                val bodyTv = TextView(this).apply {
                    text = ansStr
                    textSize = 14f
                    setTextColor(Color.parseColor("#F1F5F9"))
                    setPadding(0, dp(6), 0, dp(10))
                }
                val copyItemBtn = TextView(this).apply {
                    text = "📋 نسخ الإجابة"
                    textSize = 12.5f
                    setTextColor(Color.parseColor("#34D399"))
                    setOnClickListener {
                        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("EvaAI", ansStr))
                        Toast.makeText(this@MainActivity, "تم النسخ للحافظة", Toast.LENGTH_SHORT).show()
                    }
                }
                card.addView(metaTv)
                card.addView(bodyTv)
                card.addView(copyItemBtn)
                listLayout.addView(card)
            }
        }
        scroll.addView(listLayout)
        container.addView(scroll)

        dialog.setContentView(container)
        dialog.show()
    }

    // =========================================================================
    // 9. نافذة الإعدادات واشتراك VIP ودليل الاستخدام (Modern Bottom Sheet)
    // =========================================================================
    private fun showModernSettingsSheet() {
        val dialog = BottomSheetDialog(this)
        val container = LinearLayout(this).apply {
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
                setColor(Color.parseColor("#475569"))
                cornerRadius = dp(4).toFloat()
            }
        }
        container.addView(handle)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(480))
        }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // بطاقة حالة الحساب وكود الجهاز
        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#38BDF8"))
            }
        }
        val statusText = if (isProUser) {
            val daysLeft = maxOf(1L, (proExpiryTime - System.currentTimeMillis()) / (1000L * 60 * 60 * 24))
            "💎 حسابك: مشترك VIP (متبقي $daysLeft يوم)"
        } else {
            "🎁 حسابك: مجاني (المتبقي: $freeTrialsLeft من $MAX_FREE_TRIALS محاولات)"
        }
        statusCard.addView(TextView(this).apply {
            text = statusText
            textSize = 15f
            setTextColor(Color.parseColor("#FACC15"))
            typeface = Typeface.DEFAULT_BOLD
        })
        statusCard.addView(TextView(this).apply {
            text = "كود جهازك الفريد: $deviceId"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, dp(10))
        })
        val copyIdBtn = TextView(this).apply {
            text = "📋 نسخ كود الجهاز للتفعيل"
            textSize = 13.5f
            setTextColor(Color.BLACK)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#38BDF8"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("DeviceID", deviceId))
                Toast.makeText(this@MainActivity, "تم نسخ كود الجهاز: $deviceId", Toast.LENGTH_SHORT).show()
            }
        }
        statusCard.addView(copyIdBtn)
        content.addView(statusCard)

        // خانة إدخال شيفرة التفعيل
        val codeInput = EditText(this).apply {
            hint = "أدخل شيفرة التفعيل هنا (PRO-XXXX-XXXX)"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            textSize = 14.5f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B1120"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#475569"))
            }
        }
        val activateBtn = TextView(this).apply {
            text = "✨ تفعيل اشتراك VIP الآن"
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#10B981"))
                cornerRadius = dp(14).toFloat()
            }
            setOnClickListener {
                verifyAndActivatePro(codeInput.text.toString())
                dialog.dismiss()
            }
        }
        val tgOrderBtn = TextView(this).apply {
            text = "💬 طلب كود اشتراك ($remoteOfferTitle - $remoteOfferPrice)"
            textSize = 13.5f
            setTextColor(Color.parseColor("#38BDF8"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(16)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#38BDF8"))
            }
            setOnClickListener {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/$remoteSponsorUsername")))
                } catch (_: Exception) {}
            }
        }
        content.addView(codeInput)
        content.addView(activateBtn)
        content.addView(tgOrderBtn)

        // بطاقة دليل طريقة الاستخدام المبسطة
        val guideCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(18).toFloat()
            }
        }
        guideCard.addView(TextView(this).apply {
            text = "💡 كيف تستخدم Eva AI باحترافية؟"
            textSize = 15.5f
            setTextColor(Color.parseColor("#34D399"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        })
        guideCard.addView(TextView(this).apply {
            text = "⚡ وضع (حل فوري): وجّه الكاميرا نحو أي سؤال وسيتم حله ونطق الإجابة بسرعة البرق بمجرد الانتقال بين الأسئلة.

" +
                   "🎙️ وضع (مساعد الشرح): يشرح لك أي مسألة أو يترجم أي ورقة أجنبية باللهجة السورية الحلوة وبصوت بشري طبيعي. يمكنك إيقاف الشرح بأي لحظة من زر الإيقاف.

" +
                   "📄 وضع (ورقة أتمتة): صوّر صفحة أسئلة كاملة أو اخترها من الاستوديو ليحلها بالكامل ويحفظها لك في السجل.

" +
                   "❄️ زر التجميد: يثبّت صورة الكاميرا لتقرأ براحتك دون الحاجة لإمساك الهاتف موجهاً للورقة."
            textSize = 13.5f
            setTextColor(Color.parseColor("#E2E8F0"))
            setLineSpacing(dp(4).toFloat(), 1.1f)
        })
        content.addView(guideCard)

        // توقيع المبرمج الأنيق
        content.addView(TextView(this).apply {
            text = "تصميم وبرمجة: Wessam Hawa • Eva AI v2.5"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(4))
        })

        scroll.addView(content)
        container.addView(scroll)
        dialog.setContentView(container)
        dialog.show()
    }

    // =========================================================================
    // 10. تنظيف الموارد عند إغلاق التطبيق
    // =========================================================================
    override fun onDestroy() {
        super.onDestroy()
        try {
            geminiMediaPlayer?.stop()
            geminiMediaPlayer?.release()
        } catch (_: Exception) {}
        tts?.stop()
        tts?.shutdown()
        cameraExecutor.shutdown()
    }
}

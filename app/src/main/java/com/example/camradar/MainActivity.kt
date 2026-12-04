package com.example.camradar

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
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
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private val apiKeys = listOf(
        "AQ.Ab8RN6L1yBUUuk_kBOw5op0TlBKsHB-LAyGO0zi3sVLO8bFQJw",
        "AQ.Ab8RN6LdXP2o7IjVv3hefZEFW3TEMGu-1x-YgogI9_-Z4P92vw",
        "AQ.Ab8RN6IlZcLfz8V7ueyOhul1BFge_1LKzhJgrogRyOdDMnlcrA"
    )
    private var currentKeyIndex = 0

    private lateinit var viewFinder: PreviewView
    private lateinit var scanBoxView: InteractiveScanBox
    private lateinit var btnRadarCircle: RadarButtonView
    private lateinit var btnScanCircle: ScanButtonView
    private lateinit var btnGalleryCircle: GalleryButtonView
    private lateinit var btnHistoryIcon: HistoryIconView
    private lateinit var tvAnswer: TextView
    private lateinit var tvSpeed: TextView

    private var tts: TextToSpeech? = null
    private val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val networkExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var isRadarRunning = false
    private var isProcessingRequest = false
    private var lastFrameSignature = ""
    private var lastSolvedSignature = ""
    private var radarPulseAnimator: ObjectAnimator? = null

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            processGalleryImage(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setupModernGlassUI()

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ar")
                tts?.setSpeechRate(1.55f)
                tts?.speak("", TextToSpeech.QUEUE_FLUSH, null, "warmup")
            }
        }

        btnRadarCircle.setOnClickListener {
            isRadarRunning = !isRadarRunning
            btnRadarCircle.setActive(isRadarRunning)
            if (isRadarRunning) {
                lastSolvedSignature = ""
                startRadarPulse()
                startRadarLoop()
            } else {
                stopRadarPulse()
                scanBoxView.setBoxColor(Color.parseColor("#00E676"))
            }
        }

        btnScanCircle.setOnClickListener {
            animateScanClick()
            if (!isProcessingRequest) captureAndAnalyze(forceSend = true)
        }

        btnGalleryCircle.setOnClickListener {
            if (!isProcessingRequest) {
                pickImageLauncher.launch("image/*")
            }
        }

        btnHistoryIcon.setOnClickListener {
            showSavedHistoryDialog()
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 101)
        }
    }
        private fun setupModernGlassUI() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        viewFinder = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(viewFinder)

        scanBoxView = InteractiveScanBox(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(scanBoxView)

        val topCapsule = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(30, 24, 30, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#B8161B26"))
                cornerRadius = 46f
                setStroke(2, Color.parseColor("#44FFFFFF"))
            }
            elevation = 16f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            ).apply {
                setMargins(34, 70, 34, 0)
            }
        }

        btnHistoryIcon = HistoryIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(56, 56).apply { marginEnd = 16 }
        }

        val clockIcon = ClockIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(48, 48).apply { marginEnd = 10 }
        }
        tvSpeed = TextView(this).apply {
            text = "0.00s"
            setTextColor(Color.parseColor("#FFD54F"))
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
        }

        val divider = View(this).apply {
            setBackgroundColor(Color.parseColor("#33FFFFFF"))
            layoutParams = LinearLayout.LayoutParams(2, 54).apply {
                setMargins(20, 0, 20, 0)
            }
        }

        tvAnswer = TextView(this).apply {
            text = "جاهز للفحص"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            maxLines = 3
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val questionIcon = QuestionIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(48, 48).apply { marginStart = 12 }
        }

        topCapsule.addView(btnHistoryIcon)
        topCapsule.addView(clockIcon)
        topCapsule.addView(tvSpeed)
        topCapsule.addView(divider)
        topCapsule.addView(tvAnswer)
        topCapsule.addView(questionIcon)
        root.addView(topCapsule)

        val bottomControls = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                260,
                Gravity.BOTTOM
            ).apply { bottomMargin = 45 }
        }

        btnRadarCircle = RadarButtonView(this).apply {
            layoutParams = FrameLayout.LayoutParams(135, 135, Gravity.CENTER_VERTICAL or Gravity.START).apply {
                marginStart = 95
            }
        }

        btnScanCircle = ScanButtonView(this).apply {
            layoutParams = FrameLayout.LayoutParams(210, 210, Gravity.CENTER)
        }

        btnGalleryCircle = GalleryButtonView(this).apply {
            layoutParams = FrameLayout.LayoutParams(135, 135, Gravity.CENTER_VERTICAL or Gravity.END).apply {
                marginEnd = 95
            }
        }

        bottomControls.addView(btnRadarCircle)
        bottomControls.addView(btnScanCircle)
        bottomControls.addView(btnGalleryCircle)
        root.addView(bottomControls)

        setContentView(root)
    }

    private fun startRadarPulse() {
        radarPulseAnimator?.cancel()
        val scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.14f, 1f)
        val scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.14f, 1f)
        radarPulseAnimator = ObjectAnimator.ofPropertyValuesHolder(btnRadarCircle, scaleX, scaleY).apply {
            duration = 850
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

    private fun animateScanClick() {
        btnScanCircle.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90).withEndAction {
            btnScanCircle.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }.start()
    }
    private fun processGalleryImage(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri)
            val originalBitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()

            if (originalBitmap == null) {
                Toast.makeText(this, "تعذر قراءة الصورة", Toast.LENGTH_SHORT).show()
                return
            }

            val targetW = 480
            val targetH = (originalBitmap.height * (targetW.toFloat() / originalBitmap.width)).toInt().coerceAtLeast(60)
            val scaled = Bitmap.createScaledBitmap(originalBitmap, targetW, targetH, true)
            val highContrast = applyHighContrast(scaled)

            tvAnswer.text = "جارٍ تحليل الصورة..."
            sendToGeminiFast(highContrast, "GALLERY_" + System.currentTimeMillis(), sourceLabel = "استديو")
        } catch (e: Exception) {
            Toast.makeText(this, "خطأ في فتح الصورة", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startRadarLoop() {
        if (!isRadarRunning) return
        if (!isProcessingRequest) {
            captureAndAnalyze(forceSend = false)
        }
        mainHandler.postDelayed({ startRadarLoop() }, 250)
    }

    private fun captureAndAnalyze(forceSend: Boolean) {
        val fullBitmap = viewFinder.bitmap ?: return
        val cropped = cropScanBoxArea(fullBitmap)
        val currentSig = computeImageSignature(cropped)

        if (!forceSend) {
            if (isSameFrame(currentSig, lastFrameSignature)) return
            lastFrameSignature = currentSig
            if (isSameFrame(currentSig, lastSolvedSignature)) return
        }

        val inputImage = InputImage.fromBitmap(cropped, 0)
        textRecognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                val detected = visionText.text.trim()
                val hasQuestionMark = detected.contains("؟") || detected.contains("?")
                val hasContent = detected.length >= 4

                if (forceSend || hasQuestionMark || hasContent) {
                    sendToGeminiFast(cropped, currentSig, sourceLabel = "كاميرا")
                }
            }
            .addOnFailureListener {
                if (forceSend) sendToGeminiFast(cropped, currentSig, sourceLabel = "كاميرا")
            }
    }

    private fun cropScanBoxArea(source: Bitmap): Bitmap {
        val rect = scanBoxView.getNormalizedRect()
        val left = (source.width * rect.left).toInt().coerceIn(0, source.width - 50)
        val top = (source.height * rect.top).toInt().coerceIn(0, source.height - 50)
        val safeW = (source.width * rect.width()).toInt().coerceIn(50, source.width - left)
        val safeH = (source.height * rect.height()).toInt().coerceIn(50, source.height - top)

        val cropped = Bitmap.createBitmap(source, left, top, safeW, safeH)
        val targetW = 300
        val targetH = (safeH * (targetW.toFloat() / safeW)).toInt().coerceAtLeast(40)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        return applyHighContrast(scaled)
    }

    private fun applyHighContrast(src: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint()
        val cm = ColorMatrix(
            floatArrayOf(
                1.6f, 0f, 0f, 0f, -45f,
                0f, 1.6f, 0f, 0f, -45f,
                0f, 0f, 1.6f, 0f, -45f,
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
        val tiny = Bitmap.createScaledBitmap(bmp, 8, 8, false)
        val sb = StringBuilder()
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val pixel = tiny.getPixel(x, y)
                val lum = (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3
                sb.append(if (lum > 128) '1' else '0')
            }
        }
        return sb.toString()
    }

    private fun isSameFrame(sig1: String, sig2: String): Boolean {
        if (sig1.length != 64 || sig2.length != 64) return false
        var diff = 0
        for (i in 0 until 64) {
            if (sig1[i] != sig2[i]) diff++
        }
        return diff <= 5
    }
    private fun sendToGeminiFast(bitmap: Bitmap, signature: String, sourceLabel: String) {
        isProcessingRequest = true
        val startTime = System.currentTimeMillis()
        mainHandler.post {
            scanBoxView.setBoxColor(Color.parseColor("#FFD54F"))
            btnScanCircle.setScanning(true)
        }

        networkExecutor.execute {
            try {
                val stream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 35, stream)
                val base64Img = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)

                var responseText: String? = null
                var lastError = ""
                for (attempt in apiKeys.indices) {
                    val key = apiKeys[currentKeyIndex]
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
                    tts?.speak(cleanAns, TextToSpeech.QUEUE_FLUSH, null, "ans_id")
                    saveAnswerToStorage(cleanAns, sourceLabel, elapsedSec)

                    mainHandler.post {
                        isProcessingRequest = false
                        lastSolvedSignature = signature
                        scanBoxView.setBoxColor(Color.parseColor("#00E676"))
                        btnScanCircle.setScanning(false)
                        toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 60)

                        tvAnswer.text = cleanAns
                        tvSpeed.text = String.format(Locale.US, "%.2fs", elapsedSec)
                    }
                } else {
                    mainHandler.post {
                        isProcessingRequest = false
                        scanBoxView.setBoxColor(Color.parseColor("#FF5252"))
                        btnScanCircle.setScanning(false)
                        tvAnswer.text = lastError
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isProcessingRequest = false
                    scanBoxView.setBoxColor(Color.parseColor("#FF5252"))
                    btnScanCircle.setScanning(false)
                    tvAnswer.text = "خطأ شبكة"
                }
            }
        }
    }

    private fun callGeminiApi(apiKey: String, base64Image: String): String {
        val h2 = "generativelanguage" + ".googleapis.com"
        val path = "/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey"

        return try {
            val url = URL("https://$h2$path")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Connection", "keep-alive")
                connectTimeout = 8000
                readTimeout = 8000
                doOutput = true
            }

            val payload = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", "إذا كان في الصورة سؤال، اكتب الإجابة الصحيحة فقط بأقل كلمات ممكنة. إذا لم يوجد سؤال اكتب: لا يوجد سؤال."))
                        put(JSONObject().put("inlineData", JSONObject().apply {
                            put("mimeType", "image/jpeg")
                            put("data", base64Image)
                        }))
                    })
                }))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.0)
                    put("maxOutputTokens", 35)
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
    private fun saveAnswerToStorage(answer: String, source: String, speed: Double) {
        if (answer.contains("لا يوجد سؤال")) return
        val prefs = getSharedPreferences("CamRadarHistory", Context.MODE_PRIVATE)
        val existing = prefs.getString("records", "[]") ?: "[]"
        val array = JSONArray(existing)

        val timeStr = SimpleDateFormat("yyyy/MM/dd - hh:mm a", Locale("ar")).format(Date())
        val item = JSONObject().apply {
            put("answer", answer)
            put("source", source)
            put("time", timeStr)
            put("speed", String.format(Locale.US, "%.2fs", speed))
        }

        val updated = JSONArray()
        updated.put(item)
        for (i in 0 until minOf(array.length(), 49)) {
            updated.put(array.getJSONObject(i))
        }
        prefs.edit().putString("records", updated.toString()).apply()
    }

    private fun showSavedHistoryDialog() {
        val prefs = getSharedPreferences("CamRadarHistory", Context.MODE_PRIVATE)
        val array = JSONArray(prefs.getString("records", "[]") ?: "[]")

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 28, 36, 28)
            setBackgroundColor(Color.parseColor("#161B26"))
        }

        if (array.length() == 0) {
            container.addView(TextView(this).apply {
                text = "لا توجد إجابات محفوظة في السجل بعد."
                setTextColor(Color.LTGRAY)
                textSize = 16f
                gravity = Gravity.CENTER
                setPadding(0, 40, 0, 40)
            })
        } else {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val ansText = obj.getString("answer")
                val metaText = "${obj.getString("source")}  •  ${obj.getString("speed")}  •  ${obj.getString("time")}"

                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(24, 18, 24, 18)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#222A3A"))
                        cornerRadius = 24f
                        setStroke(1, Color.parseColor("#33FFFFFF"))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = 16 }
                    setOnClickListener {
                        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("Answer", ansText))
                        Toast.makeText(this@MainActivity, "تم نسخ الإجابة", Toast.LENGTH_SHORT).show()
                    }
                }

                card.addView(TextView(this).apply {
                    text = ansText
                    setTextColor(Color.parseColor("#00E676"))
                    textSize = 17f
                    setTypeface(null, Typeface.BOLD)
                })
                card.addView(TextView(this).apply {
                    text = metaText
                    setTextColor(Color.parseColor("#90A4AE"))
                    textSize = 12f
                    setPadding(0, 6, 0, 0)
                })
                container.addView(card)
            }
        }

        val scroll = ScrollView(this).apply { addView(container) }

        AlertDialog.Builder(this)
            .setTitle("سجل الإجابات المحفوظة (اضغط للنسخ)")
            .setView(scroll)
            .setPositiveButton("إغلاق", null)
            .setNeutralButton("مسح الكل") { _, _ ->
                prefs.edit().remove("records").apply()
                Toast.makeText(this, "تم مسح السجل", Toast.LENGTH_SHORT).show()
            }
            .show()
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
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview)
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
        radarPulseAnimator?.cancel()
        tts?.stop()
        tts?.shutdown()
        toneGen.release()
        networkExecutor.shutdown()
        super.onDestroy()
    }
    inner class InteractiveScanBox(context: android.content.Context) : View(context) {
        private var boxRect = RectF()
        private var initialized = false
        private var activeHandle = 0
        private var lastX = 0f
        private var lastY = 0f
        private var strokeColor = Color.parseColor("#00E676")

        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = strokeColor
        }
        private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }

        fun setBoxColor(color: Int) {
            strokeColor = color
            borderPaint.color = color
            invalidate()
        }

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
                val bh = h * 0.34f
                boxRect.set((w - bw) / 2f, (h - bh) / 2f, (w + bw) / 2f, (h + bh) / 2f)
                initialized = true
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawRoundRect(boxRect, 28f, 28f, borderPaint)
            val r = 14f
            canvas.drawCircle(boxRect.left, boxRect.top, r, handlePaint)
            canvas.drawCircle(boxRect.right, boxRect.top, r, handlePaint)
            canvas.drawCircle(boxRect.left, boxRect.bottom, r, handlePaint)
            canvas.drawCircle(boxRect.right, boxRect.bottom, r, handlePaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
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
                    val minSize = 160f

                    when (activeHandle) {
                        1 -> {
                            boxRect.left = (boxRect.left + dx).coerceIn(20f, boxRect.right - minSize)
                            boxRect.top = (boxRect.top + dy).coerceIn(180f, boxRect.bottom - minSize)
                        }
                        2 -> {
                            boxRect.right = (boxRect.right + dx).coerceIn(boxRect.left + minSize, width - 20f)
                            boxRect.top = (boxRect.top + dy).coerceIn(180f, boxRect.bottom - minSize)
                        }
                        3 -> {
                            boxRect.left = (boxRect.left + dx).coerceIn(20f, boxRect.right - minSize)
                            boxRect.bottom = (boxRect.bottom + dy).coerceIn(boxRect.top + minSize, height - 280f)
                        }
                        4 -> {
                            boxRect.right = (boxRect.right + dx).coerceIn(boxRect.left + minSize, width - 20f)
                            boxRect.bottom = (boxRect.bottom + dy).coerceIn(boxRect.top + minSize, height - 280f)
                        }
                        5 -> {
                            val newL = (boxRect.left + dx).coerceIn(20f, width - 20f - boxRect.width())
                            val newT = (boxRect.top + dy).coerceIn(180f, height - 280f - boxRect.height())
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

    inner class ClockIconView(context: android.content.Context) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#FFD54F")
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.38f
            canvas.drawCircle(cx, cy + 2f, r, p)
            canvas.drawLine(cx - 6f, cy - r - 3f, cx + 6f, cy - r - 3f, p)
            canvas.drawLine(cx, cy + 2f, cx, cy - r * 0.45f, p)
            canvas.drawLine(cx, cy + 2f, cx + r * 0.45f, cy + 4f, p)
        }
    }

    inner class QuestionIconView(context: android.content.Context) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            color = Color.parseColor("#64B5F6")
        }
        private val txtP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64B5F6")
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            canvas.drawCircle(cx, cy, width * 0.4f, p)
            canvas.drawText("؟", cx, cy + 10f, txtP)
        }
    }

    inner class HistoryIconView(context: android.content.Context) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#80CBC4")
        }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.36f
            canvas.drawRoundRect(cx - r, cy - r, cx + r, cy + r, 10f, 10f, p)
            canvas.drawLine(cx - r * 0.5f, cy - r * 0.35f, cx + r * 0.5f, cy - r * 0.35f, p)
            canvas.drawLine(cx - r * 0.5f, cy, cx + r * 0.5f, cy, p)
            canvas.drawLine(cx - r * 0.5f, cy + r * 0.35f, cx + r * 0.2f, cy + r * 0.35f, p)
        }
    }
    inner class ScanButtonView(context: android.content.Context) : View(context) {
        private var scanning = false
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#881E2433")
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 8f
        }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#82B1FF")
        }

        fun setScanning(active: Boolean) {
            scanning = active
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.44f

            ringPaint.shader = SweepGradient(
                cx, cy,
                if (scanning) intArrayOf(Color.parseColor("#FFD54F"), Color.parseColor("#00E676"), Color.parseColor("#FFD54F"))
                else intArrayOf(Color.parseColor("#64B5F6"), Color.parseColor("#B388FF"), Color.parseColor("#64B5F6")),
                null
            )
            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r, ringPaint)

            // زوايا مسح ذكية (AI Focus Brackets)
            val b = r * 0.42f
            val len = b * 0.48f
            canvas.drawLine(cx - b, cy - b, cx - b + len, cy - b, iconPaint)
            canvas.drawLine(cx - b, cy - b, cx - b, cy - b + len, iconPaint)
            canvas.drawLine(cx + b, cy - b, cx + b - len, cy - b, iconPaint)
            canvas.drawLine(cx + b, cy - b, cx + b, cy - b + len, iconPaint)
            canvas.drawLine(cx - b, cy + b, cx - b + len, cy + b, iconPaint)
            canvas.drawLine(cx - b, cy + b, cx - b, cy + b - len, iconPaint)
            canvas.drawLine(cx + b, cy + b, cx + b - len, cy + b, iconPaint)
            canvas.drawLine(cx + b, cy + b, cx + b, cy + b - len, iconPaint)

            // نجمة الذكاء الاصطناعي في المنتصف (AI Sparkle)
            val s = b * 0.52f
            val starPath = Path().apply {
                moveTo(cx, cy - s)
                quadTo(cx, cy, cx + s, cy)
                quadTo(cx, cy, cx, cy + s)
                quadTo(cx, cy, cx - s, cy)
                quadTo(cx, cy, cx, cy - s)
                close()
            }
            canvas.drawPath(starPath, starPaint)
        }
    }

    inner class RadarButtonView(context: android.content.Context) : View(context) {
        private var isActive = false
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
        }

        fun setActive(active: Boolean) {
            isActive = active
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.44f

            val mainColor = if (isActive) Color.parseColor("#00E676") else Color.parseColor("#B0BEC5")
            bgPaint.color = if (isActive) Color.parseColor("#4400E676") else Color.parseColor("#66263238")
            strokePaint.color = mainColor

            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r, strokePaint)
            canvas.drawCircle(cx, cy, r * 0.62f, strokePaint)
            canvas.drawCircle(cx, cy, r * 0.28f, strokePaint)
            canvas.drawLine(cx, cy, cx + r * 0.65f, cy - r * 0.45f, strokePaint)
        }
    }

    inner class GalleryButtonView(context: android.content.Context) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#66263238")
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.parseColor("#90CAF9")
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width * 0.44f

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


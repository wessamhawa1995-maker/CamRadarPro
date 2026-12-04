package com.example.camradar

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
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
import android.widget.TextView
import android.widget.Toast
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

        // مربع التصويب القابل للتحكم باللمس وتغيير الأبعاد بالإصبع
        scanBoxView = InteractiveScanBox(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(scanBoxView)

        // الكبسولة الزجاجية العلوية (نظام آيفون)
        val topCapsule = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(36, 26, 36, 26)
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
                setMargins(42, 75, 42, 0)
            }
        }

        // القسم الأيسر: أيقونة الساعة + الوقت
        val clockIcon = ClockIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(54, 54).apply { marginEnd = 14 }
        }
        tvSpeed = TextView(this).apply {
            text = "0.00s"
            setTextColor(Color.parseColor("#FFD54F"))
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
        }

        // خط فاصل عمودي زجاجي
        val divider = View(this).apply {
            setBackgroundColor(Color.parseColor("#33FFFFFF"))
            layoutParams = LinearLayout.LayoutParams(2, 56).apply {
                setMargins(26, 0, 26, 0)
            }
        }

        // القسم الأيمن: الجواب + أيقونة السؤال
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
            layoutParams = LinearLayout.LayoutParams(54, 54).apply { marginStart = 14 }
        }

        topCapsule.addView(clockIcon)
        topCapsule.addView(tvSpeed)
        topCapsule.addView(divider)
        topCapsule.addView(tvAnswer)
        topCapsule.addView(questionIcon)
        root.addView(topCapsule)

        // شريط الأزرار الدائرية في الأسفل
        val bottomControls = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                260,
                Gravity.BOTTOM
            ).apply { bottomMargin = 45 }
        }

        // زر فحص الآن الدائري الكبير في المنتصف
        btnScanCircle = ScanButtonView(this).apply {
            layoutParams = FrameLayout.LayoutParams(210, 210, Gravity.CENTER)
        }

        // زر الرادار الدائري الأصغر على اليسار
        btnRadarCircle = RadarButtonView(this).apply {
            layoutParams = FrameLayout.LayoutParams(135, 135, Gravity.CENTER_VERTICAL or Gravity.START).apply {
                marginStart = 110
            }
        }

        bottomControls.addView(btnRadarCircle)
        bottomControls.addView(btnScanCircle)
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
                    sendToGeminiFast(cropped, currentSig)
                }
            }
            .addOnFailureListener {
                if (forceSend) sendToGeminiFast(cropped, currentSig)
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

    private fun sendToGeminiFast(bitmap: Bitmap, signature: String) {
        isProcessingRequest = true
        val startTime = System.currentTimeMillis()
        mainHandler.post {
            scanBoxView.setBoxColor(Color.parseColor("#FFD54F"))
            btnScanCircle.setScanning(true)
        }

        networkExecutor.execute {
            try {
                val stream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 32, stream)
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
                        put(JSONObject().put("text", "اكتب الإجابة الصحيحة فقط بأقل كلمات ممكنة."))
                        put(JSONObject().put("inlineData", JSONObject().apply {
                            put("mimeType", "image/jpeg")
                            put("data", base64Image)
                        }))
                    })
                }))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.0)
                    put("maxOutputTokens", 25)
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
            strokeWidth = 6.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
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

            val lensR = r * 0.34f
            val lcx = cx - 4f
            val lcy = cy - 4f
            canvas.drawCircle(lcx, lcy, lensR, iconPaint)
            canvas.drawLine(lcx + lensR * 0.7f, lcy + lensR * 0.7f, cx + r * 0.42f, cy + r * 0.42f, iconPaint)

            val path = Path().apply {
                moveTo(lcx - lensR * 0.42f, lcy)
                lineTo(lcx - lensR * 0.1f, lcy + lensR * 0.35f)
                lineTo(lcx + lensR * 0.45f, lcy - lensR * 0.3f)
            }
            canvas.drawPath(path, iconPaint)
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
}


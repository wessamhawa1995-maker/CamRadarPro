package com.example.camradar

import android.Manifest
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
import android.view.View
import android.view.WindowManager
import android.widget.Button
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
import java.util.LinkedList
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val apiKeys = listOf(
        "AQ.Ab8RN6L1yBUUuk_kBOw5op0TlBKsHB-LAyGO0zi3sVLO8bFQJw",
        "AQ.Ab8RN6LdXP2o7IjVv3hefZEFW3TEMGu-1x-YgogI9_-Z4P92vw",
        "AQ.Ab8RN6IlZcLfz8V7ueyOhul1BFge_1LKzhJgrogRyOdDMnlcrA"
    )
    private var currentKeyIndex = 0

    private lateinit var viewFinder: PreviewView
    private lateinit var scanBox: View
    private lateinit var btnToggleRadar: Button
    private lateinit var btnManualScan: Button
    private lateinit var btnBoxPlus: Button
    private lateinit var btnBoxMinus: Button
    private lateinit var tvAnswer: TextView
    private lateinit var tvSpeed: TextView
    private lateinit var tvHistory: TextView

    private var tts: TextToSpeech? = null
    private val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val networkExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var isRadarRunning = false
    private var isProcessingRequest = false
    private var lastFrameSignature = ""
    private var lastSolvedSignature = ""
    private val historyList = LinkedList<String>()

    private var boxWidthRatio = 0.85f
    private var boxHeightRatio = 0.35f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setupProgrammaticUI()
        updateBoxBorder(Color.WHITE)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ar")
                tts?.setSpeechRate(1.25f)
            }
        }

        btnToggleRadar.setOnClickListener {
            isRadarRunning = !isRadarRunning
            if (isRadarRunning) {
                btnToggleRadar.text = "⏹ إيقاف الرادار"
                btnToggleRadar.setBackgroundColor(Color.parseColor("#B71C1C"))
                lastSolvedSignature = ""
                startRadarLoop()
            } else {
                btnToggleRadar.text = "▶ تشغيل الرادار (4x/ث)"
                btnToggleRadar.setBackgroundColor(Color.parseColor("#1B5E20"))
                updateBoxBorder(Color.WHITE)
            }
        }

        btnManualScan.setOnClickListener {
            if (!isProcessingRequest) captureAndAnalyze(forceSend = true)
        }

        btnBoxPlus.setOnClickListener { resizeScanBox(0.08f, 0.06f) }
        btnBoxMinus.setOnClickListener { resizeScanBox(-0.08f, -0.06f) }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 101)
        }
    }

    private fun setupProgrammaticUI() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        viewFinder = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(viewFinder)

        val dm = resources.displayMetrics
        scanBox = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                (dm.widthPixels * boxWidthRatio).toInt(),
                (dm.heightPixels * boxHeightRatio).toInt(),
                Gravity.CENTER
            )
        }
        root.addView(scanBox)

        val topPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 20)
            setBackgroundColor(Color.parseColor("#CC000000"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }

        val answerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        tvAnswer = TextView(this).apply {
            text = "الرادار جاهز..."
            setTextColor(Color.parseColor("#00E676"))
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        tvSpeed = TextView(this).apply {
            text = "0.00s"
            setTextColor(Color.parseColor("#FFD600"))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(16, 0, 0, 0)
        }

        answerRow.addView(tvAnswer)
        answerRow.addView(tvSpeed)

        tvHistory = TextView(this).apply {
            text = "السجل: لا يوجد إجابات بعد"
            setTextColor(Color.parseColor("#BDBDBD"))
            textSize = 13f
            maxLines = 5
            setPadding(0, 12, 0, 0)
        }

        topPanel.addView(answerRow)
        topPanel.addView(tvHistory)
        root.addView(topPanel)

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(20, 20, 20, 28)
            setBackgroundColor(Color.parseColor("#AA000000"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }

        btnToggleRadar = Button(this).apply {
            text = "▶ تشغيل الرادار (4x/ث)"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1B5E20"))
            layoutParams = LinearLayout.LayoutParams(0, 125, 1f)
        }

        btnManualScan = Button(this).apply {
            text = "فحص الآن"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#0D47A1"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, 125).apply {
                marginStart = 12
            }
        }

        btnBoxMinus = Button(this).apply {
            text = "-"
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#333333"))
            layoutParams = LinearLayout.LayoutParams(105, 125).apply { marginStart = 12 }
        }

        btnBoxPlus = Button(this).apply {
            text = "+"
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#333333"))
            layoutParams = LinearLayout.LayoutParams(105, 125).apply { marginStart = 8 }
        }

        bottomBar.addView(btnToggleRadar)
        bottomBar.addView(btnManualScan)
        bottomBar.addView(btnBoxMinus)
        bottomBar.addView(btnBoxPlus)
        root.addView(bottomBar)

        setContentView(root)
    }

    private fun resizeScanBox(dw: Float, dh: Float) {
        boxWidthRatio = (boxWidthRatio + dw).coerceIn(0.45f, 0.96f)
        boxHeightRatio = (boxHeightRatio + dh).coerceIn(0.18f, 0.70f)
        val params = scanBox.layoutParams
        params.width = (viewFinder.width * boxWidthRatio).toInt()
        params.height = (viewFinder.height * boxHeightRatio).toInt()
        scanBox.layoutParams = params
    }

    private fun updateBoxBorder(color: Int) {
        val drawable = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke(6, color)
            cornerRadius = 18f
        }
        scanBox.background = drawable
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
                val hasContent = detected.length >= 2

                if (forceSend || hasQuestionMark || hasContent) {
                    sendToGeminiFast(cropped, currentSig)
                }
            }
            .addOnFailureListener {
                if (forceSend) sendToGeminiFast(cropped, currentSig)
            }
    }

    private fun cropScanBoxArea(source: Bitmap): Bitmap {
        val boxW = (source.width * boxWidthRatio).toInt().coerceAtLeast(50)
        val boxH = (source.height * boxHeightRatio).toInt().coerceAtLeast(50)
        val left = ((source.width - boxW) / 2).coerceAtLeast(0)
        val top = ((source.height - boxH) / 2).coerceAtLeast(0)
        val safeW = boxW.coerceAtMost(source.width - left)
        val safeH = boxH.coerceAtMost(source.height - top)

        val cropped = Bitmap.createBitmap(source, left, top, safeW, safeH)
        val targetW = 480
        val targetH = (safeH * (targetW.toFloat() / safeW)).toInt().coerceAtLeast(50)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        return applyHighContrast(scaled)
    }

    private fun applyHighContrast(src: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint()
        val cm = ColorMatrix(
            floatArrayOf(
                1.5f, 0f, 0f, 0f, -40f,
                0f, 1.5f, 0f, 0f, -40f,
                0f, 0f, 1.5f, 0f, -40f,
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
        mainHandler.post { updateBoxBorder(Color.YELLOW) }

        networkExecutor.execute {
            try {
                val stream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 55, stream)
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
                mainHandler.post {
                    isProcessingRequest = false
                    if (!responseText.isNullOrBlank()) {
                        lastSolvedSignature = signature
                        updateBoxBorder(Color.parseColor("#00E676"))
                        toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 80)

                        val cleanAns = responseText.trim()
                        tvAnswer.text = cleanAns
                        tvSpeed.text = String.format(Locale.US, "%.2fs", elapsedSec)
                        addToHistory(cleanAns)

                        tts?.speak(cleanAns, TextToSpeech.QUEUE_FLUSH, null, "ans_id")
                    } else {
                        updateBoxBorder(Color.RED)
                        tvAnswer.text = lastError
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isProcessingRequest = false
                    updateBoxBorder(Color.RED)
                    tvAnswer.text = "خطأ: ${e.message}"
                }
            }
        }
    }
    private fun callGeminiApi(apiKey: String, base64Image: String): String {
        val h1 = "aiplatform" + ".googleapis.com"
        val h2 = "generativelanguage" + ".googleapis.com"
        val targets = listOf(
            Pair(h1, "/v1/publishers/google/models/gemini-2.5-flash:generateContent?key=$apiKey"),
            Pair(h1, "/v1/publishers/google/models/gemini-2.0-flash:generateContent?key=$apiKey"),
            Pair(h2, "/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
        )

        var lastErrorMsg = ""
        for ((host, path) in targets) {
            try {
                val url = URL("https://$host$path")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    connectTimeout = 5000
                    readTimeout = 5000
                    doOutput = true
                }

                val payload = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().apply {
                            put(JSONObject().put("text", "اقرأ السؤال واكتب الإجابة الصحيحة الكاملة باختصار شديد بدون شرح."))
                            put(JSONObject().put("inlineData", JSONObject().apply {
                                put("mimeType", "image/jpeg")
                                put("data", base64Image)
                            }))
                        })
                    }))
                    put("generationConfig", JSONObject().apply {
                        put("temperature", 0.0)
                        put("maxOutputTokens", 45)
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
                    return "OK:$ans"
                } else {
                    val errStream = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                    val msg = try {
                        JSONObject(errStream).getJSONObject("error").getString("message")
                    } catch (e: Exception) {
                        "HTTP $code"
                    }
                    lastErrorMsg = "[$code] $msg"
                }
            } catch (e: Exception) {
                lastErrorMsg = e.javaClass.simpleName
            }
        }
        return lastErrorMsg
    }

    private fun addToHistory(answer: String) {
        historyList.addFirst("• $answer")
        if (historyList.size > 5) historyList.removeLast()
        tvHistory.text = historyList.joinToString("\n")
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
        tts?.stop()
        tts?.shutdown()
        toneGen.release()
        networkExecutor.shutdown()
        super.onDestroy()
    }
}


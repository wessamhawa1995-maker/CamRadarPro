package com.example.camradar

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.view.Gravity
import android.view.View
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
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private val apiKey = "AQ.Ab8RN6I-E-an5-lWsGe5ctI" + "pgeRtX_C8dHRu4gc61lyZzlFeBg"

    private lateinit var previewView: PreviewView
    private lateinit var answerTextView: TextView
    private lateinit var statusTextView: TextView
    private lateinit var analyzeBtn: Button
    private lateinit var tts: TextToSpeech

    private var isTtsReady = false
    private var isProcessing = false
    private val uiScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )

        tts = TextToSpeech(this, this)
        setupProUI()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 101)
        }
    }

    private fun setupProUI() {
        val rootLayout = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        previewView = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        rootLayout.addView(previewView)

        val bottomContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        analyzeBtn = Button(this).apply {
            text = "⚡ تحليل الشاشة الآن"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(55, 26, 55, 26)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60066FF"))
                cornerRadius = 60f
                setStroke(3, Color.parseColor("#99FFFFFF"))
            }
            setOnClickListener { captureAndAnalyze() }
        }

        val btnParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 24
        }
        bottomContainer.addView(analyzeBtn, btnParams)

        val bottomCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(40, 32, 40, 42)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E612141C"))
                cornerRadii = floatArrayOf(55f, 55f, 55f, 55f, 0f, 0f, 0f, 0f)
                setStroke(2, Color.parseColor("#33FFFFFF"))
            }
        }

        answerTextView = TextView(this).apply {
            text = "وجّه الكاميرا واضغط تحليل"
            setTextColor(Color.parseColor("#00E676"))
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

        statusTextView = TextView(this).apply {
            text = "جاهز للعمل"
            setTextColor(Color.parseColor("#B0BEC5"))
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 0)
        }

        bottomCard.addView(answerTextView)
        bottomCard.addView(statusTextView)

        val cardParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        bottomContainer.addView(bottomCard, cardParams)

        val containerParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM
        }
        rootLayout.addView(bottomContainer, containerParams)

        setContentView(rootLayout)
    }
    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview)
            } catch (e: Exception) {
                statusTextView.text = "خطأ في تشغيل الكاميرا: ${e.message}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun captureAndAnalyze() {
        if (isProcessing) return
        val bitmap = previewView.bitmap ?: return

        isProcessing = true
        val startTime = System.currentTimeMillis()
        statusTextView.text = "⚡ جاري قراءة السؤال..."
        analyzeBtn.alpha = 0.6f

        uiScope.launch(Dispatchers.IO) {
            try {
                val scaled = Bitmap.createScaledBitmap(bitmap, 450, (450 * bitmap.height / bitmap.width), true)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 55, out)
                val base64Img = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)

                val prompt = "اقرأ السؤال والخيارات في الصورة، واكتب نص الإجابة الصحيحة الكاملة فقط بدون أرقام وبدون أي شرح أو مقدمات."
                val host = "generativelanguage" + ".googleapis.com"
                val url = URL("https://$host/v1beta/models/gemini-3.5-flash-lite:generateContent")

                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("x-goog-api-key", apiKey)
                    doOutput = true
                    connectTimeout = 12000
                    readTimeout = 12000
                }

                val jsonBody = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().put("text", prompt))
                            put(JSONObject().put("inline_data", JSONObject().apply {
                                put("mime_type", "image/jpeg")
                                put("data", base64Img)
                            }))
                        })
                    }))
                    put("generationConfig", JSONObject().put("maxOutputTokens", 40))
                }

                conn.outputStream.use { it.write(jsonBody.toString().toByteArray()) }

                val responseCode = conn.responseCode
                val responseText = if (responseCode == 200) {
                    conn.inputStream.bufferedReader().readText()
                } else {
                    conn.errorStream?.bufferedReader()?.readText() ?: "Error $responseCode"
                }

                val elapsed = String.format(Locale.US, "%.2f", (System.currentTimeMillis() - startTime) / 1000.0)

                withContext(Dispatchers.Main) {
                    if (responseCode == 200) {
                        val reply = JSONObject(responseText)
                            .getJSONArray("candidates").getJSONObject(0)
                            .getJSONObject("content").getJSONArray("parts")
                            .getJSONObject(0).getString("text").trim()

                        answerTextView.text = reply
                        statusTextView.text = "✅ تم الحل في $elapsed ثانية"
                        speakFullAnswer(reply)
                    } else {
                        statusTextView.text = "❌ خطأ سيرفر ($responseCode)"
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    statusTextView.text = "❌ خطأ اتصال: ${e.message}"
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isProcessing = false
                    analyzeBtn.alpha = 1.0f
                }
            }
        }
    }

    private fun speakFullAnswer(text: String) {
        if (isTtsReady) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ansId")
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts.setLanguage(Locale("ar"))
            tts.setSpeechRate(1.2f)
            isTtsReady = (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            Toast.makeText(this, "يجب منح إذن الكاميرا ليعمل التطبيق", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        tts.stop()
        tts.shutdown()
        uiScope.cancel()
        super.onDestroy()
    }
}

    

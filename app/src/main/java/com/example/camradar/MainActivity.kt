    private fun captureAndAnalyze() {
        if (isProcessing) return
        val bitmap = previewView.bitmap ?: return

        isProcessing = true
        val startTime = System.currentTimeMillis()
        statusTextView.text = "⚡ جاري قراءة السؤال..."
        analyzeBtn.alpha = 0.6f

        uiScope.launch(Dispatchers.IO) {
            try {
                // تصغير الصورة إلى 450 بكسل لسرعة إرسال فائقة وتجنب الـ Timeout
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
                    connectTimeout = 12000 // رفع مهلة الاتصال إلى 12 ثانية
                    readTimeout = 12000    // رفع مهلة القراءة إلى 12 ثانية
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

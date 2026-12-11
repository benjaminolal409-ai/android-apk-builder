package com.example.sampleapp

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import kotlinx.coroutines.*
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

class CoolKeyboardService : InputMethodService() {

    private var isPasswordField = false
    private var aiJob: Job? = null
    private var currentTheme = 0
    private var speech: SpeechRecognizer? = null

    // PASTE YOUR NEW GROQ KEY HERE (Keep the word Bearer and the quotes)
    private val GROQ_API_KEY = "Bearer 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"

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://api.groq.com/openai/v1/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()
    private val groqApi = retrofit.create(GroqApi::class.java)

    override fun onCreateInputView(): View {
        val view = layoutInflater.inflate(R.layout.keyboard_cool_ui, null)
        setupKeys(view)
        applyTheme(view)
        return view
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        val v = attribute?.inputType?.and(EditorInfo.TYPE_MASK_VARIATION)
        isPasswordField = v == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD ||
                          v == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
    }

    private fun setupKeys(view: View) {
        val map = mapOf(
            R.id.btn_q to "q", R.id.btn_w to "w", R.id.btn_e to "e", R.id.btn_r to "r",
            R.id.btn_t to "t", R.id.btn_y to "y", R.id.btn_u to "u", R.id.btn_i to "i",
            R.id.btn_o to "o", R.id.btn_p to "p", R.id.btn_a to "a", R.id.btn_s to "s",
            R.id.btn_d to "d", R.id.btn_f to "f", R.id.btn_g to "g", R.id.btn_h to "h",
            R.id.btn_j to "j", R.id.btn_k to "k", R.id.btn_l to "l"
        )
        map.forEach { (id, ch) -> view.findViewById<Button>(id).setOnClickListener { typeChar(ch) } }

        view.findViewById<Button>(R.id.btn_space).setOnClickListener { typeChar(" ") }
        view.findViewById<Button>(R.id.btn_enter).setOnClickListener {
            playHaptics()
            currentInputConnection.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_ENTER))
        }
        view.findViewById<Button>(R.id.btn_delete).setOnClickListener {
            playHaptics(); currentInputConnection.deleteSurroundingText(1, 0)
        }
        view.findViewById<Button>(R.id.btn_shift).setOnClickListener { playHaptics() }

        view.findViewById<Button>(R.id.btn_ai_reply).setOnClickListener {
            triggerAI("Give exactly ONE short, cool, clever reply to this text: '")
        }
        view.findViewById<Button>(R.id.btn_ai_email).setOnClickListener {
            triggerAI("Write a 2-sentence professional email about: '")
        }
        view.findViewById<Button>(R.id.btn_ai_translate).setOnClickListener {
            triggerAI("Translate this text to Spanish: '")
        }
        view.findViewById<Button>(R.id.btn_voice).setOnClickListener { startVoice() }
        view.findViewById<Button>(R.id.btn_clipboard).setOnClickListener {
            playHaptics()
            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val t = cb.primaryClip?.getItemAt(0)?.text?.toString()
            if (!t.isNullOrEmpty()) currentInputConnection.commitText(t, 1)
            else Toast.makeText(this, "Clipboard empty", Toast.LENGTH_SHORT).show()
        }
        view.findViewById<Button>(R.id.btn_emoji).setOnClickListener {
            playHaptics(); currentInputConnection.commitText("😀", 1)
        }
        view.findViewById<Button>(R.id.btn_theme).setOnClickListener {
            playHaptics(); currentTheme = if (currentTheme == 0) 1 else 0; applyTheme(view)
        }
    }

    private fun typeChar(c: String) { playHaptics(); currentInputConnection.commitText(c, 1) }

    private fun playHaptics() {
        val vib = getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            vib.vibrate(VibrationEffect.createOneShot(15, 40)) else vib.vibrate(15)
        (getSystemService(AUDIO_SERVICE) as AudioManager)
            .playSoundEffect(AudioManager.FX_KEY_CLICK, 0.3f)
    }

    private fun applyTheme(view: View) {
        view.findViewById<LinearLayout>(R.id.main_keyboard_layout)
            .setBackgroundColor(if (currentTheme == 0) 0xFF121212.toInt() else 0xFF0A192F.toInt())
    }

    private fun startVoice() {
        playHaptics()
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Voice not available", Toast.LENGTH_SHORT).show(); return
        }
        speech?.destroy()
        speech = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    Toast.makeText(this@CoolKeyboardService, "Voice error", Toast.LENGTH_SHORT).show()
                }
                override fun onPartialResults(r: Bundle?) {}
                override fun onEvent(e: Int, d: Bundle?) {}
                override fun onResults(r: Bundle?) {
                    val txt = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                    if (txt.isNotBlank()) currentInputConnection.commitText(txt + " ", 1)
                }
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak now...")
            })
        }
    }

    private fun triggerAI(promptStart: String) {
        if (isPasswordField) { Toast.makeText(this, "AI off in password fields", Toast.LENGTH_SHORT).show(); return }
        val ctx = currentInputConnection.getTextBeforeCursor(120, 0)?.toString() ?: ""
        if (ctx.isBlank()) { Toast.makeText(this, "Type something first", Toast.LENGTH_SHORT).show(); return }
        showSuggestion("✨ AI thinking...", false)
        aiJob?.cancel()
        aiJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                val req = GroqRequest("llama-3.1-8b-instant",
                    listOf(Msg("user", promptStart + ctx + "'. Output ONLY the result.")), 120)
                val res = groqApi.chat(GROQ_API_KEY, req)
                val out = res.choices.firstOrNull()?.message?.content?.trim() ?: "No response"
                withContext(Dispatchers.Main) { showSuggestion(out, true) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { showSuggestion("AI error / no net", false) }
            }
        }
    }

    private fun showSuggestion(text: String, clickable: Boolean) {
        val bar = currentInputView?.findViewById<LinearLayout>(R.id.suggestion_bar) ?: return
        bar.removeAllViews()
        val b = Button(this).apply {
            this.text = text; setTextColor(0xFF00E5FF.toInt()); setBackgroundColor(0xFF121212.toInt())
            if (clickable) setOnClickListener {
                currentInputConnection.commitText(text + " ", 1); bar.removeAllViews()
            }
        }
        bar.addView(b)
    }

    override fun onDestroy() { super.onDestroy(); aiJob?.cancel(); speech?.destroy() }
}

data class GroqRequest(val model: String, val messages: List<Msg>, val max_tokens: Int)
data class Msg(val role: String, val content: String)
data class GroqResponse(val choices: List<Choice>)
data class Choice(val message: Msg)
interface GroqApi {
    @POST("chat/completions")
    suspend fun chat(@Header("Authorization") auth: String, @Body req: GroqRequest): GroqResponse
}

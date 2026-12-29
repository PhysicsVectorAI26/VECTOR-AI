package com.naomi.assistant

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

class Speaker(context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingOnDone: (() -> Unit)? = null
    private var activeUtteranceId: String? = null
    private var ready = false
    private lateinit var tts: TextToSpeech

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts.setSpeechRate(0.92f)
                tts.setPitch(0.88f)
                pickVoice()
                ready = true
            }
        }

        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                finish(utteranceId)
            }

            @Deprecated("Deprecated in API 21")
            override fun onError(utteranceId: String?) {
                finish(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                finish(utteranceId)
            }
        })
    }

    private fun finish(id: String?) {
        if (id == null) return
        mainHandler.post {
            if (activeUtteranceId == id) {
                activeUtteranceId = null
                val callback = pendingOnDone
                pendingOnDone = null
                callback?.invoke()
            }
        }
    }

    private fun pickVoice() {
        val voices = tts.voices?.filter {
            !it.isNetworkConnectionRequired && it.locale.language == "en"
        } ?: emptyList()

        fun maleScore(voice: Voice): Int {
            val name = voice.name.lowercase(Locale.ROOT)

            val male = listOf("male", "m-local", "en-us-x-iom", "en-gb-x-rjs")
                .any { name.contains(it) }

            val female = listOf("female", "f-local", "sfg", "sfc")
                .any { name.contains(it) }

            if (female) return -10000

            val localeBonus = when (voice.locale.country.uppercase(Locale.ROOT)) {
                "IN" -> 300
                "GB" -> 200
                "US" -> 100
                else -> 0
            }

            return voice.quality + localeBonus + if (male) 1000 else 0
        }

        val best = voices.maxByOrNull { maleScore(it) }

        if (best != null) {
            tts.voice = best
            android.util.Log.d(
                "VECTOR",
                "Selected English voice: ${best.name}, quality=${best.quality}"
            )
        } else {
            tts.language = Locale("en", "IN")
            android.util.Log.d("VECTOR", "Using default English India voice")
        }
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (!ready || text.isBlank()) {
            onDone?.let { mainHandler.post(it) }
            return
        }

        val id = "vector-${System.nanoTime()}"
        activeUtteranceId = id
        pendingOnDone = onDone
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun stop() {
        activeUtteranceId = null
        pendingOnDone = null
        if (::tts.isInitialized) tts.stop()
    }

    fun shutdown() {
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
    }
}

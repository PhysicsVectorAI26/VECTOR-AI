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
    private var ready = false

    private val tts = TextToSpeech(context) { status ->
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            tts.setSpeechRate(0.92f)
            tts.setPitch(0.88f)
            pickVoice()
        }
    }.also {
        it.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                pendingOnDone?.let { cb ->
                    pendingOnDone = null
                    mainHandler.post(cb)
                }
            }
            @Deprecated("deprecated in API 21")
            override fun onError(utteranceId: String?) { pendingOnDone = null }
            override fun onError(utteranceId: String?, errorCode: Int) { pendingOnDone = null }
        })
    }

    private fun pickVoice() {
        val voices = tts.voices?.filter {
            !it.isNetworkConnectionRequired && it.locale.language == "en"
        } ?: emptyList()

        fun maleScore(v: Voice): Int {
            val name = v.name.lowercase(Locale.ROOT)
            val male = listOf("male", "m-local", "en-us-x-iom", "en-gb-x-rjs")
                .any { name.contains(it) }
            val female = listOf("female", "f-local", "sfg", "sfc")
                .any { name.contains(it) }
            if (female) return -10000
            val localeBonus = when (v.locale.country.uppercase(Locale.ROOT)) {
                "IN" -> 300
                "GB" -> 200
                "US" -> 100
                else -> 0
            }
            return v.quality + localeBonus + if (male) 1000 else 0
        }

        val best = voices.maxByOrNull { maleScore(it) }
        if (best != null) {
            tts.voice = best
            android.util.Log.d("VECTOR", "Selected English voice: ${best.name}, quality=${best.quality}")
        } else {
            tts.language = Locale("en", "IN")
            android.util.Log.d("VECTOR", "No offline English voice found; using en-IN default")
        }
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (!ready || text.isBlank()) {
            onDone?.let { mainHandler.post(it) }
            return
        }
        pendingOnDone = onDone
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vector-utterance")
    }

    fun stop() {
        pendingOnDone = null
        tts.stop()
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}

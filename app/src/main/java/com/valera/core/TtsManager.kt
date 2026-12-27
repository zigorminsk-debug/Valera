package com.valera.core

import android.content.Context
import com.valera.Config
import com.valera.ValeraState
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Human-like voice output.
 * Priority: Google TTS (WaveNet/Neural2) -> ElevenLabs -> on-device Android TTS.
 */
class TtsManager(private val context: Context) {
    private var androidTts: TextToSpeech? = null
    private var androidReady = false
    private val mutex = Mutex()

    init {
        androidTts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                androidTts?.language = Locale("ru", "RU")
                androidTts?.setPitch(1.0f)
                androidTts?.setSpeechRate(1.0f)
                androidReady = true
            }
        }
    }

    suspend fun speak(text: String) {
        if (text.isBlank()) return
        mutex.withLock {
            when {
                Config.googleTtsApiKey.isNotBlank() -> fetchAndPlay(text, ::speakGoogle)
                Config.elevenLabsApiKey.isNotBlank() -> fetchAndPlay(text, ::speakElevenLabs)
                androidReady -> speakAndroid(text)
                else -> ValeraState.log("Нет доступного движка TTS (добавьте ключ в настройках)")
            }
        }
    }

    private suspend fun fetchAndPlay(text: String, fetch: suspend (String) -> ByteArray?) {
        val bytes = try {
            fetch(text)
        } catch (e: Exception) {
            ValeraState.log("TTS ошибка: ${e.message}")
            null
        }
        if (bytes != null && bytes.isNotEmpty()) {
            playMp3(bytes)
        } else if (androidReady) {
            speakAndroid(text)
        }
    }

    private suspend fun speakGoogle(text: String): ByteArray? = withContext(Dispatchers.IO) {
        val json = JSONObject().apply {
            put("audioConfig", JSONObject().apply {
                put("audioEncoding", "MP3")
                put("pitch", 0.0)
                put("speakingRate", 1.05)
            })
            put("input", JSONObject().apply { put("text", text) })
            put("voice", JSONObject().apply {
                put("languageCode", Config.TTS_LANGUAGE)
                put("name", Config.TTS_VOICE_RU)
            })
        }.toString()
        val req = Request.Builder()
            .url("https://texttospeech.googleapis.com/v1/text:synthesize")
            .header("x-goog-api-key", Config.googleTtsApiKey)
            .post(json.toRequestBody("application/json".toMediaType()))
            .build()
        val resp = Network.client.newCall(req).execute()
        val body = resp.body?.string().orEmpty()
        val audio = JSONObject(body).optString("audioContent", "")
        if (audio.isBlank()) null else Base64.decode(audio, Base64.DEFAULT)
    }

    private suspend fun speakElevenLabs(text: String): ByteArray? = withContext(Dispatchers.IO) {
        // Default multilingual voice; replace with any ElevenLabs voice id.
        val voiceId = "pNInz6obpgDQGcFmaJgB"
        val json = JSONObject().apply {
            put("text", text)
            put("model_id", "eleven_multilingual_v2")
        }.toString()
        val req = Request.Builder()
            .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId?output_format=mp3_44100_128")
            .header("xi-api-key", Config.elevenLabsApiKey)
            .header("Content-Type", "application/json")
            .post(json.toRequestBody("application/json".toMediaType()))
            .build()
        val resp = Network.client.newCall(req).execute()
        resp.body?.bytes()
    }

    private suspend fun speakAndroid(text: String) {
        suspendCancellableCoroutine { cont ->
            androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (cont.isActive) cont.resume(Unit)
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (cont.isActive) cont.resume(Unit)
                }
            })
            androidTts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "valera-tts")
            cont.invokeOnCancellation { androidTts?.stop() }
        }
    }

    private suspend fun playMp3(bytes: ByteArray) = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "tts_cache.mp3")
        file.writeBytes(bytes)
        val player = MediaPlayer()
        suspendCancellableCoroutine { cont ->
            try {
                player.setDataSource(file.absolutePath)
                player.setOnCompletionListener {
                    player.release()
                    if (cont.isActive) cont.resume(Unit)
                }
                player.setOnErrorListener { _, _, _ ->
                    player.release()
                    if (cont.isActive) cont.resume(Unit)
                    true
                }
                player.prepare()
                player.start()
            } catch (e: Exception) {
                player.release()
                if (cont.isActive) cont.resume(Unit)
            }
            cont.invokeOnCancellation { try { player.release() } catch (_: Exception) {} }
        }
    }

    fun shutdown() {
        androidTts?.stop()
        androidTts?.shutdown()
        androidTts = null
    }
}

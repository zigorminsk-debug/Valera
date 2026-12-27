package com.valera.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.valera.Config
import com.valera.ValeraState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/** Offline Vosk recognition for the wake word and individual voice commands. */
class SpeechEngine(private val context: Context) {
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var model: Model? = null
    private var wakeService: SpeechService? = null
    private var wakeRecognizer: Recognizer? = null
    private var captureService: SpeechService? = null
    private var captureRecognizer: Recognizer? = null
    private var wakeCallback: (() -> Unit)? = null

    @Volatile
    private var wakeArmed = true

    suspend fun ensureModelLoaded() {
        withContext(Dispatchers.IO) {
            if (model == null) {
                val dir = VoskModels.ensureModel(context)
                model = Model(dir.absolutePath)
            }
        }
    }

    fun startWakeWord(onWake: () -> Unit) {
        stopWakeWord()
        wakeCallback = onWake
        wakeArmed = true
        val currentModel = model ?: run {
            ValeraState.log("Модель распознавания ещё не загружена")
            return
        }
        try {
            val recognizer = Recognizer(currentModel, SAMPLE_RATE)
            val service = SpeechService(recognizer, SAMPLE_RATE)
            wakeRecognizer = recognizer
            wakeService = service
            val started = service.startListening(wakeListener)
            if (!started) throw IllegalStateException("Микрофон уже занят")
            ValeraState.log("Слушаю кодовое слово «${Config.WAKE_WORD}»…")
        } catch (e: Exception) {
            stopWakeWord()
            ValeraState.log("Не удалось запустить микрофон: ${e.message}")
        }
    }

    private val wakeListener = object : RecognitionListener {
        override fun onPartialResult(hypothesis: String?) = checkWake(hypothesis)
        override fun onResult(hypothesis: String?) = checkWake(hypothesis)
        override fun onFinalResult(hypothesis: String?) = checkWake(hypothesis)
        override fun onError(e: Exception?) {
            ValeraState.log("Ошибка распознавания: ${e?.message}")
        }
        override fun onTimeout() = Unit
    }

    private fun checkWake(json: String?) {
        if (!wakeArmed || json == null) return
        val text = try {
            val obj = JSONObject(json)
            obj.optString("partial", obj.optString("text", ""))
        } catch (_: Exception) {
            ""
        }
        if (!text.lowercase().contains(Config.WAKE_WORD)) return

        wakeArmed = false
        ValeraState.log("Кодовое слово «${Config.WAKE_WORD}» распознано")
        // Vosk delivers callbacks on its main handler. Posting once more ensures
        // the callback returns before we stop and join its recognition thread.
        mainHandler.post {
            if (wakeArmed.not()) wakeCallback?.invoke()
        }
    }

    fun rearmWakeWord() {
        wakeArmed = true
    }

    fun stopWakeWord() {
        wakeCallback = null
        val service = wakeService
        val recognizer = wakeRecognizer
        wakeService = null
        wakeRecognizer = null
        if (service != null) {
            try {
                service.stop()
            } catch (_: Exception) {
            }
            try {
                service.shutdown()
            } catch (_: Exception) {
            }
        }
        try {
            recognizer?.close()
        } catch (_: Exception) {
        }
    }

    /** Listens until the user stops speaking or the timeout elapses. */
    suspend fun captureCommand(timeoutMs: Long = 9000): String =
        suspendCancellableCoroutine { continuation ->
            val currentModel = model
            if (currentModel == null) {
                continuation.resume("")
                return@suspendCancellableCoroutine
            }

            var service: SpeechService? = null
            var recognizer: Recognizer? = null
            val finished = AtomicBoolean(false)

            fun cleanup() {
                try {
                    service?.stop()
                } catch (_: Exception) {
                }
                try {
                    service?.shutdown()
                } catch (_: Exception) {
                }
                try {
                    recognizer?.close()
                } catch (_: Exception) {
                }
                if (captureService === service) {
                    captureService = null
                    captureRecognizer = null
                }
            }

            fun finish(text: String) {
                if (!finished.compareAndSet(false, true)) return
                cleanupScope.launch {
                    cleanup()
                    withContext(Dispatchers.Main) {
                        if (continuation.isActive) continuation.resume(text)
                    }
                }
            }

            try {
                val rec = Recognizer(currentModel, SAMPLE_RATE)
                val svc = SpeechService(rec, SAMPLE_RATE)
                recognizer = rec
                service = svc
                captureRecognizer = rec
                captureService = svc
                val listener = object : RecognitionListener {
                    override fun onPartialResult(hypothesis: String?) = Unit
                    override fun onResult(hypothesis: String?) = finish(safeText(hypothesis))
                    override fun onFinalResult(hypothesis: String?) = finish(safeText(hypothesis))
                    override fun onError(e: Exception?) {
                        ValeraState.log("Ошибка захвата команды: ${e?.message}")
                        finish("")
                    }
                    override fun onTimeout() = finish("")
                }
                val started = svc.startListening(
                    listener,
                    timeoutMs.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
                )
                if (!started) finish("")
                continuation.invokeOnCancellation {
                    if (finished.compareAndSet(false, true)) {
                        cleanupScope.launch { cleanup() }
                    }
                }
            } catch (e: Exception) {
                finished.set(true)
                cleanup()
                ValeraState.log("Не удалось захватить команду: ${e.message}")
                continuation.resume("")
            }
        }

    private fun safeText(json: String?): String = try {
        JSONObject(json ?: "{}").optString("text", "")
    } catch (_: Exception) {
        ""
    }

    fun destroy() {
        cleanupScope.cancel()
        stopWakeWord()
        val service = captureService
        val recognizer = captureRecognizer
        captureService = null
        captureRecognizer = null
        try {
            service?.stop()
            service?.shutdown()
        } catch (_: Exception) {
        }
        try {
            recognizer?.close()
        } catch (_: Exception) {
        }
        try {
            model?.close()
        } catch (_: Exception) {
        }
        model = null
    }

    companion object {
        private const val SAMPLE_RATE = 16000.0f
    }
}

package com.valera.core

import android.content.Context
import com.valera.Config
import com.valera.ValeraState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Downloads and caches the optional on-device Gemma model outside the APK. */
class LocalModelManager(private val context: Context) {
    private val mutex get() = downloadMutex

    val modelFile: File = File(context.filesDir, Config.LOCAL_MODEL_FILENAME)

    val isInstalled: Boolean
        get() = modelFile.exists() && modelFile.length() > 0L

    suspend fun downloadModel(): File = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (isInstalled) return@withContext modelFile

            ValeraState.log("Скачиваю локальную Gemma (около 555 МБ)…")
            val partial = File(context.cacheDir, Config.LOCAL_MODEL_FILENAME + ".part")
            partial.delete()
            val requestBuilder = Request.Builder().url(Config.LOCAL_MODEL_URL)
            // Gemma repositories can be gated. The token is entered by the user in
            // settings and is never written to source control or BuildConfig.
            Config.getKey("HUGGINGFACE_TOKEN").trim().takeIf { it.isNotEmpty() }?.let {
                requestBuilder.header("Authorization", "Bearer $it")
            }

            try {
                Network.client.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        val hint = if (response.code == 401 || response.code == 403) {
                            " Примите условия Gemma на Hugging Face и добавьте HUGGINGFACE_TOKEN в настройки."
                        } else {
                            ""
                        }
                        throw IOException("HTTP ${response.code}${hint}")
                    }
                    val body = response.body ?: throw IOException("Пустой ответ сервера")
                    FileOutputStream(partial).use { output ->
                        body.byteStream().use { input -> input.copyTo(output) }
                    }
                }
                if (partial.length() == 0L) throw IOException("Скачанный файл пуст")
                if (modelFile.exists() && !modelFile.delete()) {
                    throw IOException("Не удалось заменить старую модель")
                }
                if (!partial.renameTo(modelFile)) {
                    throw IOException("Не удалось сохранить модель")
                }
                ValeraState.log("Локальная модель готова: ${modelFile.absolutePath}")
                modelFile
            } catch (e: Exception) {
                partial.delete()
                throw e
            }
        }
    }

    companion object {
        private val downloadMutex = Mutex()
    }
}

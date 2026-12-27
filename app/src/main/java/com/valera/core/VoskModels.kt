package com.valera.core

import android.content.Context
import com.valera.Config
import com.valera.ValeraState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/** Downloads (once) and unpacks the offline Vosk speech model. */
object VoskModels {

    suspend fun ensureModel(context: Context): File = withContext(Dispatchers.IO) {
        val target = File(context.filesDir, Config.VOSK_MODEL_DIR)
        if (target.exists() && File(target, "final.mdl").exists()) return@withContext target

        ValeraState.log("Скачиваю речевую модель Vosk (~50 МБ)…")
        val zip = File(context.cacheDir, "vosk.zip")
        downloadToFile(Config.VOSK_MODEL_URL, zip)
        unzip(zip, context.filesDir)
        zip.delete()
        ValeraState.log("Речевая модель готова: ${target.absolutePath}")
        target
    }

    private fun downloadToFile(url: String, out: File) {
        val req = Request.Builder().url(url).build()
        Network.client.newCall(req).execute().use { resp ->
            resp.body?.byteStream()?.use { input ->
                FileOutputStream(out).use { output -> input.copyTo(output) }
            }
        }
    }

    private fun unzip(zip: File, destDir: File) {
        ZipInputStream(zip.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val file = File(destDir, entry.name)
                if (entry.isDirectory) {
                    file.mkdirs()
                } else {
                    file.parentFile?.mkdirs()
                    FileOutputStream(file).use { fos -> zis.copyTo(fos) }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }
}

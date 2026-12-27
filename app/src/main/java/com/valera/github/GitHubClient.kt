package com.valera.github

import com.valera.Config
import com.valera.core.Network
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Small GitHub REST client used by the voice skills.
 *
 * Public repository reads work without authentication. Write operations require
 * a user-provided fine-grained token in Config.githubApiToken; the token is never
 * put in a URL or logged.
 */
class GitHubClient {
    private val apiRoot = "https://api.github.com/repos/${Config.GITHUB_REPO}"
    private val jsonMediaType = "application/json".toMediaType()

    private val token: String get() = Config.githubApiToken.trim()
    private val authenticated: Boolean get() = token.isNotEmpty()

    /** Adds the standard GitHub headers and, when configured, the bearer token. */
    fun requestBuilder(url: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "Valera-Android")
        if (authenticated) {
            builder.header("Authorization", "Bearer $token")
        }
        return builder
    }

    suspend fun listIssues(): String = withContext(Dispatchers.IO) {
        val items = getArray("$apiRoot/issues?state=open&per_page=10")
        val lines = mutableListOf<String>()
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            // The issues endpoint also returns pull requests.
            if (item.has("pull_request")) continue
            lines.add("#${item.optInt("number")} ${item.optString("title")}")
            if (lines.size == 5) break
        }
        if (lines.isEmpty()) {
            "Открытых задач нет."
        } else {
            "Открытые задачи:\n" + lines.mapIndexed { index, line ->
                "${index + 1}. $line"
            }.joinToString("\n")
        }
    }

    suspend fun listPullRequests(): String = withContext(Dispatchers.IO) {
        val items = getArray("$apiRoot/pulls?state=open&per_page=10")
        if (items.length() == 0) return@withContext "Открытых pull request нет."
        val lines = mutableListOf<String>()
        for (i in 0 until minOf(items.length(), 5)) {
            val item = items.getJSONObject(i)
            val head = item.optJSONObject("head")?.optString("ref").orEmpty()
            val base = item.optJSONObject("base")?.optString("ref").orEmpty()
            lines.add(
                "#${item.optInt("number")} ${item.optString("title")} " +
                    "($head → $base)"
            )
        }
        "Открытые pull request:\n" + lines.mapIndexed { index, line ->
            "${index + 1}. $line"
        }.joinToString("\n")
    }

    suspend fun listReleases(): String = withContext(Dispatchers.IO) {
        val items = getArray("$apiRoot/releases?per_page=5")
        if (items.length() == 0) return@withContext "Релизов пока нет."
        val lines = mutableListOf<String>()
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            val tag = item.optString("tag_name")
            val name = item.optString("name").ifBlank { tag }
            lines.add("$tag — $name")
        }
        "Последние релизы:\n" + lines.joinToString("\n")
    }

    suspend fun createIssue(title: String, body: String): String = withContext(Dispatchers.IO) {
        requireWriteAccess()
        val payload = JSONObject()
            .put("title", title)
            .put("body", body)
        val result = sendJson("POST", "$apiRoot/issues", payload)
        val number = result.optInt("number")
        "Задача #$number создана: ${result.optString("title", title)}"
    }

    suspend fun closeIssue(number: Int): String = withContext(Dispatchers.IO) {
        requireWriteAccess()
        sendJson(
            "PATCH",
            "$apiRoot/issues/$number",
            JSONObject().put("state", "closed")
        )
        "Задача #$number закрыта."
    }

    suspend fun createPullRequest(
        title: String,
        head: String,
        base: String,
        body: String
    ): String = withContext(Dispatchers.IO) {
        requireWriteAccess()
        val payload = JSONObject()
            .put("title", title)
            .put("head", head)
            .put("base", base)
            .put("body", body)
        val result = sendJson("POST", "$apiRoot/pulls", payload)
        "Pull request #${result.optInt("number")} создан: ${result.optString("title", title)}"
    }

    private fun requireWriteAccess() {
        if (!authenticated) {
            throw IOException(
                "Для записи в GitHub добавьте GITHUB_API_TOKEN в настройки или GitHub Secrets"
            )
        }
    }

    private fun getArray(url: String): JSONArray =
        JSONArray(execute(requestBuilder(url).get().build()))

    private fun sendJson(method: String, url: String, payload: JSONObject): JSONObject {
        val request = requestBuilder(url)
            .method(
                method,
                payload.toString().toRequestBody(jsonMediaType)
            )
            .build()
        return JSONObject(execute(request))
    }

    private fun execute(request: Request): String {
        Network.client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("GitHub HTTP ${response.code}: ${errorMessage(body)}")
            }
            return body
        }
    }

    private fun errorMessage(body: String): String {
        if (body.isBlank()) return "пустой ответ"
        return try {
            JSONObject(body).optString("message", body.take(200))
        } catch (_: Exception) {
            body.take(200)
        }
    }
}

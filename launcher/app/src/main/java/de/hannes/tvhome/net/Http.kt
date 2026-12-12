package de.hannes.tvhome.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class HttpException(val code: Int, message: String) : IOException(message)

/** Minimal HTTP client on HttpURLConnection (no extra library, small memory footprint). */
object Http {
    const val USER_AGENT = "TvHome/1.0 (Android TV launcher)"

    suspend fun request(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        contentType: String = "application/json",
        timeoutMs: Int = 10_000,
    ): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", USER_AGENT)
            c.setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", contentType)
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw HttpException(code, "HTTP $code: ${text.take(200)}")
            text
        } finally {
            c.disconnect()
        }
    }

    suspend fun json(url: String, method: String = "GET", headers: Map<String, String> = emptyMap(),
                     body: String? = null, contentType: String = "application/json"): JSONObject {
        val t = request(url, method, headers, body, contentType)
        return if (t.isBlank()) JSONObject() else JSONObject(t)
    }

    suspend fun jsonArray(url: String, headers: Map<String, String> = emptyMap()): JSONArray =
        JSONArray(request(url, headers = headers))

    fun form(vararg pairs: Pair<String, String>) =
        pairs.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

package com.fleet.prsocial

import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object RateLimiter {
    private val lock = Any()
    private var lastRequestAtMs = 0L
    private var blockedUntilMs = 0L
    private const val MIN_GAP_MS = 60_000L

    fun waitTurn(path: String) {
        if (path == "/health") return
        synchronized(lock) {
            val now = SystemClock.elapsedRealtime()
            val target = maxOf(lastRequestAtMs + MIN_GAP_MS, blockedUntilMs)
            if (target > now) Thread.sleep(target - now)
            lastRequestAtMs = SystemClock.elapsedRealtime()
        }
    }

    fun applyRetryAfter(sec: Int) {
        synchronized(lock) {
            val waitMs = maxOf(60, sec) * 1000L
            blockedUntilMs = maxOf(blockedUntilMs, SystemClock.elapsedRealtime() + waitMs)
        }
    }
}

class PrSocialApi(
    private val baseUrl: String = "https://api.pr.social/api/v1",
    private val programCode: String = "583644886666"
) {
    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8")

    fun get(path: String, token: String?): JSONObject {
        RateLimiter.waitTurn(path)
        val q = if (!token.isNullOrBlank() && path != "/health") "?api_token=${enc(token.trim())}" else ""
        val conn = (URL("$baseUrl$path$q").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 20000
        }
        return parse(conn)
    }

    fun post(path: String, token: String, body: JSONObject): JSONObject {
        RateLimiter.waitTurn(path)
        val conn = (URL("$baseUrl$path?api_token=${enc(token.trim())}").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(body.toString()) }
        return parse(conn)
    }

    private fun parse(conn: HttpURLConnection): JSONObject {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } } ?: "{}"
        val json = try { JSONObject(text) } catch (_: Exception) { JSONObject().put("error", "http_$code") }
        if (json.has("error")) RateLimiter.applyRetryAfter(json.optInt("retry_after", 60))
        return json
    }

    fun services(token: String) = get("/services", token)
    fun limits(token: String) = get("/accounts/limits", token)
    fun getOrders(token: String, serviceId: Int, count: Int = 3) =
        post("/getOrders", token, JSONObject().put("service_id", serviceId).put("count", count))

    fun report(token: String, items: List<Pair<Long, String>>) = post(
        "/report",
        token,
        JSONObject().put("reports", JSONArray().apply {
            items.forEach { (id, acc) ->
                put(
                    JSONObject()
                        .put("order_id", id)
                        .put("account", acc)
                        .put("code", programCode)
                )
            }
        })
    )
}

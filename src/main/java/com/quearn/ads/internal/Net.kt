package com.quearn.ads.internal

import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory

/**
 * Networking with the platform's HttpURLConnection (no extra libraries), on a small pool of background threads.
 * Every request carries the device's WebView user agent plus QuearnSDK/<version>; nothing sets or reads cookies.
 */
internal object Net {
    private val pool: ExecutorService = Executors.newFixedThreadPool(3, ThreadFactory { r ->
        Thread(r, "quearn-ads").apply { isDaemon = true }
    })
    val main: Handler = Handler(Looper.getMainLooper())

    fun isMain(): Boolean = Looper.myLooper() == Looper.getMainLooper()

    /** Runs on a background thread; an exception is logged, never thrown into the app. */
    fun io(task: () -> Unit) {
        try {
            pool.execute { safely(task) }
        } catch (t: Throwable) {
            Log.w(Sdk.TAG, "internal_error: $t")
        }
    }

    /** Runs on the main thread (later, even when called from it). */
    fun ui(task: () -> Unit) {
        main.post { safely(task) }
    }

    /** Runs on the main thread: now when already there, otherwise posted. */
    fun onMain(task: () -> Unit) {
        if (isMain()) safely(task) else ui(task)
    }

    private fun safely(task: () -> Unit) {
        try {
            task()
        } catch (t: Throwable) {
            Log.w(Sdk.TAG, "internal_error: $t", t)
        }
    }

    class Answer(val status: Int, val text: String?, val retryAfter: Int, val failure: String?) {
        fun json(): JSONObject? = try {
            if (text.isNullOrEmpty()) null else JSONObject(text)
        } catch (e: Exception) {
            null
        }
    }

    /** POST a JSON body and read the JSON answer. Blocking: call it from io { }. */
    fun post(url: String, json: String): Answer {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.useCaches = false
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", Sdk.userAgent())
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Accept-Language", Sdk.lang())
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val bytes = json.toByteArray(Charsets.UTF_8)
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val status = conn.responseCode
            val stream: InputStream? = if (status >= 400) conn.errorStream else conn.inputStream
            val text = stream?.use { String(read(it, 64 * 1024) ?: ByteArray(0), Charsets.UTF_8) }
            val retry = conn.getHeaderField("Retry-After")?.trim()?.toIntOrNull() ?: 0
            return Answer(status, text, retry, null)
        } catch (e: SocketTimeoutException) {
            conn?.disconnect()
            return Answer(0, null, 0, "timeout")
        } catch (e: Exception) {
            conn?.disconnect()
            return Answer(0, null, 0, "network_error")
        }
    }

    /** GET a file (an ad's picture), following redirects to the media host, up to [max] bytes. Blocking. */
    fun bytes(url: String, max: Int): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 15000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", Sdk.userAgent())
            if (conn.responseCode != 200) {
                conn.disconnect()
                null
            } else {
                conn.inputStream.use { read(it, max) }
            }
        } catch (e: Exception) {
            conn?.disconnect()
            null
        }
    }

    /** Reads a stream fully, or returns null when it is larger than [max]. */
    private fun read(input: InputStream, max: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > max) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}

package com.offcalls.data.sync

import com.offcalls.util.OffLog
import com.offcalls.util.Redact
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Real [HttpFetcher] over `HttpsURLConnection` (no OkHttp dependency — 小而美).
 *
 * Sends `If-None-Match` / `If-Modified-Since` when validators are known (PRD §7.3). A 2xx body is
 * handed to the caller's `consume` as a stream — gunzipped if needed and capped at `maxBytes`
 * ([Payload.open]) — so a body is never buffered whole, and an oversized one is cut off instead of
 * exhausting the heap. Only https is dialed; the URL is validated upstream (SettingsValidation /
 * [ShardPlanner.resolveUrl]). A fully read body is closed rather than `disconnect()`ed, so
 * sequential shard GETs to one host reuse the keep-alive connection (no TLS handshake per shard).
 */
class HttpUrlFetcher(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 15_000,
) : HttpFetcher {

    override fun <T> fetch(
        url: String,
        etag: String?,
        lastModified: String?,
        maxBytes: Long,
        consume: (java.io.InputStream) -> T,
    ): FetchResult<T> {
        var conn: HttpURLConnection? = null
        var pooled = false   // body fully read + closed → the socket goes back to the keep-alive pool
        return try {
            conn = (URL(url).openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("Accept", "application/json")
                if (!etag.isNullOrEmpty()) setRequestProperty("If-None-Match", etag)
                if (!lastModified.isNullOrEmpty()) setRequestProperty("If-Modified-Since", lastModified)
            }
            val code = conn.responseCode
            // §6.5: redact the URL (it may carry a token) — log host/path only, never the query.
            OffLog.d(TAG, "GET ${Redact.url(url)} → $code")
            when {
                code == HttpURLConnection.HTTP_NOT_MODIFIED -> FetchResult.NotModified
                code in 200..299 -> {
                    val value = Payload.open(conn.inputStream, maxBytes).use { body ->
                        consume(body).also { Payload.drain(body) }
                    }
                    pooled = true
                    FetchResult.Ok(
                        value = value,
                        etag = conn.getHeaderField("ETag"),
                        lastModified = conn.getHeaderField("Last-Modified"),
                    )
                }
                else -> FetchResult.HttpError(code)
            }
        } catch (e: PayloadTooLargeException) {
            OffLog.w(TAG, "fetch ${Redact.url(url)}: body > ${e.limit} bytes → abort")
            FetchResult.TooLarge(e.limit)
        } catch (e: IOException) {
            OffLog.w(TAG, "fetch ${Redact.url(url)} failed: ${Redact.error(e)}")
            FetchResult.NetworkError(Redact.error(e))
        } catch (e: Exception) {
            OffLog.w(TAG, "fetch ${Redact.url(url)} error: ${Redact.error(e)}")
            FetchResult.NetworkError(Redact.error(e))
        } finally {
            // §7: always release. A cleanly consumed body was closed by `use` (which returns the
            // connection to the pool for the next shard); anything else drops the socket.
            if (!pooled) conn?.disconnect()
        }
    }

    companion object {
        private const val TAG = "OffCalls/Http"
    }
}

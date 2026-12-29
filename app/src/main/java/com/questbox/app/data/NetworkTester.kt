package com.questbox.app.data

import com.questbox.app.domain.ProbeResult
import com.questbox.app.domain.SafetyWhitelist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

/**
 * Probes Captive Portal HTTP/HTTPS 204 endpoints directly from the headset to verify
 * reachability and measure round-trip latency before writing system settings.
 */
class NetworkTester {

    suspend fun probe204(rawUrl: String): ProbeResult = withContext(Dispatchers.IO) {
        val urlString = rawUrl.trim()
        if (!SafetyWhitelist.isValidHttpUrl(urlString)) {
            return@withContext ProbeResult(
                url = rawUrl,
                statusCode = null,
                latencyMs = 0L,
                isSuccess204 = false,
                errorMessage = "URL 格式无效，仅支持合法的 http:// 或 https:// 地址"
            )
        }

        val startNs = System.nanoTime()
        var connection: HttpURLConnection? = null
        return@withContext try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Connection", "close")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            connection = conn

            val code = conn.responseCode
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)

            // Drain/close response stream cleanly to release socket resources promptly
            try {
                (if (code in 200..399) conn.inputStream else conn.errorStream)?.close()
            } catch (_: Throwable) {
                // Ignore stream close errors
            }

            val is204 = code == 204
            ProbeResult(
                url = urlString,
                statusCode = code,
                latencyMs = elapsedMs,
                isSuccess204 = is204,
                errorMessage = if (is204) null else "节点返回状态码 $code（期望 204）"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: SocketTimeoutException) {
            ProbeResult(
                url = urlString,
                statusCode = null,
                latencyMs = elapsedSince(startNs),
                isSuccess204 = false,
                errorMessage = "请求超时（超过 5 秒），该节点当前不可达"
            )
        } catch (_: UnknownHostException) {
            ProbeResult(
                url = urlString,
                statusCode = null,
                latencyMs = elapsedSince(startNs),
                isSuccess204 = false,
                errorMessage = "DNS 解析失败，请检查 Wi-Fi 连接或域名是否正确"
            )
        } catch (_: SSLHandshakeException) {
            ProbeResult(
                url = urlString,
                statusCode = null,
                latencyMs = elapsedSince(startNs),
                isSuccess204 = false,
                errorMessage = "SSL 握手失败，可能存在证书异常或系统时间偏差"
            )
        } catch (e: SSLException) {
            ProbeResult(
                url = urlString,
                statusCode = null,
                latencyMs = elapsedSince(startNs),
                isSuccess204 = false,
                errorMessage = "HTTPS 连接异常：${e.message ?: "TLS 错误"}"
            )
        } catch (e: ConnectException) {
            ProbeResult(
                url = urlString,
                statusCode = null,
                latencyMs = elapsedSince(startNs),
                isSuccess204 = false,
                errorMessage = "无法连接到目标服务器：${e.message ?: "连接被拒绝"}"
            )
        } catch (e: IOException) {
            ProbeResult(
                url = urlString,
                statusCode = null,
                latencyMs = elapsedSince(startNs),
                isSuccess204 = false,
                errorMessage = "网络 IO 错误：${e.message ?: e::class.java.simpleName}"
            )
        } catch (t: Throwable) {
            ProbeResult(
                url = urlString,
                statusCode = null,
                latencyMs = elapsedSince(startNs),
                isSuccess204 = false,
                errorMessage = "测速失败：${t.message ?: t::class.java.simpleName}"
            )
        } finally {
            connection?.disconnect()
        }
    }

    private fun elapsedSince(startNs: Long): Long {
        return ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
    }

    companion object {
        private const val TIMEOUT_MS = 5_000
        private const val USER_AGENT = "QuestBox-204Probe/1.0"
    }
}

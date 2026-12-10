package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

data class ConnectorSyncResult(
    val succeeded: Boolean,
    val httpCode: Int?,
    val latencyMs: Long,
    val summary: String,
    val responseBody: String? = null
)

object ConnectorUrlValidator {

    private val blockedHostNames = setOf(
        "localhost",
        "localhost.localdomain",
        "metadata.google.internal",
        "metadata.goog"
    )

    fun validateExternalHttpsUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return "Endpoint URL is required."
        val parsed = trimmed.toHttpUrlOrNull() ?: return "Enter a valid URL starting with https://."
        if (!parsed.isHttps) return "Only secure https:// endpoints are permitted."
        val host = parsed.host.lowercase()
        if (host in blockedHostNames || host.endsWith(".local") || host.endsWith(".internal")) {
            return "Local or internal network hosts are blocked for security."
        }
        if (isPrivateOrLocalHostLiteral(host)) {
            return "Private, loopback, or link-local IP addresses are blocked."
        }
        return null
    }

    fun isPrivateOrLocalAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress ||
            address.isLoopbackAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return true
        }
        return when (address) {
            is Inet4Address -> {
                val b = address.address
                val first = b[0].toInt() and 0xFF
                val second = b[1].toInt() and 0xFF
                first == 0 ||
                    first == 10 ||
                    first == 127 ||
                    (first == 169 && second == 254) ||
                    (first == 172 && second in 16..31) ||
                    (first == 192 && second == 168) ||
                    (first == 100 && second in 64..127) // CGNAT
            }

            is Inet6Address -> {
                val b = address.address
                val first = b[0].toInt() and 0xFF
                // Unique Local (fc00::/7) or Link-Local (fe80::/10)
                (first and 0xFE) == 0xFC || (first == 0xFE && ((b[1].toInt() and 0xC0) == 0x80))
            }

            else -> false
        }
    }

    private fun isPrivateOrLocalHostLiteral(host: String): Boolean {
        val stripped = host.removePrefix("[").removeSuffix("]")
        val looksLikeIp = stripped.all { it.isDigit() || it == '.' } || stripped.contains(':')
        if (!looksLikeIp) return false
        return try {
            isPrivateOrLocalAddress(InetAddress.getByName(stripped))
        } catch (_: Exception) {
            true
        }
    }
}

class ConnectorNetworkEngine {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            // Disable silent cross-host redirects to avoid redirecting onto private addresses
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    suspend fun executeSync(
        connector: ConnectorProfile,
        localToken: String?,
        jsonPayloadToPush: String?
    ): ConnectorSyncResult = withContext(Dispatchers.IO) {
        val validationError = ConnectorUrlValidator.validateExternalHttpsUrl(connector.endpointUrl)
        if (validationError != null) {
            return@withContext ConnectorSyncResult(
                succeeded = false,
                httpCode = null,
                latencyMs = 0L,
                summary = validationError
            )
        }

        val parsedUrl = connector.endpointUrl.trim().toHttpUrlOrNull()
            ?: return@withContext ConnectorSyncResult(
                succeeded = false,
                httpCode = null,
                latencyMs = 0L,
                summary = "Invalid HTTPS endpoint URL."
            )

        // Verify resolved DNS addresses are strictly public
        try {
            val resolved = InetAddress.getAllByName(parsedUrl.host)
            if (resolved.isEmpty() || resolved.any { ConnectorUrlValidator.isPrivateOrLocalAddress(it) }) {
                return@withContext ConnectorSyncResult(
                    succeeded = false,
                    httpCode = null,
                    latencyMs = 0L,
                    summary = "Endpoint resolved to a restricted private or loopback network address."
                )
            }
        } catch (e: Exception) {
            return@withContext ConnectorSyncResult(
                succeeded = false,
                httpCode = null,
                latencyMs = 0L,
                summary = "Could not resolve host ${parsedUrl.host}."
            )
        }

        val startTime = System.currentTimeMillis()
        try {
            val requestBuilder = Request.Builder()
                .url(parsedUrl)
                .header("Accept", "application/json, text/plain;q=0.9")
                .header("User-Agent", "IsoSync-Android/1.0")

            val headerName = connector.authHeaderName.trim()
            if (!localToken.isNullOrBlank() && headerName.isNotEmpty() && !headerName.contains('\n') && !headerName.contains('\r')) {
                requestBuilder.header(headerName, localToken)
            }

            when (connector.parsedMethod()) {
                ConnectorHttpMethod.POST -> {
                    val bodyText = jsonPayloadToPush ?: """{"source":"IsoSync","action":"sync_ping"}"""
                    val mediaType = "application/json; charset=utf-8".toMediaType()
                    requestBuilder.post(bodyText.toRequestBody(mediaType))
                }

                else -> requestBuilder.get()
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                val elapsed = (System.currentTimeMillis() - startTime).coerceAtLeast(1L)
                val bodyString = response.body?.string()?.take(20000).orEmpty()
                val ok = response.isSuccessful
                ConnectorSyncResult(
                    succeeded = ok,
                    httpCode = response.code,
                    latencyMs = elapsed,
                    summary = if (ok) {
                        "HTTP ${response.code} (${elapsed}ms) · ${bodyString.length} chars received"
                    } else {
                        "HTTP ${response.code} ${response.message} (${elapsed}ms)"
                    },
                    responseBody = bodyString.takeIf { it.isNotBlank() }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsed = (System.currentTimeMillis() - startTime).coerceAtLeast(0L)
            ConnectorSyncResult(
                succeeded = false,
                httpCode = null,
                latencyMs = elapsed,
                summary = e.localizedMessage ?: "Network request failed."
            )
        }
    }
}

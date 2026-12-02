package me.parham1995.didban.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.serializer
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** Why a request to the node failed. The message never carries the token. */
sealed class ApiException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause) {
    /** 403: the token is wrong, or the hotspot the node joined is not trusted. */
    class Forbidden : ApiException("forbidden: the token is wrong, or the node does not trust this hotspot")

    /** 409: a self-test is already running. */
    class Busy(
        detail: String,
    ) : ApiException(detail.ifBlank { "busy: a self-test is already running" })

    /** Any other answer that is not 2xx; [detail] is the server's text. */
    class Http(
        val code: Int,
        detail: String,
    ) : ApiException("HTTP $code: ${detail.ifBlank { "no detail" }}")

    /** No answer: no route, a timeout, a refused connection. */
    class Unreachable(
        cause: Throwable,
    ) : ApiException("the node does not answer: ${cause.message ?: cause.javaClass.simpleName}", cause)

    /** The host is not a private IPv4 address, so the client refuses it. */
    class NotPrivate(
        host: String,
    ) : ApiException("refused: $host is not a private IPv4 address")

    /** The answer is not the JSON the app expects. */
    class BadAnswer(
        cause: Throwable,
    ) : ApiException("the node's answer does not parse: ${cause.message}", cause)
}

/** Timeouts in milliseconds. */
data class Timeouts(
    val connectMs: Int = 3_000,
    val readMs: Int = 10_000,
) {
    companion object {
        /** For discovery: a node on the subnet answers in well under a second. */
        val PROBE = Timeouts(connectMs = 700, readMs = 1_500)

        /** travel-selftest can take a few minutes with the fail-closed part. */
        val SELF_TEST = Timeouts(connectMs = 3_000, readMs = 5 * 60_000)

        /** A scan and a connect wait on NetworkManager. */
        val SLOW = Timeouts(connectMs = 3_000, readMs = 60_000)
    }
}

/**
 * didban's HTTP API on [host]:[port]. Cleartext HTTP, so it talks only to a
 * private IPv4 address ([Ipv4.isPrivate]) and refuses anything else before a
 * socket opens. Every request carries `Authorization: Bearer <token>`.
 */
class DidbanClient(
    val host: String,
    private val token: String,
    val port: Int = PORT,
) {
    suspend fun travel(timeouts: Timeouts = Timeouts()): TravelState =
        get("/api/travel", TravelState.serializer(), timeouts)

    suspend fun scan(): List<Seen> = get("/api/travel/scan", ListSerializer(Seen.serializer()), Timeouts.SLOW)

    suspend fun tunnel(): TunnelSnapshot = get("/api/tunnel", TunnelSnapshot.serializer())

    suspend fun status(): Status = get("/api/status", Status.serializer())

    suspend fun addNetwork(
        ssid: String,
        psk: String,
        priority: Int,
    ) {
        send("POST", "/api/travel/networks", encode(AddNetworkRequest(ssid, psk, priority)), Timeouts.SLOW)
    }

    suspend fun connect(uuid: String) {
        send("POST", "/api/travel/networks/${checkUuid(uuid)}/connect", null, Timeouts.SLOW)
    }

    suspend fun setPriority(
        uuid: String,
        priority: Int,
    ) {
        send("PUT", "/api/travel/networks/${checkUuid(uuid)}/priority", encode(PriorityRequest(priority)))
    }

    suspend fun setTrusted(
        uuid: String,
        trusted: Boolean,
    ) {
        send("PUT", "/api/travel/networks/${checkUuid(uuid)}/trusted", encode(TrustRequest(trusted)))
    }

    suspend fun forget(uuid: String) {
        send("DELETE", "/api/travel/networks/${checkUuid(uuid)}", null)
    }

    suspend fun openPortal(minutes: Int): PortalWindow {
        require(minutes in PORTAL_MINUTES) { "minutes $minutes" }
        val body = send("POST", "/api/travel/portal", encode(PortalRequest(minutes)))
        return decode(body, PortalWindow.serializer())
    }

    suspend fun endPortal() {
        send("DELETE", "/api/travel/portal", null)
    }

    suspend fun selfTest(failClosed: Boolean): SelfTestResult {
        val body = send("POST", "/api/travel/selftest", encode(SelfTestRequest(failClosed)), Timeouts.SELF_TEST)
        return decode(body, SelfTestResult.serializer())
    }

    private suspend fun <T> get(
        path: String,
        serializer: KSerializer<T>,
        timeouts: Timeouts = Timeouts(),
    ): T = decode(send("GET", path, null, timeouts), serializer)

    private inline fun <reified T> encode(value: T): String = DidbanJson.encodeToString(serializer<T>(), value)

    private fun <T> decode(
        body: String,
        serializer: KSerializer<T>,
    ): T =
        try {
            DidbanJson.decodeFromString(serializer, body)
        } catch (e: IllegalArgumentException) {
            throw ApiException.BadAnswer(e)
        }

    private suspend fun send(
        method: String,
        path: String,
        body: String?,
        timeouts: Timeouts = Timeouts(),
    ): String =
        withContext(Dispatchers.IO) {
            if (!Ipv4.isPrivate(host)) throw ApiException.NotPrivate(host)
            val connection =
                try {
                    URI("http", null, host, port, path, null, null).toURL().openConnection() as HttpURLConnection
                } catch (e: IOException) {
                    throw ApiException.Unreachable(e)
                }
            try {
                connection.requestMethod = method
                connection.connectTimeout = timeouts.connectMs
                connection.readTimeout = timeouts.readMs
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("Accept", "application/json")
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toByteArray()) }
                }
                val code = connection.responseCode
                val text =
                    (if (code in 200..299) connection.inputStream else connection.errorStream)
                        ?.use { it.readBytes().decodeToString() }
                        .orEmpty()
                when {
                    code in 200..299 -> text
                    code == HttpURLConnection.HTTP_FORBIDDEN -> throw ApiException.Forbidden()
                    code == HttpURLConnection.HTTP_CONFLICT -> throw ApiException.Busy(text.trim())
                    else -> throw ApiException.Http(code, text.trim().take(MAX_DETAIL))
                }
            } catch (e: ApiException) {
                throw e
            } catch (e: IOException) {
                throw ApiException.Unreachable(e)
            } finally {
                connection.disconnect()
            }
        }

    override fun toString(): String = "DidbanClient($host:$port)"

    companion object {
        /** didban's port on every node. */
        const val PORT = 9465

        /** The portal window the app offers, in minutes. */
        val PORTAL_MINUTES = 1..15

        private const val MAX_DETAIL = 300
        private val UUID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

        /** The server accepts only a NetworkManager UUID; anything else never leaves the phone. */
        private fun checkUuid(uuid: String): String {
            require(UUID.matches(uuid)) { "not a profile UUID" }
            return uuid
        }
    }
}

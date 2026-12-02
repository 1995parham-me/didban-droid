package me.parham1995.didban.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.parham1995.didban.core.ApiException
import me.parham1995.didban.core.DidbanClient
import me.parham1995.didban.core.Discovered
import me.parham1995.didban.core.Discovery
import me.parham1995.didban.core.Ipv4
import me.parham1995.didban.core.Snapshot
import me.parham1995.didban.core.httpProbe

/** No token is saved yet. */
class NoTokenException : IllegalStateException("no token: paste it in Settings")

/** Discovery ran and found no node. */
class NotFoundException(
    val result: Discovered,
) : IllegalStateException(
        if (result.forbidden != null) {
            "the node at ${result.forbidden} answers 403: the token is wrong, or the node does not trust this hotspot"
        } else {
            "no node found (${result.probed} addresses tried)"
        },
    )

/**
 * Where the node is and how to reach it. The screens and the monitor share
 * one instance, so a discovery by either serves both.
 */
class NodeRepository(
    private val settings: Settings,
) {
    private val lock = Mutex()

    @Volatile
    var host: String? = null
        private set

    /** A client for the node, finding it first when the address is not known. */
    suspend fun client(): DidbanClient {
        val token = settings.token() ?: throw NoTokenException()
        val known = host ?: locate(token)
        return DidbanClient(known, token)
    }

    /** Looks for the node again, from the known addresses and then the subnets. */
    suspend fun relocate(): String {
        val token = settings.token() ?: throw NoTokenException()
        host = null
        return locate(token)
    }

    private suspend fun locate(token: String): String =
        lock.withLock {
            host?.let { return it }
            val prefs = settings.current()
            val known =
                listOf(prefs.lastAddress, prefs.manualAddress, Ipv4.LAN_ADDRESS, Ipv4.SETUP_ADDRESS).filter {
                    it.isNotBlank()
                }
            val result = Discovery(httpProbe(token)).find(known, Interfaces.ipv4())
            val found = result.found ?: throw NotFoundException(result)
            host = found.host
            settings.setLastAddress(found.host)
            found.host
        }

    /**
     * One poll: the travel state, and the tunnel and status beside it. A node
     * without a tunnel answers 404 there, which is not an error. When the
     * known address stops answering, the node is looked for once more.
     */
    suspend fun poll(): Snapshot =
        try {
            pollOnce(client())
        } catch (e: ApiException.Unreachable) {
            if (host == null) throw e
            relocate()
            pollOnce(client())
        }

    private suspend fun pollOnce(client: DidbanClient): Snapshot =
        coroutineScope {
            val tunnel = async { runCatching { client.tunnel() }.getOrNull() }
            val status = async { runCatching { client.status() }.getOrNull() }
            val travel = client.travel()
            Snapshot(client.host, travel, tunnel.await(), status.await())
        }

    /** Forgets the address, for when the token or the manual address changed. */
    fun forget() {
        host = null
    }
}

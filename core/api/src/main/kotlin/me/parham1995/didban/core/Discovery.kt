package me.parham1995.didban.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** What one probe of a host found. */
sealed interface Probe {
    /** A didban travel node answered with its state. */
    data class Found(
        val host: String,
        val state: TravelState,
    ) : Probe

    /** Something answered 403: likely the node, with a wrong token or an untrusted hotspot. */
    data class Forbidden(
        val host: String,
    ) : Probe

    /** No answer, or an answer that is not the node. */
    data object Miss : Probe
}

/** The result of a search: the node, or the best hint why there is none. */
data class Discovered(
    val found: Probe.Found?,
    val forbidden: String?,
    val probed: Int,
)

/**
 * Finds the travel node. The known addresses come first, in order (the last
 * address that worked, the manual one, the LAN's, the setup Wi-Fi's); then
 * every host on the phone's subnets, hotspot first, in parallel.
 */
class Discovery(
    private val probe: suspend (String) -> Probe,
    private val parallelism: Int = 64,
) {
    suspend fun find(
        known: List<String>,
        interfaces: List<InterfaceAddress>,
    ): Discovered {
        val first = known.filter { Ipv4.isPrivate(it) }.distinct()
        val fixed = sweep(first)
        if (fixed.found != null) return fixed

        val rest =
            Subnets
                .candidates(interfaces)
                .flatMap { Subnets.hosts(it.address, it.prefix) }
                .distinct()
                .filterNot { it in first }
        val swept = sweep(rest)
        return Discovered(swept.found, fixed.forbidden ?: swept.forbidden, fixed.probed + swept.probed)
    }

    /**
     * Probes [hosts] in parallel. The earliest host in the list that is the
     * node wins, so a known address beats a stranger on the subnet.
     */
    private suspend fun sweep(hosts: List<String>): Discovered {
        if (hosts.isEmpty()) return Discovered(null, null, 0)
        val results = arrayOfNulls<Probe>(hosts.size)
        val anyFound = CompletableDeferred<Unit>()
        val gate = Semaphore(parallelism)
        coroutineScope {
            val jobs =
                hosts.mapIndexed { index, host ->
                    launch {
                        if (anyFound.isCompleted) return@launch
                        val result = gate.withPermit { if (anyFound.isCompleted) Probe.Miss else probe(host) }
                        results[index] = result
                        if (result is Probe.Found) anyFound.complete(Unit)
                    }
                }
            jobs.joinAll()
        }
        return Discovered(
            found = results.firstNotNullOfOrNull { it as? Probe.Found },
            forbidden = results.firstNotNullOfOrNull { (it as? Probe.Forbidden)?.host },
            probed = results.count { it != null },
        )
    }
}

/** The probe the app uses: GET /api/travel with the token and short timeouts. */
fun httpProbe(
    token: String,
    port: Int = DidbanClient.PORT,
): suspend (String) -> Probe =
    { host ->
        try {
            val state = DidbanClient(host, token, port).travel(Timeouts.PROBE)
            if (state.mode.isNotEmpty()) Probe.Found(host, state) else Probe.Miss
        } catch (_: ApiException.Forbidden) {
            Probe.Forbidden(host)
        } catch (_: ApiException) {
            Probe.Miss
        }
    }

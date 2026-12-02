package me.parham1995.didban.core

/**
 * Moving a saved network one place up or down the list. NetworkManager joins
 * the highest priority in range first; the list is shown highest first.
 */
object Priorities {
    /** Highest priority first, then by name, as the node lists them. */
    fun ordered(saved: List<Network>): List<Network> =
        saved.sortedWith(compareByDescending<Network> { it.priority }.thenBy { it.name })

    /** The priority that puts [network] above the one shown above it, or null at the top. */
    fun raise(
        saved: List<Network>,
        network: Network,
    ): Int? = neighbour(saved, network, -1)?.let { it.priority + 1 }

    /** The priority that puts [network] below the one shown below it, or null at the bottom. */
    fun lower(
        saved: List<Network>,
        network: Network,
    ): Int? = neighbour(saved, network, +1)?.let { it.priority - 1 }

    private fun neighbour(
        saved: List<Network>,
        network: Network,
        step: Int,
    ): Network? {
        val list = ordered(saved)
        val index = list.indexOfFirst { it.uuid == network.uuid }
        if (index < 0) return null
        return list.getOrNull(index + step)
    }
}

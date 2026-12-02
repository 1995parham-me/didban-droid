package me.parham1995.didban.ui

import me.parham1995.didban.core.ApiException
import me.parham1995.didban.data.NoTokenException
import me.parham1995.didban.data.NotFoundException

/** A failure in words for the screen. Nothing here can hold the token. */
fun describe(e: Throwable): String =
    when (e) {
        is ApiException.Forbidden ->
            "403 forbidden: the token is wrong, or the node does not trust this hotspot. " +
                "Check the token in Settings. On your hotspot, mark it as trusted from the node's LAN first."
        is NotFoundException ->
            if (e.result.forbidden != null) {
                "The node at ${e.result.forbidden} answers 403 forbidden: the token is wrong, " +
                    "or the node does not trust this hotspot."
            } else {
                "No travel node found (${e.result.probed} addresses tried). " +
                    "Join its Wi-Fi, turn on your hotspot, or set the address in Settings."
            }
        is NoTokenException -> "No token yet. Paste the node's token in Settings."
        is ApiException -> e.message ?: e.javaClass.simpleName
        else -> e.message ?: e.javaClass.simpleName
    }

/** True when the failure is a 403, which the screens show in red with its own advice. */
fun isForbidden(e: Throwable): Boolean =
    e is ApiException.Forbidden || (e is NotFoundException && e.result.forbidden != null)

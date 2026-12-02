package me.parham1995.didban.core

internal fun resource(name: String): String =
    checkNotNull(object {}.javaClass.getResourceAsStream("/$name")) { "missing test resource $name" }
        .use { it.readBytes().decodeToString() }

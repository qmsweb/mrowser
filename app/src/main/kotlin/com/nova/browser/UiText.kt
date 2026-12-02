package com.nova.browser

/**
 * Resolves UI strings from resource ids for the pure formatters (download rows, relative times,
 * subtitle labels). Those modules stay free of Android imports; the Activities install the real
 * [android.content.res.Resources] and JVM tests install an English resolver of their own.
 */
object UiText {

    @Volatile
    private var resolver: ((id: Int, args: Array<out Any>) -> String)? = null

    fun install(resolver: (id: Int, args: Array<out Any>) -> String) {
        this.resolver = resolver
    }

    fun get(id: Int, vararg args: Any): String {
        val resolver = resolver ?: error("UiText resolver not installed")
        return resolver(id, args)
    }
}

package com.faithbridge.v2.core.config

import java.net.URI

/** Reglas para la dirección del servidor proxy de Faith Bridge. */
object BackendUrl {
    private val LOCAL_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")

    /** https/wss siempre; http/ws solo hacia un servidor local de desarrollo. */
    fun isValid(raw: String): Boolean {
        val uri = parse(raw) ?: return false
        val host = uri.host?.lowercase() ?: return false
        return when (uri.scheme?.lowercase()) {
            "https", "wss" -> true
            "http", "ws" -> host in LOCAL_HOSTS
            else -> false
        }
    }

    /** Dirección base para peticiones HTTP (https://servidor). */
    fun httpBase(raw: String): String? {
        val uri = parse(raw)?.takeIf { isValid(raw) } ?: return null
        val scheme = when (uri.scheme.lowercase()) {
            "wss" -> "https"
            "ws" -> "http"
            else -> uri.scheme.lowercase()
        }
        return buildBase(scheme, uri)
    }

    /** Dirección base para WebSocket (wss://servidor). */
    fun webSocketBase(raw: String): String? {
        val uri = parse(raw)?.takeIf { isValid(raw) } ?: return null
        val scheme = when (uri.scheme.lowercase()) {
            "https" -> "wss"
            "http" -> "ws"
            else -> uri.scheme.lowercase()
        }
        return buildBase(scheme, uri)
    }

    private fun buildBase(scheme: String, uri: URI): String {
        val port = if (uri.port == -1) "" else ":${uri.port}"
        val path = uri.rawPath.orEmpty().trimEnd('/')
        return "$scheme://${uri.host.lowercase()}$port$path"
    }

    private fun parse(raw: String): URI? = try {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) null else URI(trimmed)
    } catch (_: Exception) {
        null
    }
}

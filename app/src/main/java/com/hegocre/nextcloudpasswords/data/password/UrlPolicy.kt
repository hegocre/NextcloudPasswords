package com.hegocre.nextcloudpasswords.data.password

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal enum class UrlMode {
    HOST, DOMAIN, SUBDOMAINS, EXACT, PREFIX, NEVER, WWW;

    fun matches(saved: String, query: String, originOnly: Boolean = false): Boolean {
        if (this == NEVER) return false
        val a = parse(saved) ?: return false
        val b = parse(query) ?: return false
        val same = a.host == b.host
        val ports = a.port == b.port ||
            (a.port == HttpUrl.defaultPort(a.scheme) && b.port == HttpUrl.defaultPort(b.scheme))
        if (originOnly && a.isHttps && !b.isHttps) return false
        return when (this) {
            HOST -> same && ports
            WWW -> same || a.host == "www.${b.host}" || b.host == "www.${a.host}"
            DOMAIN -> same || (a.topPrivateDomain()?.let { it == b.topPrivateDomain() } == true)
            SUBDOMAINS -> ports && (same || (a.topPrivateDomain() != null && b.host.endsWith(".${a.host}")))
            EXACT -> !originOnly && a == b
            PREFIX -> same && a.scheme == b.scheme && a.port == b.port &&
                (!originOnly || (a.encodedPath == "/" && a.query == null && a.fragment == null)) &&
                b.toString().startsWith(a.toString())
            NEVER -> false
        }
    }

    companion object {
        fun parse(input: String): HttpUrl? {
            val text = input.trim()
            if (text.isEmpty() || text.any { it.isWhitespace() || it == '\\' || it.isISOControl() }) return null
            val candidate = if ("://" in text) text else "https://$text"
            if (candidate.substringAfter("://").substringBefore('/').let { it.isEmpty() || '@' in it }) return null
            return candidate.toHttpUrlOrNull()?.takeIf { it.username.isEmpty() && it.password.isEmpty() }
        }

        fun isUrl(input: String): Boolean = "://" in input ||
            (input.none { it.isWhitespace() || it == '@' } && ('.' in input || input.startsWith("[")))
    }
}

internal data class UrlPolicy(val default: UrlMode, val overrides: Map<String, UrlMode>) {
    fun mode(id: String) = overrides[id] ?: default
}

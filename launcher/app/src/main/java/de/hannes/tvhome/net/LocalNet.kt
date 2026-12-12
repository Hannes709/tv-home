package de.hannes.tvhome.net

import java.io.IOException
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URL

/**
 * Unencrypted http:// is only allowed to the home network (e.g. a Jellyfin server at
 * http://192.168.178.10:8096). Everything on the internet must use https.
 * The manifest permits cleartext in general; this check is what actually limits it.
 */
object LocalNet {
    private val localSuffixes = listOf(".local", ".lan", ".home", ".home.arpa", ".internal", ".fritz.box", ".localdomain")

    /** Pure host check without DNS (unit tested). null = needs DNS lookup. */
    fun isLocalName(host: String): Boolean? {
        val h = host.lowercase().trim('[', ']').trimEnd('.')
        if (h == "localhost") return true
        if (ipv4.matches(h)) {
            val p = h.split('.').map { it.toInt() }
            return p[0] == 10 || p[0] == 127 || (p[0] == 172 && p[1] in 16..31) ||
                (p[0] == 192 && p[1] == 168) || (p[0] == 169 && p[1] == 254) ||
                (p[0] == 100 && p[1] in 64..127)          // CGNAT / Tailscale
        }
        if (':' in h) return h == "::1" || h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")
        if ('.' !in h) return true                         // single-label name, e.g. "nas"
        if (localSuffixes.any { h.endsWith(it) }) return true
        return null
    }

    private val ipv4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")

    private fun isLocalAddress(a: InetAddress) = a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress ||
        (a is Inet6Address && (a.address[0].toInt() and 0xFE) == 0xFC) ||
        isLocalName(a.hostAddress ?: "") == true

    /** Must run off the main thread (may resolve DNS). */
    fun isLocal(host: String): Boolean = isLocalName(host) ?: runCatching {
        InetAddress.getAllByName(host).let { all -> all.isNotEmpty() && all.all { isLocalAddress(it) } }
    }.getOrDefault(false)

    /** Opens a connection, refusing plain http to anything outside the home network. */
    fun open(url: String): HttpURLConnection {
        val u = URL(url)
        when (u.protocol) {
            "https" -> {}
            "http" -> if (!isLocal(u.host)) throw IOException("Unverschlüsseltes http:// nur im Heimnetz erlaubt: ${u.host}. Bitte https:// verwenden.")
            else -> throw IOException("Nicht unterstützt: ${u.protocol}")
        }
        val c = u.openConnection() as HttpURLConnection
        // Redirects could leave the home network over plain http; only follow them for https.
        c.instanceFollowRedirects = u.protocol == "https"
        return c
    }
}

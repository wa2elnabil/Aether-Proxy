package com.aetherproxy.app.util

object TunAddresses {
    const val IPV6_ADDRESS = "fc00::2"
    private val IPV4 = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    fun normalizeIpv4(value: String): String {
        val trimmed = value.trim()
        val match = IPV4.matchEntire(trimmed) ?: return "10.255.0.2"
        val parts = match.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
        if (parts.size != 4 || parts.any { it !in 0..255 }) return "10.255.0.2"
        return trimmed
    }

    fun normalizeDns(value: String): String {
        val trimmed = value.trim().removePrefix("[").removeSuffix("]")
        if (trimmed.isEmpty()) return "1.1.1.1"
        if (IPV4.matches(trimmed)) return trimmed
        // A pragmatic IPv6 literal check; hostnames are not valid for Builder.addDnsServer.
        if (trimmed.count { it == ':' } >= 2 && trimmed.all { it.isDigit() || it in "abcdefABCDEF:." }) {
            return trimmed
        }
        return "1.1.1.1"
    }
}

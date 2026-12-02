package com.aetherproxy.app.data.model

/**
 * Stable identity for deduplicating the same node when it appears in multiple
 * subscriptions. Prefer protocol + host + port + primary credential material.
 */
object ProfileFingerprint {
    fun of(profile: ProxyProfile): String {
        val cred = listOfNotNull(
            profile.uuid?.takeIf { it.isNotBlank() },
            profile.password?.takeIf { it.isNotBlank() },
            profile.method?.takeIf { it.isNotBlank() },
            profile.publicKey?.takeIf { it.isNotBlank() }
        ).joinToString(":")
        return listOf(
            profile.protocol.name,
            profile.server.trim().lowercase(),
            profile.port.toString(),
            (profile.network ?: "").lowercase(),
            (profile.security ?: "").lowercase(),
            cred
        ).joinToString("|")
    }
}

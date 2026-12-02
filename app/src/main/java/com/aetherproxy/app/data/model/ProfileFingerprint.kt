package com.aetherproxy.app.data.model

import java.security.MessageDigest
import java.util.Locale

/**
 * Stable identity for deduplicating nodes across subscriptions.
 *
 * Include all fields that can change the effective outbound. Omitting transport,
 * TLS, REALITY, or obfuscation parameters can make distinct nodes collapse into
 * one profile during subscription updates.
 */
object ProfileFingerprint {
    fun of(profile: ProxyProfile): String {
        val fields = listOf(
            profile.protocol.name,
            profile.server.trim().lowercase(Locale.ROOT),
            profile.port.toString(),
            profile.network.orEmpty().trim().lowercase(Locale.ROOT),
            profile.security.orEmpty().trim().lowercase(Locale.ROOT),
            profile.uuid.orEmpty(),
            profile.password.orEmpty(),
            profile.method.orEmpty().trim().lowercase(Locale.ROOT),
            profile.sni.orEmpty().trim().lowercase(Locale.ROOT),
            profile.host.orEmpty().trim().lowercase(Locale.ROOT),
            profile.path.orEmpty(),
            profile.alpn.orEmpty().trim().lowercase(Locale.ROOT),
            profile.fingerprint.orEmpty().trim().lowercase(Locale.ROOT),
            profile.publicKey.orEmpty(),
            profile.shortId.orEmpty(),
            profile.flow.orEmpty().trim().lowercase(Locale.ROOT),
            profile.allowInsecure.toString(),
            profile.obfs.orEmpty().trim().lowercase(Locale.ROOT),
            profile.obfsPassword.orEmpty(),
            profile.plugin.orEmpty(),
            profile.upMbps?.toString().orEmpty(),
            profile.downMbps?.toString().orEmpty(),
            profile.customSni.orEmpty().trim().lowercase(Locale.ROOT),
            profile.customHost.orEmpty().trim().lowercase(Locale.ROOT),
            profile.customPath.orEmpty(),
            profile.customPinnedCert.orEmpty().trim().lowercase(Locale.ROOT)
        )
        // Length-prefix fields so delimiters embedded in credentials cannot
        // produce the same canonical representation as a different field set.
        val canonical = fields.joinToString(separator = "") { "${it.length}:$it" }
        return MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
            .joinToString(separator = "") { byte -> "%02x".format(byte) }
    }
}

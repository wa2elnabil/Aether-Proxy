package com.aetherproxy.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ProfileFingerprintTest {
    private fun profile(vararg changes: Pair<String, Any?>): ProxyProfile {
        val values = changes.toMap()
        return ProxyProfile(
            id = "id",
            subscriptionId = "sub",
            name = "Node",
            protocol = ProxyProtocol.VLESS,
            server = values["server"] as? String ?: "EXAMPLE.com",
            port = 443,
            rawLink = "vless://credential@example.com:443",
            uuid = "credential",
            sni = values["sni"] as? String ?: "cdn.example",
            publicKey = "public-key",
            shortId = values["shortId"] as? String ?: "abcd"
        )
    }

    @Test
    fun normalizesDnsHostCase() {
        val upper = profile("server" to "EXAMPLE.com")
        val lower = profile("server" to "example.COM")
        assertEquals(ProfileFingerprint.of(upper), ProfileFingerprint.of(lower))
    }

    @Test
    fun distinguishesDifferentSniAndRealityShortId() {
        val baseline = profile()
        val changedSni = profile("sni" to "different.example")
        val changedShortId = profile("shortId" to "efgh")

        assertNotEquals(ProfileFingerprint.of(baseline), ProfileFingerprint.of(changedSni))
        assertNotEquals(ProfileFingerprint.of(baseline), ProfileFingerprint.of(changedShortId))
    }
}

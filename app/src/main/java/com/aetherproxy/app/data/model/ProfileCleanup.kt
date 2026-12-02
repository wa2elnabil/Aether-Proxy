package com.aetherproxy.app.data.model

/** Pure helpers that decide which profiles each cleanup action would remove. */
object ProfileCleanup {

    fun isInvalid(p: ProxyProfile): Boolean {
        if (p.server.isBlank() || p.port !in 1..65535) return true
        return when (p.protocol) {
            ProxyProtocol.VLESS -> p.uuid.isNullOrBlank()
            ProxyProtocol.TROJAN -> p.password.isNullOrBlank()
            ProxyProtocol.SHADOWSOCKS -> p.password.isNullOrBlank() || p.method.isNullOrBlank()
            ProxyProtocol.HYSTERIA2 -> p.password.isNullOrBlank()
        }
    }

    fun invalidIds(profiles: List<ProxyProfile>): Set<String> =
        profiles.filter(::isInvalid).map { it.id }.toSet()

    /** Same server, port, protocol and credential; keeps the fastest (else first) copy. */
    fun duplicateIds(profiles: List<ProxyProfile>): Set<String> {
        val remove = mutableSetOf<String>()
        profiles.groupBy {
            listOf(
                it.protocol, it.server.lowercase(), it.port,
                it.uuid ?: it.password.orEmpty(), it.network.orEmpty(), it.path.orEmpty(),
                it.sni.orEmpty(), it.publicKey.orEmpty()
            )
        }.values.filter { it.size > 1 }.forEach { group ->
            val keep = group.minWithOrNull(
                compareBy<ProxyProfile>(
                    { it.lastHttpLatencyMs ?: Long.MAX_VALUE },
                    { it.lastTcpLatencyMs ?: Long.MAX_VALUE },
                    { it.sortOrder }
                )
            )
            group.filter { it !== keep }.forEach { remove += it.id }
        }
        return remove
    }

    /** Tested at least once and neither TCP nor HTTP ever answered. */
    fun unavailableIds(profiles: List<ProxyProfile>): Set<String> =
        profiles.filter {
            it.lastTestedAt != null && it.lastTcpLatencyMs == null && it.lastHttpLatencyMs == null
        }.map { it.id }.toSet()
}

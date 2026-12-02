package com.aetherproxy.app.data.repo

import com.aetherproxy.app.data.model.ProxyProfile
import com.aetherproxy.app.data.net.LatencyTester
import com.aetherproxy.app.data.net.ProxyTester
import com.aetherproxy.app.data.store.AppStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ProfileRepository(
    private val store: AppStore,
    private val latencyTester: LatencyTester = LatencyTester(),
    private val proxyTester: ProxyTester = ProxyTester()
) {
    data class LatencyResult(
        val tcpMs: Long?,
        val httpMs: Long?
    )

    fun select(profileId: String) = store.selectProfile(profileId)

    fun delete(profileId: String) = store.deleteProfile(profileId)

    fun deleteMany(ids: Set<String>) = store.deleteProfiles(ids)

    fun move(profileId: String, up: Boolean) = store.moveProfile(profileId, up)

    fun sortByLatency(subscriptionId: String) = store.sortByLatency(subscriptionId)

    suspend fun testTcp(profile: ProxyProfile): Long? =
        withContext(Dispatchers.IO) {
            latencyTester.measure(profile.server, profile.port, timeoutMs = 3_000)
        }

    suspend fun testProfile(profile: ProxyProfile): LatencyResult {
        val tcp = testTcp(profile)
        val http = runCatching {
            proxyTester.testHttp(listOf(profile))[profile.id]
        }.getOrNull()
        store.updateLatency(profile.id, tcp, http)
        return LatencyResult(tcp, http)
    }

    suspend fun testHttp(profiles: List<ProxyProfile>): Map<String, Long?> =
        proxyTester.testHttp(profiles)

    fun updateLatency(profileId: String, tcpMs: Long?, httpMs: Long?) =
        store.updateLatency(profileId, tcpMs, httpMs)
}

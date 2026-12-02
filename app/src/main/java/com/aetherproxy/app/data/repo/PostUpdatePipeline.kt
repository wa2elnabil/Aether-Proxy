package com.aetherproxy.app.data.repo

import com.aetherproxy.app.data.model.VpnSettings
import com.aetherproxy.app.data.store.AppStore
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** After a subscription update: test, optionally drop dead nodes, optionally sort. */
class PostUpdatePipeline(
    private val store: AppStore,
    private val profiles: ProfileRepository
) {
    data class Summary(val tested: Int, val reachable: Int, val removed: Int)

    suspend fun run(
        subscriptionId: String,
        settings: VpnSettings,
        protectedProfileId: String?,
        onProgress: (String) -> Unit = {}
    ): Summary? {
        if (!settings.postUpdateTest) return null
        val targets = store.profiles.value.filter { it.subscriptionId == subscriptionId }
        if (targets.isEmpty()) return null

        val done = AtomicInteger(0)
        onProgress("Testing 0/${targets.size}…")
        val gate = Semaphore(32)
        coroutineScope {
            targets.map { profile ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        val tcp = runCatching { profiles.testTcp(profile) }.getOrNull()
                        profiles.updateLatency(
                            profile.id,
                            tcp,
                            if (tcp == null) null else profile.lastHttpLatencyMs
                        )
                        onProgress("Testing ${done.incrementAndGet()}/${targets.size}…")
                    }
                }
            }.awaitAll()
        }

        val tested = store.profiles.value.filter { it.subscriptionId == subscriptionId }
        val quickest = tested.filter { it.lastTcpLatencyMs != null }
            .sortedBy { it.lastTcpLatencyMs }
            .take(5)
        if (quickest.isNotEmpty()) {
            onProgress("Measuring the fastest ${quickest.size}…")
            val http = runCatching { profiles.testHttp(quickest) }.getOrDefault(emptyMap())
            quickest.forEach { profile ->
                val current = store.profiles.value.firstOrNull { it.id == profile.id }
                profiles.updateLatency(profile.id, current?.lastTcpLatencyMs, http[profile.id])
            }
        }

        val reachable = tested.count { it.lastTcpLatencyMs != null }
        var removed = 0
        // If nothing answered, the phone is probably offline: never wipe the list then.
        if (settings.postUpdateRemoveDead && reachable > 0) {
            val dead = store.profiles.value
                .filter {
                    it.subscriptionId == subscriptionId && it.lastTestedAt != null &&
                        it.lastTcpLatencyMs == null && it.id != protectedProfileId
                }
                .map { it.id }
                .toSet()
            if (dead.isNotEmpty()) {
                store.deleteProfiles(dead)
                removed = dead.size
            }
        }
        if (settings.postUpdateSort) profiles.sortByLatency(subscriptionId)
        return Summary(targets.size, reachable, removed)
    }
}

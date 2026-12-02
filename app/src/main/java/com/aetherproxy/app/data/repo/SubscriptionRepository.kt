package com.aetherproxy.app.data.repo

import com.aetherproxy.app.data.model.ProxyProfile
import com.aetherproxy.app.data.model.Subscription
import com.aetherproxy.app.data.net.HeaderText
import com.aetherproxy.app.data.net.SubscriptionFetcher
import com.aetherproxy.app.data.store.AppStore
import com.aetherproxy.app.parser.ShareLinkParser
import com.aetherproxy.app.parser.SubscriptionParser
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SubscriptionRepository(
    private val store: AppStore,
    private val fetcher: SubscriptionFetcher = SubscriptionFetcher(),
    private val parser: SubscriptionParser = SubscriptionParser()
) {
    data class ImportResult(
        val subscription: Subscription,
        val profiles: List<ProxyProfile>,
        val skippedLines: Int
    )

    suspend fun addSubscription(remark: String, url: String, headers: String = ""): ImportResult = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val fetched = fetcher.fetch(url, HeaderText.parse(headers))
        val parsed = parser.parse(fetched.content, id)
        if (parsed.profiles.isEmpty()) {
            throw IllegalStateException("No supported proxy nodes were found in this subscription")
        }
        val now = System.currentTimeMillis()
        val subscription = Subscription(
            id = id,
            remark = remark.trim().ifBlank { defaultRemark(url) },
            url = url.trim(),
            createdAt = now,
            updatedAt = now,
            isManual = false,
            uploadBytes = fetched.userInfo?.uploadBytes ?: 0L,
            downloadBytes = fetched.userInfo?.downloadBytes ?: 0L,
            totalBytes = fetched.userInfo?.totalBytes ?: 0L,
            expireAtEpochSeconds = fetched.userInfo?.expireAtEpochSeconds ?: 0L,
            updateIntervalHours = fetched.updateIntervalHours,
            lastError = null,
            hasUserInfo = fetched.userInfo != null,
            customHeaders = headers.trim()
        )
        store.upsertSubscription(subscription, parsed.profiles)
        ImportResult(subscription, parsed.profiles, parsed.skippedLines)
    }

    fun editSubscription(subscriptionId: String, remark: String, url: String, headers: String) {
        val existing = store.subscriptions.value.firstOrNull { it.id == subscriptionId } ?: return
        store.updateSubscription(
            existing.copy(
                remark = remark.trim().ifBlank { existing.remark },
                url = url.trim().ifBlank { existing.url },
                customHeaders = headers.trim()
            )
        )
    }

    suspend fun refreshSubscription(subscriptionId: String): ImportResult = withContext(Dispatchers.IO) {
        val existing = store.subscriptions.value.firstOrNull { it.id == subscriptionId }
            ?: throw IllegalArgumentException("Subscription no longer exists")
        if (existing.isManual || existing.url.isBlank()) {
            throw IllegalArgumentException("Manual imports cannot be refreshed from a URL")
        }
        try {
            val fetched = fetcher.fetch(existing.url, HeaderText.parse(existing.customHeaders))
            val parsed = parser.parse(fetched.content, subscriptionId)
            if (parsed.profiles.isEmpty()) {
                throw IllegalStateException("The subscription no longer contains any supported proxy nodes")
            }
            val updated = existing.copy(
                updatedAt = System.currentTimeMillis(),
                uploadBytes = fetched.userInfo?.uploadBytes ?: existing.uploadBytes,
                downloadBytes = fetched.userInfo?.downloadBytes ?: existing.downloadBytes,
                totalBytes = fetched.userInfo?.totalBytes ?: existing.totalBytes,
                expireAtEpochSeconds = fetched.userInfo?.expireAtEpochSeconds ?: existing.expireAtEpochSeconds,
                updateIntervalHours = fetched.updateIntervalHours.takeIf { it > 0 }
                    ?: existing.updateIntervalHours,
                lastError = null,
                hasUserInfo = existing.hasUserInfo || fetched.userInfo != null
            )
            store.upsertSubscription(updated, parsed.profiles)
            ImportResult(updated, parsed.profiles, parsed.skippedLines)
        } catch (error: Exception) {
            store.updateSubscription(
                existing.copy(lastError = error.message ?: "Update failed")
            )
            throw error
        }
    }

    fun deleteSubscription(subscriptionId: String) {
        store.deleteSubscription(subscriptionId)
    }

    fun importManualLink(rawLink: String): ProxyProfile {
        val parsed = ShareLinkParser().parse(
            rawLink = rawLink.trim(),
            subscriptionId = AppStore.MANUAL_SUBSCRIPTION_ID,
            sortOrder = 0
        ) ?: throw IllegalArgumentException("Unsupported or malformed share link")
        val manual = store.subscriptions.value.firstOrNull {
            it.id == AppStore.MANUAL_SUBSCRIPTION_ID
        }
        if (manual != null) {
            store.addProfile(parsed)
            store.updateSubscription(manual.copy(updatedAt = System.currentTimeMillis()))
        } else {
            val now = System.currentTimeMillis()
            val subscription = Subscription(
                id = AppStore.MANUAL_SUBSCRIPTION_ID,
                remark = "Manual imports",
                url = "",
                createdAt = now,
                updatedAt = now,
                isManual = true
            )
            store.upsertSubscription(subscription, listOf(parsed))
        }
        return parsed
    }

    private fun defaultRemark(url: String): String {
        val host = url.substringAfter("://", url).substringBefore('/').substringBefore(':')
        return host.ifBlank { "Subscription" }
    }
}

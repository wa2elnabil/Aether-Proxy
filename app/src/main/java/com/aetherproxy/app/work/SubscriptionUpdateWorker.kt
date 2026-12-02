package com.aetherproxy.app.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aetherproxy.app.AetherApp
import java.util.concurrent.TimeUnit

class SubscriptionUpdateWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = runCatching { (applicationContext as AetherApp).container }.getOrNull()
            ?: return Result.success()
        container.store.subscriptions.value
            .filterNot { it.isManual }
            .forEach { subscription ->
                val refreshed = runCatching {
                    container.subscriptionRepository.refreshSubscription(subscription.id)
                }.isSuccess
                if (refreshed) {
                    runCatching {
                        container.postUpdatePipeline.run(subscription.id, container.store.settings.value, null)
                    }
                }
            }
        return Result.success()
    }
}

object SubscriptionScheduler {
    private const val NAME = "aether-subscription-update"

    fun apply(context: Context, hours: Int) {
        val manager = WorkManager.getInstance(context)
        if (hours <= 0) {
            manager.cancelUniqueWork(NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<SubscriptionUpdateWorker>(hours.toLong(), TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        manager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

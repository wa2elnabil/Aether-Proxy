package com.aetherproxy.app

import android.app.Application
import android.content.ComponentName
import android.service.quicksettings.TileService
import com.aetherproxy.app.tile.QuickTileService
import com.aetherproxy.app.tile.ToggleWidgetProvider
import com.aetherproxy.app.work.SubscriptionScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.aetherproxy.app.di.AppContainer
import com.aetherproxy.app.util.ProcessUtils
import com.tencent.mmkv.MMKV

class AetherApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        MMKV.initialize(this)
        com.aetherproxy.app.util.DiagLog.installCrashHandler(this)
        com.aetherproxy.app.util.DiagLog.log(this, "process start (v${BuildConfig.VERSION_NAME})")
        if (!ProcessUtils.isVpnProcess(this)) {
            container = AppContainer(this)
            observeForSurfaces()
        }
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Keeps the Quick Settings tile / widget in sync and applies the update schedule. */
    private fun observeForSurfaces() {
        appScope.launch {
            container.vpnController.status.map { it.state }.distinctUntilChanged().collect {
                ToggleWidgetProvider.refresh(this@AetherApp)
                runCatching {
                    TileService.requestListeningState(
                        this@AetherApp,
                        ComponentName(this@AetherApp, QuickTileService::class.java)
                    )
                }
            }
        }
        appScope.launch {
            container.store.settings.map { it.autoUpdateHours }.distinctUntilChanged().collect {
                runCatching { SubscriptionScheduler.apply(this@AetherApp, it) }
            }
        }
    }
}

package com.example.data.worker

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.SyncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Observes device connectivity changes and automatically enqueues Drive sync work
 * when internet connectivity returns.
 */
@Singleton
class NetworkSyncMonitor @Inject constructor(
    private val connectivityManager: ConnectivityManager,
    private val syncRepository: SyncRepository,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            scope.launch {
                val settings = settingsRepository.observeSettings().first()
                if (settings.autoSyncEnabled) {
                    syncRepository.scheduleSyncWork(wifiOnly = settings.wifiOnlySync)
                }
            }
        }
    }

    fun startMonitoring() {
        if (registered) return
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, callback)
            registered = true
        }
    }
}

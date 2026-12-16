package com.locator.delivery.offline

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NetworkConnectivityLevel {
    ONLINE,
    LIMITED_CONNECTIVITY,
    OFFLINE
}

enum class SyncConnectivityState {
    ONLINE,
    LIMITED_CONNECTIVITY,
    OFFLINE,
    SYNC_PENDING,
    SYNCED,
    CONFLICT_NEEDS_REVIEW
}

interface ConnectivityObserver {
    val connectivity: StateFlow<NetworkConnectivityLevel>
}

class MutableConnectivityObserver(
    initialState: NetworkConnectivityLevel = NetworkConnectivityLevel.ONLINE
) : ConnectivityObserver {
    private val _connectivity = MutableStateFlow(initialState)
    override val connectivity: StateFlow<NetworkConnectivityLevel> = _connectivity.asStateFlow()

    fun setLevel(level: NetworkConnectivityLevel) {
        _connectivity.value = level
    }
}

class AndroidConnectivityObserver(context: Context) : ConnectivityObserver {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _connectivity = MutableStateFlow(readCurrentLevel())
    override val connectivity: StateFlow<NetworkConnectivityLevel> = _connectivity.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _connectivity.value = readCurrentLevel()
        }

        override fun onLost(network: Network) {
            _connectivity.value = readCurrentLevel()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _connectivity.value = evaluateCapabilities(networkCapabilities)
        }
    }

    init {
        runCatching { connectivityManager.registerDefaultNetworkCallback(callback) }
    }

    fun unregister() {
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
    }

    private fun readCurrentLevel(): NetworkConnectivityLevel {
        val active = connectivityManager.activeNetwork ?: return NetworkConnectivityLevel.OFFLINE
        val caps = connectivityManager.getNetworkCapabilities(active) ?: return NetworkConnectivityLevel.OFFLINE
        return evaluateCapabilities(caps)
    }

    private fun evaluateCapabilities(caps: NetworkCapabilities): NetworkConnectivityLevel {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) {
            return NetworkConnectivityLevel.OFFLINE
        }
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return if (validated) NetworkConnectivityLevel.ONLINE else NetworkConnectivityLevel.LIMITED_CONNECTIVITY
    }
}

fun deriveSyncConnectivityState(
    networkLevel: NetworkConnectivityLevel,
    pendingCount: Int,
    conflictCount: Int,
    syncedCount: Int
): SyncConnectivityState {
    if (conflictCount > 0) {
        return SyncConnectivityState.CONFLICT_NEEDS_REVIEW
    }
    if (networkLevel == NetworkConnectivityLevel.OFFLINE) {
        return SyncConnectivityState.OFFLINE
    }
    if (networkLevel == NetworkConnectivityLevel.LIMITED_CONNECTIVITY) {
        return if (pendingCount > 0) SyncConnectivityState.SYNC_PENDING else SyncConnectivityState.LIMITED_CONNECTIVITY
    }
    if (pendingCount > 0) {
        return SyncConnectivityState.SYNC_PENDING
    }
    return if (syncedCount > 0) SyncConnectivityState.SYNCED else SyncConnectivityState.ONLINE
}

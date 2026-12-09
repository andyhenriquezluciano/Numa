/*
 * Copyright (C) 2026 SFG545
 *
 * This file is part of Numa.
 *
 * Numa is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option) any
 * later version.
 *
 * Numa is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR
 * A PARTICULAR PURPOSE. See the GNU Affero General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with Numa. If not, see <https://www.gnu.org/licenses/>.
 */

package dev.sfg.numa.mobile.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Observes network connectivity status in real-time.
 */
class NetworkMonitor(context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkIsOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()
    private val _validatedConnection = MutableStateFlow<Long?>(null)
    /** Identifier for the current period of verified internet access, or null while offline. */
    val validatedConnection: StateFlow<Long?> = _validatedConnection.asStateFlow()

    fun checkIsOnline(): Boolean {
        val cm = connectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private val _isMetered = MutableStateFlow(connectivityManager?.isActiveNetworkMetered == true)

    /** True while the default network is cellular or otherwise metered. */
    val isMetered: StateFlow<Boolean> = _isMetered.asStateFlow()

    private val _isWifi = MutableStateFlow(false)
    val isWifi: StateFlow<Boolean> = _isWifi.asStateFlow()

    fun refresh(): Boolean {
        val network = connectivityManager?.activeNetwork
        val caps = network?.let { connectivityManager?.getNetworkCapabilities(it) }
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        _isWifi.value = online && caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        _isOnline.value = online
        updateValidatedConnection(caps)
        _isMetered.value = connectivityManager?.isActiveNetworkMetered == true
        return online
    }

    init {
        try {
            connectivityManager?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { refresh() }
                override fun onLost(network: Network) { refresh() }
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    if (network == connectivityManager.activeNetwork) {
                        _isOnline.value = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        updateValidatedConnection(capabilities)
                        _isMetered.value = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                        _isWifi.value = _isOnline.value && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    }
                }
            })
            refresh()
        } catch (error: Exception) {
            Log.w("NetworkMonitor", "Could not register default network callback", error)
        }
    }

    private fun updateValidatedConnection(capabilities: NetworkCapabilities?) {
        val validated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        _validatedConnection.update { previous -> if (validated) previous ?: System.nanoTime() else null }
    }
}

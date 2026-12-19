package com.prem.tejas.ai.modelmanager.data.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class NetworkStatus(
    val isConnected: Boolean,
    val isUnmeteredWifi: Boolean
)

interface NetworkPolicyChecker {
    fun currentStatus(): NetworkStatus
}

@Singleton
class AndroidNetworkPolicyChecker @Inject constructor(
    @ApplicationContext context: Context
) : NetworkPolicyChecker {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    override fun currentStatus(): NetworkStatus {
        val cm = connectivityManager ?: return NetworkStatus(isConnected = false, isUnmeteredWifi = false)
        val network = cm.activeNetwork ?: return NetworkStatus(isConnected = false, isUnmeteredWifi = false)
        val caps = cm.getNetworkCapabilities(network)
            ?: return NetworkStatus(isConnected = false, isUnmeteredWifi = false)
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return NetworkStatus(
            isConnected = hasInternet,
            isUnmeteredWifi = hasInternet && isWifi
        )
    }
}

interface DownloadServiceController {
    fun onDownloadStarted(modelId: String, displayName: String)
    fun onDownloadProgress(modelId: String, displayName: String, progressPercent: Int)
    fun onDownloadFinished(modelId: String, remainingActiveDownloads: Int)
}


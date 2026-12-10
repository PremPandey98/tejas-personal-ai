package com.prem.tejas.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.TelephonyManager
import com.prem.tejas.domain.model.AdvancedNetworkInfo
import com.prem.tejas.domain.model.MobileNetworkInfo
import com.prem.tejas.domain.model.NetworkConnectionType
import com.prem.tejas.domain.model.NetworkGeneration
import com.prem.tejas.domain.model.NetworkOverview
import com.prem.tejas.domain.model.NetworkQualityInfo
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.WifiNetworkInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidNetworkDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context
) {

    private val connectivityManager: ConnectivityManager?
        get() = context.getSystemService(ConnectivityManager::class.java)

    private val wifiManager: WifiManager?
        get() = context.applicationContext.getSystemService(WifiManager::class.java)

    private val telephonyManager: TelephonyManager?
        get() = context.getSystemService(TelephonyManager::class.java)

    fun readSnapshot(): NetworkSnapshot {
        val cm = connectivityManager
        val activeNetwork = runCatching { cm?.activeNetwork }.getOrNull()
        val capabilities = activeNetwork?.let { runCatching { cm?.getNetworkCapabilities(it) }.getOrNull() }
        val linkProperties = activeNetwork?.let { runCatching { cm?.getLinkProperties(it) }.getOrNull() }

        val overview = buildOverview(activeNetwork, capabilities)
        val wifi = buildWifiInfo(overview, capabilities)
        val mobile = buildMobileInfo(overview, capabilities)
        val quality = buildQualityInfo(capabilities)
        val advanced = buildAdvancedInfo(linkProperties)

        return NetworkSnapshot(
            overview = overview,
            wifi = wifi,
            mobile = mobile,
            quality = quality,
            advanced = advanced,
            refreshedAtMillis = System.currentTimeMillis()
        )
    }

    private fun buildOverview(
        activeNetwork: Network?,
        capabilities: NetworkCapabilities?
    ): NetworkOverview {
        if (activeNetwork == null || capabilities == null) {
            return NetworkOverview(
                isConnected = false,
                connectionType = NetworkConnectionType.NONE,
                hasInternetCapability = false,
                isInternetValidated = false,
                isMetered = null,
                isNotRestricted = null,
                isCaptivePortal = null,
                isSuspended = null,
                isVpnActive = false,
                transports = emptyList()
            )
        }

        val hasWifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val hasCellular = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val hasEthernet = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val hasVpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        val hasOther = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_LOWPAN) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI_AWARE)

        val transports = buildList {
            if (hasWifi) add("Wi-Fi")
            if (hasCellular) add("Cellular")
            if (hasEthernet) add("Ethernet")
            if (hasVpn) add("VPN")
            if (hasOther) add("Other")
        }

        val connectionType = NetworkMapper.detectConnectionType(
            hasWifi = hasWifi,
            hasCellular = hasCellular,
            hasEthernet = hasEthernet,
            hasVpn = hasVpn,
            hasOther = hasOther
        )

        val isSuspended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        } else {
            null
        }

        return NetworkOverview(
            isConnected = true,
            connectionType = connectionType,
            hasInternetCapability = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            isInternetValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            isMetered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            isNotRestricted = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED),
            isCaptivePortal = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
            isSuspended = isSuspended,
            isVpnActive = hasVpn,
            transports = transports
        )
    }

    @Suppress("DEPRECATION")
    private fun buildWifiInfo(
        overview: NetworkOverview,
        capabilities: NetworkCapabilities?
    ): WifiNetworkInfo {
        val isWifiEnabled = runCatching { wifiManager?.isWifiEnabled }.getOrNull()
        val isWifiConnected = overview.isConnected &&
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        if (!isWifiConnected) {
            return WifiNetworkInfo(
                isWifiEnabled = isWifiEnabled,
                isWifiConnected = false,
                linkSpeedMbps = null,
                frequencyBand = null,
                frequencyMhz = null,
                rssiDbm = null,
                securityType = null
            )
        }

        val transportWifi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            capabilities?.transportInfo as? WifiInfo
        } else {
            null
        }
        val legacyWifi = runCatching { wifiManager?.connectionInfo }.getOrNull()
        val wifiInfo = transportWifi ?: legacyWifi

        val linkSpeed = NetworkMapper.sanitizePositiveInt(wifiInfo?.linkSpeed)
        val freq = NetworkMapper.sanitizePositiveInt(wifiInfo?.frequency)
        val rssiFromInfo = NetworkMapper.sanitizeRssiDbm(wifiInfo?.rssi)
        val rssiFromCaps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            NetworkMapper.sanitizeRssiDbm(capabilities?.signalStrength)
        } else {
            null
        }
        val security = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            NetworkMapper.mapWifiSecurityType(wifiInfo?.currentSecurityType)
        } else {
            null
        }

        return WifiNetworkInfo(
            isWifiEnabled = isWifiEnabled,
            isWifiConnected = true,
            linkSpeedMbps = linkSpeed,
            frequencyBand = NetworkMapper.mapFrequencyToBand(freq),
            frequencyMhz = freq,
            rssiDbm = rssiFromInfo ?: rssiFromCaps,
            securityType = security
        )
    }

    private fun buildMobileInfo(
        overview: NetworkOverview,
        capabilities: NetworkCapabilities?
    ): MobileNetworkInfo {
        val isCellularConnected = overview.isConnected &&
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val isMobileDataEnabled = runCatching { telephonyManager?.isDataEnabled }.getOrNull()

        if (!isCellularConnected) {
            return MobileNetworkInfo(
                isCellularConnected = false,
                isMobileDataEnabled = isMobileDataEnabled,
                generation = NetworkGeneration.UNKNOWN,
                isRoaming = null,
                signalStrengthDbm = null
            )
        }

        val dataType = runCatching { telephonyManager?.dataNetworkType }.getOrNull()
        val generation = NetworkMapper.mapNetworkGeneration(dataType)
        val isRoaming = capabilities?.let {
            !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)
        }
        val signalDbm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            NetworkMapper.sanitizeRssiDbm(capabilities?.signalStrength)
        } else {
            null
        }

        return MobileNetworkInfo(
            isCellularConnected = true,
            isMobileDataEnabled = isMobileDataEnabled,
            generation = generation,
            isRoaming = isRoaming,
            signalStrengthDbm = signalDbm
        )
    }

    private fun buildQualityInfo(capabilities: NetworkCapabilities?): NetworkQualityInfo {
        if (capabilities == null) {
            return NetworkQualityInfo(
                downstreamBandwidthKbps = null,
                upstreamBandwidthKbps = null,
                capabilitiesSummary = emptyList()
            )
        }

        val caps = buildList {
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) add("Internet")
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) add("Validated")
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) add("Unmetered")
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)) add("Unrestricted")
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) add("Captive Portal")
        }

        return NetworkQualityInfo(
            downstreamBandwidthKbps = NetworkMapper.sanitizeBandwidthKbps(capabilities.linkDownstreamBandwidthKbps),
            upstreamBandwidthKbps = NetworkMapper.sanitizeBandwidthKbps(capabilities.linkUpstreamBandwidthKbps),
            capabilitiesSummary = caps
        )
    }

    private fun buildAdvancedInfo(linkProperties: LinkProperties?): AdvancedNetworkInfo {
        if (linkProperties == null) {
            return AdvancedNetworkInfo(
                interfaceName = null,
                localAddresses = emptyList(),
                dnsServers = emptyList(),
                privateDnsActive = null,
                privateDnsServerName = null,
                mtu = null
            )
        }

        val addresses = linkProperties.linkAddresses
            .mapNotNull { it.address?.hostAddress?.let { host -> "$host/${it.prefixLength}" } }
        val dns = linkProperties.dnsServers
            .mapNotNull { it.hostAddress }
        val privateDnsActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            linkProperties.isPrivateDnsActive
        } else {
            null
        }
        val privateDnsName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            linkProperties.privateDnsServerName?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            NetworkMapper.sanitizePositiveInt(linkProperties.mtu)
        } else {
            null
        }

        return AdvancedNetworkInfo(
            interfaceName = linkProperties.interfaceName?.takeIf { it.isNotBlank() },
            localAddresses = addresses,
            dnsServers = dns,
            privateDnsActive = privateDnsActive,
            privateDnsServerName = privateDnsName,
            mtu = mtu
        )
    }

    fun observeNetworkChanges(): Flow<NetworkSnapshot> = callbackFlow {
        trySend(readSnapshot())

        val cm = connectivityManager
        if (cm == null) {
            awaitClose { }
            return@callbackFlow
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(readSnapshot())
            }

            override fun onLost(network: Network) {
                trySend(readSnapshot())
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                trySend(readSnapshot())
            }

            override fun onLinkPropertiesChanged(
                network: Network,
                linkProperties: LinkProperties
            ) {
                trySend(readSnapshot())
            }
        }

        val registered = runCatching {
            cm.registerDefaultNetworkCallback(callback)
        }.isSuccess

        awaitClose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }
}


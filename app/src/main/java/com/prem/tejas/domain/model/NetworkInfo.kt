package com.prem.tejas.domain.model

import androidx.compose.runtime.Immutable

enum class NetworkConnectionType {
    WIFI,
    CELLULAR,
    ETHERNET,
    VPN,
    OTHER,
    NONE
}

enum class NetworkGeneration {
    GEN_2G,
    GEN_3G,
    GEN_4G,
    GEN_5G,
    UNKNOWN
}

@Immutable
data class NetworkOverview(
    val isConnected: Boolean,
    val connectionType: NetworkConnectionType,
    val hasInternetCapability: Boolean,
    val isInternetValidated: Boolean,
    val isMetered: Boolean?,
    val isNotRestricted: Boolean?,
    val isCaptivePortal: Boolean?,
    val isSuspended: Boolean?,
    val isVpnActive: Boolean,
    val transports: List<String>
)

@Immutable
data class WifiNetworkInfo(
    val isWifiEnabled: Boolean?,
    val isWifiConnected: Boolean,
    val linkSpeedMbps: Int?,
    val frequencyBand: String?,
    val frequencyMhz: Int?,
    val rssiDbm: Int?,
    val securityType: String?
)

@Immutable
data class MobileNetworkInfo(
    val isCellularConnected: Boolean,
    val isMobileDataEnabled: Boolean?,
    val generation: NetworkGeneration,
    val isRoaming: Boolean?,
    val signalStrengthDbm: Int?
)

@Immutable
data class NetworkQualityInfo(
    val downstreamBandwidthKbps: Int?,
    val upstreamBandwidthKbps: Int?,
    val capabilitiesSummary: List<String>
)

@Immutable
data class AdvancedNetworkInfo(
    val interfaceName: String?,
    val localAddresses: List<String>,
    val dnsServers: List<String>,
    val privateDnsActive: Boolean?,
    val privateDnsServerName: String?,
    val mtu: Int?
)

@Immutable
data class NetworkSnapshot(
    val overview: NetworkOverview,
    val wifi: WifiNetworkInfo,
    val mobile: MobileNetworkInfo,
    val quality: NetworkQualityInfo,
    val advanced: AdvancedNetworkInfo,
    val refreshedAtMillis: Long
)


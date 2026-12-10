package com.prem.tejas.data.network

import android.net.wifi.WifiInfo
import android.os.Build
import android.telephony.TelephonyManager
import com.prem.tejas.domain.model.NetworkConnectionType
import com.prem.tejas.domain.model.NetworkGeneration
import java.util.Locale

object NetworkMapper {

    fun detectConnectionType(
        hasWifi: Boolean,
        hasCellular: Boolean,
        hasEthernet: Boolean,
        hasVpn: Boolean,
        hasOther: Boolean
    ): NetworkConnectionType = when {
        hasVpn -> NetworkConnectionType.VPN
        hasWifi -> NetworkConnectionType.WIFI
        hasCellular -> NetworkConnectionType.CELLULAR
        hasEthernet -> NetworkConnectionType.ETHERNET
        hasOther -> NetworkConnectionType.OTHER
        else -> NetworkConnectionType.NONE
    }

    fun mapFrequencyToBand(frequencyMhz: Int?): String? {
        if (frequencyMhz == null || frequencyMhz <= 0) return null
        return when (frequencyMhz) {
            in 2400..2500 -> "2.4 GHz"
            in 4900..5900 -> "5 GHz"
            in 5925..7125 -> "6 GHz"
            else -> null
        }
    }

    fun mapWifiSecurityType(securityType: Int?): String? {
        if (securityType == null) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return when (securityType) {
            WifiInfo.SECURITY_TYPE_OPEN -> "Open"
            WifiInfo.SECURITY_TYPE_WEP -> "WEP"
            WifiInfo.SECURITY_TYPE_PSK -> "WPA2/WPA3-PSK"
            WifiInfo.SECURITY_TYPE_EAP -> "WPA2-Enterprise (EAP)"
            WifiInfo.SECURITY_TYPE_SAE -> "WPA3-SAE"
            WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE -> "WPA3-Enterprise"
            WifiInfo.SECURITY_TYPE_OWE -> "Enhanced Open (OWE)"
            else -> null
        }
    }

    @Suppress("DEPRECATION")
    fun mapNetworkGeneration(networkType: Int?): NetworkGeneration = when (networkType) {
        TelephonyManager.NETWORK_TYPE_GPRS,
        TelephonyManager.NETWORK_TYPE_EDGE,
        TelephonyManager.NETWORK_TYPE_CDMA,
        TelephonyManager.NETWORK_TYPE_1xRTT,
        TelephonyManager.NETWORK_TYPE_IDEN,
        TelephonyManager.NETWORK_TYPE_GSM -> NetworkGeneration.GEN_2G

        TelephonyManager.NETWORK_TYPE_UMTS,
        TelephonyManager.NETWORK_TYPE_EVDO_0,
        TelephonyManager.NETWORK_TYPE_EVDO_A,
        TelephonyManager.NETWORK_TYPE_HSDPA,
        TelephonyManager.NETWORK_TYPE_HSUPA,
        TelephonyManager.NETWORK_TYPE_HSPA,
        TelephonyManager.NETWORK_TYPE_EVDO_B,
        TelephonyManager.NETWORK_TYPE_EHRPD,
        TelephonyManager.NETWORK_TYPE_HSPAP,
        TelephonyManager.NETWORK_TYPE_TD_SCDMA -> NetworkGeneration.GEN_3G

        TelephonyManager.NETWORK_TYPE_LTE,
        TelephonyManager.NETWORK_TYPE_IWLAN -> NetworkGeneration.GEN_4G

        TelephonyManager.NETWORK_TYPE_NR -> NetworkGeneration.GEN_5G
        else -> NetworkGeneration.UNKNOWN
    }

    fun sanitizeBandwidthKbps(kbps: Int?): Int? =
        kbps?.takeIf { it > 0 }

    fun sanitizeRssiDbm(rssi: Int?): Int? =
        rssi?.takeIf { it in -127..-1 }

    fun sanitizePositiveInt(value: Int?): Int? =
        value?.takeIf { it > 0 }

    fun formatBandwidthKbps(kbps: Int?): String {
        if (kbps == null || kbps <= 0) return "Not available"
        return if (kbps >= 1000) {
            String.format(Locale.US, "%.1f Mbps", kbps / 1000.0)
        } else {
            "$kbps Kbps"
        }
    }
}


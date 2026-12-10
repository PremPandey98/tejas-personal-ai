package com.prem.tejas.data.network

import android.telephony.TelephonyManager
import com.prem.tejas.domain.model.NetworkConnectionType
import com.prem.tejas.domain.model.NetworkGeneration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkMapperTest {

    @Test
    fun detectConnectionType_prioritizesVpnAndMapsAllTransports() {
        assertEquals(
            NetworkConnectionType.VPN,
            NetworkMapper.detectConnectionType(
                hasWifi = true,
                hasCellular = false,
                hasEthernet = false,
                hasVpn = true,
                hasOther = false
            )
        )
        assertEquals(
            NetworkConnectionType.WIFI,
            NetworkMapper.detectConnectionType(
                hasWifi = true,
                hasCellular = false,
                hasEthernet = false,
                hasVpn = false,
                hasOther = false
            )
        )
        assertEquals(
            NetworkConnectionType.CELLULAR,
            NetworkMapper.detectConnectionType(
                hasWifi = false,
                hasCellular = true,
                hasEthernet = false,
                hasVpn = false,
                hasOther = false
            )
        )
        assertEquals(
            NetworkConnectionType.ETHERNET,
            NetworkMapper.detectConnectionType(
                hasWifi = false,
                hasCellular = false,
                hasEthernet = true,
                hasVpn = false,
                hasOther = false
            )
        )
        assertEquals(
            NetworkConnectionType.OTHER,
            NetworkMapper.detectConnectionType(
                hasWifi = false,
                hasCellular = false,
                hasEthernet = false,
                hasVpn = false,
                hasOther = true
            )
        )
        assertEquals(
            NetworkConnectionType.NONE,
            NetworkMapper.detectConnectionType(
                hasWifi = false,
                hasCellular = false,
                hasEthernet = false,
                hasVpn = false,
                hasOther = false
            )
        )
    }

    @Test
    fun mapFrequencyToBand_maps24_5_6GhzAndNull() {
        assertEquals("2.4 GHz", NetworkMapper.mapFrequencyToBand(2437))
        assertEquals("5 GHz", NetworkMapper.mapFrequencyToBand(5180))
        assertEquals("6 GHz", NetworkMapper.mapFrequencyToBand(6115))
        assertNull(NetworkMapper.mapFrequencyToBand(-1))
        assertNull(NetworkMapper.mapFrequencyToBand(null))
    }

    @Test
    fun mapNetworkGeneration_maps2G3G4G5GAndUnknown() {
        assertEquals(NetworkGeneration.GEN_2G, NetworkMapper.mapNetworkGeneration(TelephonyManager.NETWORK_TYPE_EDGE))
        assertEquals(NetworkGeneration.GEN_3G, NetworkMapper.mapNetworkGeneration(TelephonyManager.NETWORK_TYPE_HSPA))
        assertEquals(NetworkGeneration.GEN_4G, NetworkMapper.mapNetworkGeneration(TelephonyManager.NETWORK_TYPE_LTE))
        assertEquals(NetworkGeneration.GEN_5G, NetworkMapper.mapNetworkGeneration(TelephonyManager.NETWORK_TYPE_NR))
        assertEquals(NetworkGeneration.UNKNOWN, NetworkMapper.mapNetworkGeneration(null))
        assertEquals(NetworkGeneration.UNKNOWN, NetworkMapper.mapNetworkGeneration(TelephonyManager.NETWORK_TYPE_UNKNOWN))
    }

    @Test
    fun sanitizeAndFormatMetrics_handlesValidAndInvalidValues() {
        assertNull(NetworkMapper.sanitizeBandwidthKbps(0))
        assertNull(NetworkMapper.sanitizeBandwidthKbps(-100))
        assertEquals(54_000, NetworkMapper.sanitizeBandwidthKbps(54_000))
        assertEquals("54.0 Mbps", NetworkMapper.formatBandwidthKbps(54_000))
        assertEquals("512 Kbps", NetworkMapper.formatBandwidthKbps(512))
        assertEquals("Not available", NetworkMapper.formatBandwidthKbps(null))

        assertEquals(-55, NetworkMapper.sanitizeRssiDbm(-55))
        assertNull(NetworkMapper.sanitizeRssiDbm(0))
        assertNull(NetworkMapper.sanitizeRssiDbm(-200))
        assertNull(NetworkMapper.sanitizeRssiDbm(Int.MIN_VALUE))
    }
}


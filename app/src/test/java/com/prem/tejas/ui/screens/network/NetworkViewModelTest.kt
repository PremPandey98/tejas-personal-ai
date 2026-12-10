package com.prem.tejas.ui.screens.network

import com.prem.tejas.domain.model.AdvancedNetworkInfo
import com.prem.tejas.domain.model.MobileNetworkInfo
import com.prem.tejas.domain.model.NetworkConnectionType
import com.prem.tejas.domain.model.NetworkGeneration
import com.prem.tejas.domain.model.NetworkOverview
import com.prem.tejas.domain.model.NetworkQualityInfo
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.WifiNetworkInfo
import com.prem.tejas.domain.repository.NetworkRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NetworkViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeNetworkRepository
    private lateinit var viewModel: NetworkViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeNetworkRepository()
        viewModel = NetworkViewModel(fakeRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialState_updatesOnCallbackDrivenTransitions() = runTest {
        assertTrue(viewModel.uiState.value.isLoading)

        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        val initial = viewModel.uiState.value
        assertFalse(initial.isLoading)
        assertTrue(initial.snapshot!!.overview.isConnected)
        assertEquals(NetworkConnectionType.WIFI, initial.snapshot!!.overview.connectionType)
        assertTrue(initial.snapshot!!.overview.isInternetValidated)

        // Transition to disconnected
        fakeRepository.emit(
            sampleSnapshot(
                isConnected = false,
                connectionType = NetworkConnectionType.NONE,
                isInternetValidated = false,
                isMetered = null,
                isVpnActive = false,
                refreshedAtMillis = 2_000L
            )
        )
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.snapshot!!.overview.isConnected)
        assertEquals(NetworkConnectionType.NONE, viewModel.uiState.value.snapshot!!.overview.connectionType)

        // Transition to Cellular + VPN metered
        fakeRepository.emit(
            sampleSnapshot(
                isConnected = true,
                connectionType = NetworkConnectionType.VPN,
                isInternetValidated = true,
                isMetered = true,
                isVpnActive = true,
                refreshedAtMillis = 3_000L
            )
        )
        advanceUntilIdle()
        val vpnState = viewModel.uiState.value.snapshot!!.overview
        assertTrue(vpnState.isConnected)
        assertTrue(vpnState.isVpnActive)
        assertTrue(vpnState.isMetered == true)
        job.cancel()
    }

    @Test
    fun refreshAndToggleAdvanced_updatesState() = runTest {
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isAdvancedExpanded)
        viewModel.toggleAdvancedMetrics()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isAdvancedExpanded)

        fakeRepository.nextRefresh = sampleSnapshot(
            isConnected = true,
            connectionType = NetworkConnectionType.CELLULAR,
            isInternetValidated = false,
            isMetered = true,
            isVpnActive = false,
            refreshedAtMillis = 5_000L
        )
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(NetworkConnectionType.CELLULAR, viewModel.uiState.value.snapshot!!.overview.connectionType)
        assertFalse(viewModel.uiState.value.snapshot!!.overview.isInternetValidated)
        job.cancel()
    }

    @Test
    fun repositoryError_surfacesErrorMessage() = runTest {
        val failingRepo = FakeNetworkRepository(throwOnObserve = true)
        val failingVm = NetworkViewModel(failingRepo)
        val job = launch { failingVm.uiState.collect() }
        advanceUntilIdle()

        assertNotNull(failingVm.uiState.value.errorMessage)
        failingVm.dismissError()
        advanceUntilIdle()
        assertNull(failingVm.uiState.value.errorMessage)
        job.cancel()
    }

    private class FakeNetworkRepository(
        private val throwOnObserve: Boolean = false
    ) : NetworkRepository {
        private val updates = MutableStateFlow(sampleSnapshot())
        var nextRefresh: NetworkSnapshot = sampleSnapshot(refreshedAtMillis = 1_500L)

        fun emit(snapshot: NetworkSnapshot) {
            updates.value = snapshot
        }

        override fun observeNetworkUpdates(): Flow<NetworkSnapshot> {
            if (throwOnObserve) {
                return flow { throw IllegalStateException("ConnectivityManager error") }
            }
            return updates
        }

        override suspend fun getCurrentNetworkSnapshot(): NetworkSnapshot = nextRefresh
    }

    companion object {
        private fun sampleSnapshot(
            isConnected: Boolean = true,
            connectionType: NetworkConnectionType = NetworkConnectionType.WIFI,
            isInternetValidated: Boolean = true,
            isMetered: Boolean? = false,
            isVpnActive: Boolean = false,
            refreshedAtMillis: Long = 1_000L
        ) = NetworkSnapshot(
            overview = NetworkOverview(
                isConnected = isConnected,
                connectionType = connectionType,
                hasInternetCapability = isConnected,
                isInternetValidated = isInternetValidated,
                isMetered = isMetered,
                isNotRestricted = if (isConnected) true else null,
                isCaptivePortal = if (isConnected) false else null,
                isSuspended = if (isConnected) false else null,
                isVpnActive = isVpnActive,
                transports = if (isConnected) listOf(connectionType.name) else emptyList()
            ),
            wifi = WifiNetworkInfo(
                isWifiEnabled = true,
                isWifiConnected = connectionType == NetworkConnectionType.WIFI,
                linkSpeedMbps = if (connectionType == NetworkConnectionType.WIFI) 433 else null,
                frequencyBand = if (connectionType == NetworkConnectionType.WIFI) "5 GHz" else null,
                frequencyMhz = if (connectionType == NetworkConnectionType.WIFI) 5180 else null,
                rssiDbm = if (connectionType == NetworkConnectionType.WIFI) -52 else null,
                securityType = if (connectionType == NetworkConnectionType.WIFI) "WPA2/WPA3-PSK" else null
            ),
            mobile = MobileNetworkInfo(
                isCellularConnected = connectionType == NetworkConnectionType.CELLULAR,
                isMobileDataEnabled = true,
                generation = if (connectionType == NetworkConnectionType.CELLULAR) NetworkGeneration.GEN_5G else NetworkGeneration.UNKNOWN,
                isRoaming = false,
                signalStrengthDbm = null
            ),
            quality = NetworkQualityInfo(
                downstreamBandwidthKbps = if (isConnected) 85_000 else null,
                upstreamBandwidthKbps = if (isConnected) 22_000 else null,
                capabilitiesSummary = if (isConnected) listOf("Internet", "Validated") else emptyList()
            ),
            advanced = AdvancedNetworkInfo(
                interfaceName = if (isConnected) "wlan0" else null,
                localAddresses = if (isConnected) listOf("192.168.1.42/24") else emptyList(),
                dnsServers = if (isConnected) listOf("192.168.1.1") else emptyList(),
                privateDnsActive = false,
                privateDnsServerName = null,
                mtu = if (isConnected) 1500 else null
            ),
            refreshedAtMillis = refreshedAtMillis
        )
    }
}


package com.example.servermonitor.ui

import com.example.servermonitor.data.model.HistoryRange
import com.example.servermonitor.data.model.ServiceStatus
import com.example.servermonitor.data.repository.FakeServerRepository
import com.example.servermonitor.data.repository.ServerConfig
import com.example.servermonitor.data.repository.ServerConfigStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class ServerMonitorViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private class InMemoryConfigStore(
        initial: ServerConfig = ServerConfig()
    ) : ServerConfigStore {
        var stored: ServerConfig = initial
        override fun load(): ServerConfig = stored
        override fun save(config: ServerConfig) {
            stored = config
        }
    }

    private fun createViewModel(store: ServerConfigStore = InMemoryConfigStore()): ServerMonitorViewModel {
        return ServerMonitorViewModel(
            configStore = store,
            metricsHistoryDao = null,
            alertNotifier = null,
            onWidgetSync = null,
            autoRefreshIntervalMs = 0L,
            repositoryFactory = { FakeServerRepository(simulatedLatencyMs = 0L) }
        )
    }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialLoad_populatesServerAndServicesAndHistory() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.server)
        assertEquals(9, state.services.size)
        assertEquals(1, state.cpuHistory.size)
        assertEquals(1, state.memoryHistory.size)
    }

    @Test
    fun pauseAndStartService_updatesStatus() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.pauseService("nginx")
        advanceUntilIdle()
        assertEquals(
            ServiceStatus.PAUSED,
            vm.uiState.value.services.first { it.id == "nginx" }.status
        )

        vm.startService("nginx")
        advanceUntilIdle()
        assertEquals(
            ServiceStatus.RUNNING,
            vm.uiState.value.services.first { it.id == "nginx" }.status
        )
    }

    @Test
    fun restartService_resetsUptime() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.restartService("nginx")
        advanceUntilIdle()
        val nginx = vm.uiState.value.services.first { it.id == "nginx" }
        assertEquals(ServiceStatus.RUNNING, nginx.status)
        assertEquals("0m", nginx.uptime)
    }

    @Test
    fun updateService_bumpsVersionAndClearsUpdateFlag() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.updateService("nginx")
        advanceUntilIdle()

        val nginx = vm.uiState.value.services.first { it.id == "nginx" }
        assertEquals("1.27.3", nginx.currentVersion)
        assertNull(nginx.availableUpdateVersion)
        assertFalse(nginx.hasUpdate)
    }

    @Test
    fun updateAllServices_updatesAllOutdatedServices() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()
        assertEquals(3, vm.uiState.value.updatableCount)

        vm.updateAllServices()
        advanceUntilIdle()

        assertEquals(0, vm.uiState.value.updatableCount)
        assertFalse(vm.uiState.value.isUpdatingAll)
    }

    @Test
    fun openHostTools_loadsProcessesAndToolsInfo() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.openHostTools()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.showHostToolsSheet)
        assertTrue(vm.uiState.value.hostProcesses.isNotEmpty())
        assertNotNull(vm.uiState.value.hostToolsInfo)
        vm.dismissHostTools()
        assertFalse(vm.uiState.value.showHostToolsSheet)
    }

    @Test
    fun filterUpdates_returnsOnlyServicesWithUpdates() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.setFilter(ServiceFilter.UPDATES)
        val filtered = vm.uiState.value.filteredServices
        assertEquals(3, filtered.size)
        assertEquals(setOf("jellyfin", "mariadb_server", "nginx"), filtered.map { it.id }.toSet())
    }

    @Test
    fun openFullLogs_loadsServiceLogs() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.openFullLogs("pihole")
        advanceUntilIdle()

        assertEquals("pihole", vm.uiState.value.logsServiceId)
        assertTrue(vm.uiState.value.fullLogs.isNotEmpty())
        vm.dismissFullLogs()
        assertNull(vm.uiState.value.logsServiceId)
    }

    @Test
    fun pruneDockerImages_updatesSnackbar() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.pruneDockerImages()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.snackbarMessage?.contains("reclaimed") == true)
    }

    @Test
    fun selectHistoryRange_loadsHistoricalMetrics() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.selectHistoryRange(HistoryRange.TWENTY_FOUR_HOURS)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(HistoryRange.TWENTY_FOUR_HOURS, state.selectedHistoryRange)
        assertTrue(state.displayedCpuHistory.size > 1)
        assertTrue(state.displayedMemoryHistory.size > 1)
    }

    @Test
    fun selectService_loadsContainerInspectInfo() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.selectService("jellyfin")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("jellyfin", state.selectedServiceId)
        assertNotNull(state.inspectInfo)
        assertTrue(state.inspectInfo!!.mounts.isNotEmpty())
        assertTrue(state.inspectInfo!!.env.any { it.key == "API_TOKEN" && it.value == "••••••" })
        vm.dismissServiceDetail()
        assertNull(vm.uiState.value.inspectInfo)
    }

    @Test
    fun saveServerConfig_persistsAndClosesSheet() = runTest {
        val store = InMemoryConfigStore()
        val vm = createViewModel(store)
        advanceUntilIdle()

        vm.openConfigSheet()
        val newConfig = ServerConfig(
            baseUrl = "http://192.168.1.99:8085",
            authToken = "secret-token",
            useDemoMode = false
        )
        vm.saveServerConfig(newConfig)
        advanceUntilIdle()

        assertEquals(newConfig, store.stored)
        assertEquals(newConfig, vm.uiState.value.serverConfig)
        assertFalse(vm.uiState.value.showConfigSheet)
    }
}

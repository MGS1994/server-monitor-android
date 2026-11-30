package com.example.servermonitor.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.servermonitor.data.local.MetricsHistoryDao
import com.example.servermonitor.data.local.MetricsHistoryDatabase
import com.example.servermonitor.data.local.MetricsHistoryEntity
import com.example.servermonitor.data.model.ContainerInspectInfo
import com.example.servermonitor.data.model.HistoryRange
import com.example.servermonitor.data.model.HostProcess
import com.example.servermonitor.data.model.HostToolsInfo
import com.example.servermonitor.data.model.ServerSnapshot
import com.example.servermonitor.data.model.ServerStatus
import com.example.servermonitor.data.model.ServiceInfo
import com.example.servermonitor.data.model.ServiceStatus
import com.example.servermonitor.data.repository.FakeServerRepository
import com.example.servermonitor.data.repository.HttpServerRepository
import com.example.servermonitor.data.repository.ServerConfig
import com.example.servermonitor.data.repository.ServerConfigStore
import com.example.servermonitor.data.repository.ServerRepository
import com.example.servermonitor.data.repository.SharedPrefsServerConfigStore
import com.example.servermonitor.notifications.AndroidServerAlertNotifier
import com.example.servermonitor.notifications.ServerAlertNotifier
import com.example.servermonitor.widget.ServerMonitorWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

enum class ServiceFilter(val label: String) {
    ALL("All"),
    RUNNING("Running"),
    PAUSED("Paused"),
    UPDATES("Updates")
}

data class ServerMonitorUiState(
    val server: ServerStatus? = null,
    val services: List<ServiceInfo> = emptyList(),
    val selectedServiceId: String? = null,
    val filter: ServiceFilter = ServiceFilter.ALL,
    val searchQuery: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isPruning: Boolean = false,
    val isUpdatingAll: Boolean = false,
    val busyServiceIds: Set<String> = emptySet(),
    val snackbarMessage: String? = null,
    val connectionError: String? = null,
    val serverConfig: ServerConfig = ServerConfig(),
    val showConfigSheet: Boolean = false,
    val logsServiceId: String? = null,
    val fullLogs: List<String> = emptyList(),
    val isLoadingLogs: Boolean = false,
    val activeAlertBanner: String? = null,
    val cpuHistory: List<Float> = emptyList(),
    val memoryHistory: List<Float> = emptyList(),
    val selectedHistoryRange: HistoryRange = HistoryRange.LIVE,
    val historicalCpu: List<Float> = emptyList(),
    val historicalMemory: List<Float> = emptyList(),
    val isLoadingHistory: Boolean = false,
    val serviceCpuHistory: Map<String, List<Float>> = emptyMap(),
    val showHostToolsSheet: Boolean = false,
    val hostProcesses: List<HostProcess> = emptyList(),
    val hostToolsInfo: HostToolsInfo? = null,
    val isLoadingHostTools: Boolean = false,
    val inspectInfo: ContainerInspectInfo? = null,
    val isLoadingInspect: Boolean = false,
    val detailBackupInfo: com.example.servermonitor.data.model.ServiceBackupInfo? = null,
    val pendingBackupServiceId: String? = null,
    val pendingBackupInfo: com.example.servermonitor.data.model.ServiceBackupInfo? = null,
    val showDockerResourcesSheet: Boolean = false,
    val dockerResources: com.example.servermonitor.data.model.DockerResourcesInfo? = null,
    val isLoadingDockerResources: Boolean = false,
    val execOutput: String? = null,
    val isExecutingCommand: Boolean = false,
    val isUpdatingAgent: Boolean = false,
    val groupByCompose: Boolean = false,
    val pendingCascadeRestartServiceId: String? = null,
    val pendingCascadeDependents: List<String> = emptyList(),
    val showDiskCleanupDialog: Boolean = false,
    val isLoadingDiskCleanup: Boolean = false,
    val isExecutingDiskCleanup: Boolean = false,
    val diskCleanupPreview: com.example.servermonitor.data.model.DiskCleanupPreview? = null,
    val isCheckingDockerUpdates: Boolean = false,
    val alertsMutedUntilMs: Long = 0L,
    val backgroundAlertsEnabled: Boolean = true,
    val backgroundIntervalMinutes: Long = 15L
) {
    val selectedService: ServiceInfo?
        get() = selectedServiceId?.let { id -> services.find { it.id == id } }

    val logsServiceName: String?
        get() = logsServiceId?.let { id -> services.find { it.id == id }?.name ?: id }

    val updatableCount: Int
        get() = services.count { it.hasUpdate }

    val displayedCpuHistory: List<Float>
        get() = if (selectedHistoryRange == HistoryRange.LIVE) cpuHistory else historicalCpu

    val displayedMemoryHistory: List<Float>
        get() = if (selectedHistoryRange == HistoryRange.LIVE) memoryHistory else historicalMemory

    val filteredServices: List<ServiceInfo>
        get() {
            val query = searchQuery.trim().lowercase()
            val matched = services.filter { service ->
                val matchesFilter = when (filter) {
                    ServiceFilter.ALL -> true
                    ServiceFilter.RUNNING -> service.status == ServiceStatus.RUNNING
                    ServiceFilter.PAUSED -> service.status == ServiceStatus.PAUSED || service.status == ServiceStatus.STOPPED
                    ServiceFilter.UPDATES -> service.hasUpdate
                }
                val matchesQuery = query.isEmpty() ||
                    service.name.lowercase().contains(query) ||
                    service.description.lowercase().contains(query)
                matchesFilter && matchesQuery
            }
            val pinned = serverConfig.pinnedServiceIds
            return when (serverConfig.sortOrder) {
                com.example.servermonitor.data.repository.ServiceSortOrder.PINNED -> {
                    val pinnedIndex = pinned.withIndex().associate { it.value to it.index }
                    matched.sortedWith(
                        compareBy<ServiceInfo> { pinnedIndex[it.id] ?: Int.MAX_VALUE }
                    )
                }
                com.example.servermonitor.data.repository.ServiceSortOrder.NAME_ASC ->
                    matched.sortedBy { it.name.lowercase() }
                com.example.servermonitor.data.repository.ServiceSortOrder.RUNNING_FIRST ->
                    matched.sortedBy {
                        when (it.status) {
                            ServiceStatus.RUNNING -> 0
                            ServiceStatus.UPDATING -> 1
                            ServiceStatus.PAUSED -> 2
                            ServiceStatus.STOPPED -> 3
                            ServiceStatus.ERROR -> 4
                        }
                    }
                com.example.servermonitor.data.repository.ServiceSortOrder.CPU_DESC ->
                    matched.sortedByDescending { it.cpuPercent }
                com.example.servermonitor.data.repository.ServiceSortOrder.MEMORY_DESC ->
                    matched.sortedByDescending { it.memoryMb }
            }
        }
}

class ServerMonitorViewModel(
    private val configStore: ServerConfigStore? = null,
    private val metricsHistoryDao: MetricsHistoryDao? = null,
    private val alertNotifier: ServerAlertNotifier? = null,
    private val onWidgetSync: ((ServerSnapshot) -> Unit)? = null,
    private val autoRefreshIntervalMs: Long = 2_000L,
    private val appContext: Context? = null,
    private val repositoryFactory: (ServerConfig) -> ServerRepository = { cfg ->
        if (cfg.useDemoMode) {
            FakeServerRepository()
        } else if (cfg.connectionMode == com.example.servermonitor.data.repository.ConnectionMode.SSH && cfg.sshHost.isNotBlank()) {
            com.example.servermonitor.data.repository.SshServerRepository(cfg)
        } else if (cfg.normalizedBaseUrl.isBlank()) {
            FakeServerRepository()
        } else {
            HttpServerRepository(cfg.normalizedBaseUrl, cfg.authToken, cfg.normalizedFallbackUrl)
        }
    }
) : ViewModel() {

    private var currentConfig: ServerConfig = configStore?.load() ?: ServerConfig()
    private var repository: ServerRepository = repositoryFactory(currentConfig)
    private val lastServiceStatuses = mutableMapOf<String, ServiceStatus>()
    private val lastAlertTimestamps = mutableMapOf<String, Long>()
    private var lastWidgetSyncMs = 0L
    private var reconnectBackoffMs = autoRefreshIntervalMs.coerceAtLeast(2_000L)
    private var streamJob: Job? = null
    private var isScrolling = false
    private var pendingSnapshot: ServerSnapshot? = null

    private val _uiState = MutableStateFlow(
        ServerMonitorUiState(
            serverConfig = currentConfig,
            alertsMutedUntilMs = appContext?.let { com.example.servermonitor.notifications.AlertPreferences.getMutedUntilEpochMs(it) } ?: 0L,
            backgroundAlertsEnabled = appContext?.let { com.example.servermonitor.notifications.AlertPreferences.isBackgroundAlertsEnabled(it) } ?: true,
            backgroundIntervalMinutes = appContext?.let { com.example.servermonitor.notifications.AlertPreferences.getIntervalMinutes(it) } ?: 15L
        )
    )
    val uiState: StateFlow<ServerMonitorUiState> = _uiState.asStateFlow()

    init {
        loadSnapshot(initial = true)
        startRealtimeUpdates()
    }

    private fun effectiveRefreshIntervalMs(): Long {
        if (autoRefreshIntervalMs <= 0L) return 0L
        return if (autoRefreshIntervalMs == 2_000L) {
            (currentConfig.refreshIntervalSec.coerceAtLeast(2) * 1_000L)
        } else {
            autoRefreshIntervalMs
        }
    }

    fun setForegroundActive(active: Boolean) {
        if (active) {
            if (streamJob == null || streamJob?.isActive != true) {
                refresh()
                startRealtimeUpdates()
            }
        } else {
            streamJob?.cancel()
            streamJob = null
        }
    }

    fun startRealtimeUpdates() {
        streamJob?.cancel()
        val intervalMs = effectiveRefreshIntervalMs()
        if (intervalMs <= 0L) return

        streamJob = viewModelScope.launch {
            val sseFlow = if (intervalMs <= 2_000L) repository.observeSnapshots() else null
            if (sseFlow != null) {
                while (isActive) {
                    var receivedAny = false
                    sseFlow.collect { result ->
                        result
                            .onSuccess { snapshot ->
                                receivedAny = true
                                applySnapshotSuccess(snapshot)
                            }
                            .onFailure { err ->
                                applySnapshotFailure(err, silent = true)
                            }
                    }
                    val waitMs = if (receivedAny) 2_000L else reconnectBackoffMs
                    delay(waitMs)
                }
            } else {
                while (isActive) {
                    val waitMs = if (_uiState.value.connectionError != null) {
                        reconnectBackoffMs
                    } else {
                        effectiveRefreshIntervalMs().coerceAtLeast(2_000L)
                    }
                    delay(waitMs)
                    val state = _uiState.value
                    if (!state.isLoading &&
                        !state.isRefreshing &&
                        !state.isUpdatingAll &&
                        !state.showConfigSheet &&
                        state.busyServiceIds.isEmpty()
                    ) {
                        loadSnapshot(initial = false, silent = true)
                    }
                }
            }
        }
    }

    fun refresh() {
        loadSnapshot(initial = false, silent = false)
    }

    private fun loadSnapshot(initial: Boolean, silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update {
                    if (initial) it.copy(isLoading = true, connectionError = null)
                    else it.copy(isRefreshing = true, connectionError = null)
                }
            }
            repository.fetchSnapshot()
                .onSuccess { snapshot -> applySnapshotSuccess(snapshot) }
                .onFailure { err -> applySnapshotFailure(err, silent = silent) }
        }
    }

    fun setScrolling(scrolling: Boolean) {
        isScrolling = scrolling
        if (!scrolling) {
            pendingSnapshot?.let { snap ->
                pendingSnapshot = null
                applySnapshotSuccess(snap)
            }
        }
    }

    private fun applySnapshotSuccess(snapshot: ServerSnapshot) {
        if (isScrolling) {
            pendingSnapshot = snapshot
            return
        }
        reconnectBackoffMs = autoRefreshIntervalMs.coerceAtLeast(2_000L)
        val banner = evaluateAlerts(snapshot)
        val now = System.currentTimeMillis()
        if (onWidgetSync != null && now - lastWidgetSyncMs >= 10_000L) {
            lastWidgetSyncMs = now
            viewModelScope.launch(Dispatchers.IO) {
                onWidgetSync.invoke(snapshot)
            }
        }
        _uiState.update { state ->
            val nextCpu = (state.cpuHistory + snapshot.server.cpuUsagePercent).takeLast(30)
            val nextMem = (state.memoryHistory + (snapshot.server.memoryUsageFraction * 100f)).takeLast(30)
            val nextSvcCpu = snapshot.services.associate { svc ->
                val prev = state.serviceCpuHistory[svc.id].orEmpty()
                svc.id to (prev + svc.cpuPercent).takeLast(30)
            }
            state.copy(
                server = snapshot.server,
                services = snapshot.services,
                isLoading = false,
                isRefreshing = false,
                connectionError = null,
                activeAlertBanner = banner,
                cpuHistory = nextCpu,
                memoryHistory = nextMem,
                serviceCpuHistory = nextSvcCpu
            )
        }
    }

    private fun applySnapshotFailure(err: Throwable, silent: Boolean) {
        reconnectBackoffMs = (reconnectBackoffMs * 2).coerceAtMost(60_000L)
        val message = err.message ?: "Failed to connect to server"
        _uiState.update {
            it.copy(
                isLoading = false,
                isRefreshing = false,
                connectionError = message,
                snackbarMessage = if (silent) it.snackbarMessage else message
            )
        }
    }

    fun selectHistoryRange(range: HistoryRange) {
        _uiState.update { it.copy(selectedHistoryRange = range) }
        if (range == HistoryRange.LIVE) return

        val serverKey = if (currentConfig.useDemoMode) "demo" else currentConfig.normalizedBaseUrl
        val sinceMs = System.currentTimeMillis() - range.durationMs

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHistory = true) }

            // 1. Load cached samples from Room immediately
            if (metricsHistoryDao != null) {
                val cached = metricsHistoryDao.getSamplesSince(serverKey, sinceMs)
                if (cached.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            historicalCpu = cached.map { s -> s.cpuPercent },
                            historicalMemory = cached.map { s -> s.memoryPercent }
                        )
                    }
                }
            }

            // 2. Sync fresh samples from server and cache in Room
            repository.fetchHistory(range)
                .onSuccess { samples ->
                    if (metricsHistoryDao != null && samples.isNotEmpty()) {
                        val entities = samples.map { s ->
                            MetricsHistoryEntity(
                                serverKey = serverKey,
                                timestampMs = s.timestampMs,
                                cpuPercent = s.cpuPercent,
                                memoryPercent = s.memoryPercent,
                                diskPercent = s.diskPercent,
                                networkInMbps = s.networkInMbps,
                                networkOutMbps = s.networkOutMbps
                            )
                        }
                        metricsHistoryDao.insertAll(entities)
                        metricsHistoryDao.pruneOlderThan(
                            System.currentTimeMillis() - HistoryRange.SEVEN_DAYS.durationMs
                        )
                    }
                    _uiState.update {
                        it.copy(
                            historicalCpu = samples.map { s -> s.cpuPercent },
                            historicalMemory = samples.map { s -> s.memoryPercent },
                            isLoadingHistory = false
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingHistory = false) }
                }
        }
    }

    private fun evaluateAlerts(snapshot: ServerSnapshot): String? {
        if (System.currentTimeMillis() < _uiState.value.alertsMutedUntilMs) {
            snapshot.services.forEach { lastServiceStatuses[it.id] = it.status }
            return null
        }
        val alerts = mutableListOf<String>()
        val server = snapshot.server

        if (server.diskUsageFraction >= 0.85f) {
            val msg = "Disk usage high (${(server.diskUsageFraction * 100).toInt()}%)"
            alerts += msg
            maybeNotify("disk_high", "Server Disk Alert", msg)
        }
        if (server.cpuUsagePercent >= 90f) {
            val msg = "CPU usage high (${server.cpuUsagePercent.toInt()}%)"
            alerts += msg
            maybeNotify("cpu_high", "Server CPU Alert", msg)
        }

        snapshot.services.forEach { svc ->
            val prev = lastServiceStatuses[svc.id]
            if (prev == ServiceStatus.RUNNING &&
                (svc.status == ServiceStatus.STOPPED || svc.status == ServiceStatus.ERROR)
            ) {
                val msg = "${svc.name} went ${svc.status.name.lowercase()}"
                alerts += msg
                maybeNotify("svc_${svc.id}", "Container Alert", msg)
            }
            if (svc.healthNote?.equals("unhealthy", ignoreCase = true) == true) {
                val msg = "${svc.name} is unhealthy"
                alerts += msg
                maybeNotify("unhealthy_${svc.id}", "Container Health Alert", msg)
            }
            lastServiceStatuses[svc.id] = svc.status
        }

        return alerts.firstOrNull()
    }

    private fun maybeNotify(key: String, title: String, message: String) {
        if (!currentConfig.alertsEnabled || alertNotifier == null) return
        val now = System.currentTimeMillis()
        val last = lastAlertTimestamps[key] ?: 0L
        if (now - last >= 5 * 60_000L) {
            lastAlertTimestamps[key] = now
            alertNotifier.notify(key, title, message)
        }
    }

    fun openConfigSheet() {
        _uiState.update { it.copy(showConfigSheet = true) }
    }

    fun dismissConfigSheet() {
        _uiState.update { it.copy(showConfigSheet = false) }
    }

    fun saveServerConfig(newConfig: ServerConfig) {
        configStore?.save(newConfig)
        currentConfig = newConfig
        lastServiceStatuses.clear()
        reconnectBackoffMs = autoRefreshIntervalMs.coerceAtLeast(2_000L)
        repository = repositoryFactory(newConfig)
        _uiState.update {
            it.copy(
                serverConfig = newConfig,
                showConfigSheet = false,
                server = null,
                services = emptyList(),
                selectedServiceId = null,
                connectionError = null,
                activeAlertBanner = null,
                cpuHistory = emptyList(),
                memoryHistory = emptyList(),
                selectedHistoryRange = HistoryRange.LIVE,
                historicalCpu = emptyList(),
                historicalMemory = emptyList(),
                serviceCpuHistory = emptyMap()
            )
        }
        loadSnapshot(initial = true)
        startRealtimeUpdates()
    }

    fun startService(serviceId: String) {
        performServiceAction(serviceId, "Started") { repository.startService(serviceId) }
    }

    fun pauseService(serviceId: String) {
        performServiceAction(serviceId, "Paused") { repository.pauseService(serviceId) }
    }

    fun stopService(serviceId: String) {
        performServiceAction(serviceId, "Stopped") { repository.stopService(serviceId) }
    }

    fun restartService(serviceId: String) {
        performServiceAction(
            serviceId = serviceId,
            successVerb = "Restarted",
            optimisticStatus = ServiceStatus.UPDATING
        ) { repository.restartService(serviceId) }
    }

    fun requestRestartService(serviceId: String) {
        val allServices = _uiState.value.services
        val dependents = allServices.filter { other ->
            other.id != serviceId && (
                other.networkParent == serviceId ||
                    other.dependsOn.any { it.equals(serviceId, ignoreCase = true) }
                )
        }.map { it.name }
        if (dependents.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    pendingCascadeRestartServiceId = serviceId,
                    pendingCascadeDependents = dependents
                )
            }
        } else {
            restartService(serviceId)
        }
    }

    fun confirmCascadeRestart() {
        val id = _uiState.value.pendingCascadeRestartServiceId ?: return
        _uiState.update { it.copy(pendingCascadeRestartServiceId = null, pendingCascadeDependents = emptyList()) }
        restartService(id)
    }

    fun dismissCascadeRestart() {
        _uiState.update { it.copy(pendingCascadeRestartServiceId = null, pendingCascadeDependents = emptyList()) }
    }

    fun toggleComposeGrouping() {
        _uiState.update { it.copy(groupByCompose = !it.groupByCompose) }
    }

    fun updateService(serviceId: String, createBackup: Boolean = false) {
        performServiceAction(
            serviceId = serviceId,
            successVerb = if (createBackup) "Backed up & updated" else "Updated",
            optimisticStatus = ServiceStatus.UPDATING
        ) { repository.updateService(serviceId, createBackup) }
    }

    fun requestUpdateService(serviceId: String) {
        viewModelScope.launch {
            val info = repository.fetchBackupInfo(serviceId).getOrNull()
            if (info != null && info.hasConfig) {
                _uiState.update {
                    it.copy(
                        pendingBackupServiceId = serviceId,
                        pendingBackupInfo = info
                    )
                }
            } else {
                updateService(serviceId, createBackup = false)
            }
        }
    }

    fun confirmUpdateWithBackup(createBackup: Boolean) {
        val serviceId = _uiState.value.pendingBackupServiceId ?: return
        _uiState.update { it.copy(pendingBackupServiceId = null, pendingBackupInfo = null) }
        updateService(serviceId, createBackup = createBackup)
    }

    fun dismissUpdateBackupDialog() {
        _uiState.update { it.copy(pendingBackupServiceId = null, pendingBackupInfo = null) }
    }

    fun restoreServiceBackup(serviceId: String) {
        performServiceAction(
            serviceId = serviceId,
            successVerb = "Restored backup for",
            optimisticStatus = ServiceStatus.UPDATING
        ) { repository.restoreServiceBackup(serviceId) }
    }

    fun updateAllServices() {
        if (_uiState.value.isUpdatingAll) return
        val targets = _uiState.value.services.filter { it.hasUpdate }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingAll = true) }
            var successCount = 0
            for (svc in targets) {
                _uiState.update { state ->
                    state.copy(
                        busyServiceIds = state.busyServiceIds + svc.id,
                        services = state.services.map {
                            if (it.id == svc.id) it.copy(status = ServiceStatus.UPDATING) else it
                        }
                    )
                }
                repository.updateService(svc.id)
                    .onSuccess { updated ->
                        successCount++
                        _uiState.update { state ->
                            state.copy(
                                services = state.services.map { if (it.id == svc.id) updated else it },
                                busyServiceIds = state.busyServiceIds - svc.id
                            )
                        }
                    }
                    .onFailure {
                        _uiState.update { state ->
                            state.copy(busyServiceIds = state.busyServiceIds - svc.id)
                        }
                    }
            }
            _uiState.update {
                it.copy(
                    isUpdatingAll = false,
                    snackbarMessage = "Updated $successCount / ${targets.size} services"
                )
            }
            refresh()
        }
    }

    fun openHostTools() {
        _uiState.update { it.copy(showHostToolsSheet = true) }
        refreshHostTools()
    }

    fun refreshHostTools() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHostTools = true) }
            val procsDeferred = async { repository.fetchHostProcesses() }
            val toolsDeferred = async { repository.fetchHostTools() }
            val procs = procsDeferred.await().getOrDefault(_uiState.value.hostProcesses)
            val tools = toolsDeferred.await().getOrNull() ?: _uiState.value.hostToolsInfo
            _uiState.update {
                it.copy(
                    hostProcesses = procs,
                    hostToolsInfo = tools,
                    isLoadingHostTools = false
                )
            }
        }
    }

    fun dismissHostTools() {
        _uiState.update { it.copy(showHostToolsSheet = false) }
    }

    fun openDockerResources() {
        _uiState.update { it.copy(showDockerResourcesSheet = true) }
        refreshDockerResources()
    }

    fun refreshDockerResources() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDockerResources = true) }
            repository.fetchDockerResources()
                .onSuccess { res ->
                    _uiState.update { it.copy(dockerResources = res, isLoadingDockerResources = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingDockerResources = false,
                            snackbarMessage = err.message ?: "Failed to load Docker resources"
                        )
                    }
                }
        }
    }

    fun dismissDockerResources() {
        _uiState.update { it.copy(showDockerResourcesSheet = false) }
    }

    fun deleteDockerImage(imageId: String) {
        viewModelScope.launch {
            repository.deleteDockerImage(imageId)
                .onSuccess { msg ->
                    _uiState.update { it.copy(snackbarMessage = msg) }
                    refreshDockerResources()
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(snackbarMessage = err.message ?: "Failed to delete image") }
                }
        }
    }

    fun deleteDockerVolume(volumeName: String) {
        viewModelScope.launch {
            repository.deleteDockerVolume(volumeName)
                .onSuccess { msg ->
                    _uiState.update { it.copy(snackbarMessage = msg) }
                    refreshDockerResources()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(snackbarMessage = err.message ?: "Failed to delete volume") }
                }
        }
    }

    fun deleteDockerNetwork(networkId: String) {
        viewModelScope.launch {
            repository.deleteDockerNetwork(networkId)
                .onSuccess { msg ->
                    _uiState.update { it.copy(snackbarMessage = msg) }
                    refreshDockerResources()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(snackbarMessage = err.message ?: "Failed to delete network") }
                }
        }
    }

    fun removeService(serviceId: String) {
        viewModelScope.launch {
            repository.removeService(serviceId)
                .onSuccess { msg ->
                    _uiState.update {
                        it.copy(
                            selectedServiceId = null,
                            inspectInfo = null,
                            detailBackupInfo = null,
                            execOutput = null,
                            snackbarMessage = msg
                        )
                    }
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(snackbarMessage = err.message ?: "Failed to remove container") }
                }
        }
    }

    fun execInService(serviceId: String, command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty() || _uiState.value.isExecutingCommand) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExecutingCommand = true) }
            repository.execInService(serviceId, trimmed)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isExecutingCommand = false,
                            execOutput = "$ $trimmed (exit ${res.exitCode})\n${res.output}"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isExecutingCommand = false,
                            execOutput = "$ $trimmed\nError: ${err.message ?: "Command failed"}"
                        )
                    }
                }
        }
    }

    fun updateServerAgent() {
        if (_uiState.value.isUpdatingAgent) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingAgent = true) }
            repository.updateServerAgent()
                .onSuccess { msg ->
                    _uiState.update { it.copy(snackbarMessage = msg) }
                    delay(2_500L)
                    _uiState.update { it.copy(isUpdatingAgent = false) }
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isUpdatingAgent = false,
                            snackbarMessage = err.message ?: "Agent update failed"
                        )
                    }
                }
        }
    }

    fun openFullLogs(serviceId: String) {
        _uiState.update { it.copy(logsServiceId = serviceId, isLoadingLogs = true, fullLogs = emptyList()) }
        refreshFullLogs()
    }

    fun refreshFullLogs() {
        val serviceId = _uiState.value.logsServiceId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLogs = true) }
            repository.fetchServiceLogs(serviceId, tail = 200)
                .onSuccess { lines ->
                    _uiState.update { it.copy(fullLogs = lines, isLoadingLogs = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingLogs = false,
                            snackbarMessage = err.message ?: "Failed to load logs"
                        )
                    }
                }
        }
    }

    fun dismissFullLogs() {
        _uiState.update { it.copy(logsServiceId = null, fullLogs = emptyList(), isLoadingLogs = false) }
    }

    fun pruneDockerImages() {
        if (_uiState.value.isPruning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPruning = true) }
            repository.pruneDockerImages()
                .onSuccess { msg ->
                    _uiState.update { it.copy(isPruning = false, snackbarMessage = msg) }
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isPruning = false,
                            snackbarMessage = err.message ?: "Prune failed"
                        )
                    }
                }
        }
    }

    private fun performServiceAction(
        serviceId: String,
        successVerb: String,
        optimisticStatus: ServiceStatus? = null,
        block: suspend () -> Result<ServiceInfo>
    ) {
        if (serviceId in _uiState.value.busyServiceIds) return

        viewModelScope.launch {
            _uiState.update { state ->
                val updatedServices = if (optimisticStatus != null) {
                    state.services.map { if (it.id == serviceId) it.copy(status = optimisticStatus) else it }
                } else {
                    state.services
                }
                state.copy(
                    services = updatedServices,
                    busyServiceIds = state.busyServiceIds + serviceId
                )
            }

            block()
                .onSuccess { updated ->
                    _uiState.update { state ->
                        state.copy(
                            services = state.services.map { if (it.id == serviceId) updated else it },
                            busyServiceIds = state.busyServiceIds - serviceId,
                            snackbarMessage = "$successVerb ${updated.name}"
                        )
                    }
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update { state ->
                        state.copy(
                            busyServiceIds = state.busyServiceIds - serviceId,
                            snackbarMessage = err.message ?: "Action failed"
                        )
                    }
                    refresh()
                }
        }
    }

    fun selectService(serviceId: String) {
        _uiState.update {
            it.copy(
                selectedServiceId = serviceId,
                inspectInfo = null,
                detailBackupInfo = null,
                isLoadingInspect = true
            )
        }
        viewModelScope.launch {
            val inspectDeferred = async { repository.inspectService(serviceId) }
            val backupDeferred = async { repository.fetchBackupInfo(serviceId) }
            val inspectRes = inspectDeferred.await()
            val backupInfo = backupDeferred.await().getOrNull()
            inspectRes
                .onSuccess { info ->
                    _uiState.update {
                        if (it.selectedServiceId == serviceId) {
                            it.copy(
                                inspectInfo = info,
                                detailBackupInfo = backupInfo,
                                isLoadingInspect = false
                            )
                        } else {
                            it
                        }
                    }
                }
                .onFailure {
                    _uiState.update {
                        if (it.selectedServiceId == serviceId) {
                            it.copy(
                                detailBackupInfo = backupInfo,
                                isLoadingInspect = false
                            )
                        } else {
                            it
                        }
                    }
                }
        }
    }

    fun dismissServiceDetail() {
        _uiState.update { it.copy(selectedServiceId = null, inspectInfo = null, isLoadingInspect = false) }
    }

    fun setFilter(filter: ServiceFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setSortOrder(sortOrder: com.example.servermonitor.data.repository.ServiceSortOrder) {
        val updatedCfg = currentConfig.copy(sortOrder = sortOrder)
        currentConfig = updatedCfg
        configStore?.save(updatedCfg)
        _uiState.update { it.copy(serverConfig = updatedCfg) }
    }

    fun togglePinService(serviceId: String) {
        val existing = currentConfig.pinnedServiceIds.toMutableList()
        if (serviceId in existing) {
            existing.remove(serviceId)
        } else {
            existing.add(serviceId)
        }
        val updatedCfg = currentConfig.copy(pinnedServiceIds = existing)
        currentConfig = updatedCfg
        configStore?.save(updatedCfg)
        _uiState.update { it.copy(serverConfig = updatedCfg) }
    }

    fun movePinnedService(serviceId: String, delta: Int) {
        val existing = currentConfig.pinnedServiceIds.toMutableList()
        val idx = existing.indexOf(serviceId)
        if (idx == -1) return
        val newIdx = (idx + delta).coerceIn(0, existing.lastIndex)
        if (newIdx == idx) return
        existing.removeAt(idx)
        existing.add(newIdx, serviceId)
        val updatedCfg = currentConfig.copy(pinnedServiceIds = existing)
        currentConfig = updatedCfg
        configStore?.save(updatedCfg)
        _uiState.update { it.copy(serverConfig = updatedCfg) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun openDiskCleanupPreview() {
        if (_uiState.value.isLoadingDiskCleanup) return
        _uiState.update { it.copy(showDiskCleanupDialog = true, isLoadingDiskCleanup = true, diskCleanupPreview = null) }
        viewModelScope.launch {
            repository.fetchDiskCleanupPreview()
                .onSuccess { preview ->
                    _uiState.update { it.copy(isLoadingDiskCleanup = false, diskCleanupPreview = preview) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingDiskCleanup = false,
                            showDiskCleanupDialog = false,
                            snackbarMessage = err.message ?: "Failed to inspect disk cleanup items"
                        )
                    }
                }
        }
    }

    fun dismissDiskCleanup() {
        _uiState.update { it.copy(showDiskCleanupDialog = false, diskCleanupPreview = null) }
    }

    fun executeDiskCleanup(itemIds: List<String>) {
        if (itemIds.isEmpty() || _uiState.value.isExecutingDiskCleanup) return
        _uiState.update { it.copy(isExecutingDiskCleanup = true) }
        viewModelScope.launch {
            repository.executeDiskCleanup(itemIds)
                .onSuccess { msg ->
                    _uiState.update {
                        it.copy(
                            isExecutingDiskCleanup = false,
                            showDiskCleanupDialog = false,
                            diskCleanupPreview = null,
                            snackbarMessage = msg
                        )
                    }
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isExecutingDiskCleanup = false,
                            snackbarMessage = err.message ?: "Disk cleanup failed"
                        )
                    }
                }
        }
    }

    fun checkDockerUpdates() {
        if (_uiState.value.isCheckingDockerUpdates) return
        _uiState.update { it.copy(isCheckingDockerUpdates = true) }
        viewModelScope.launch {
            repository.checkDockerUpdates()
                .onSuccess { msg ->
                    _uiState.update { it.copy(isCheckingDockerUpdates = false, snackbarMessage = msg) }
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isCheckingDockerUpdates = false,
                            snackbarMessage = err.message ?: "Failed to check image updates"
                        )
                    }
                }
        }
    }

    fun muteAlertsForHours(hours: Int) {
        val ctx = appContext
        val until = if (hours <= 0) 0L else System.currentTimeMillis() + hours * 3_600_000L
        if (ctx != null) {
            com.example.servermonitor.notifications.AlertPreferences.muteForHours(ctx, hours)
        }
        val msg = if (hours <= 0) "Alerts unmuted" else "Alerts muted for ${hours}h"
        _uiState.update {
            it.copy(
                alertsMutedUntilMs = until,
                activeAlertBanner = if (hours > 0) null else it.activeAlertBanner,
                snackbarMessage = msg
            )
        }
    }

    fun setBackgroundAlerts(enabled: Boolean, intervalMinutes: Long) {
        val ctx = appContext
        if (ctx != null) {
            com.example.servermonitor.notifications.AlertPreferences.setBackgroundAlertsEnabled(ctx, enabled)
            com.example.servermonitor.notifications.AlertPreferences.setIntervalMinutes(ctx, intervalMinutes)
            com.example.servermonitor.notifications.BackgroundHealthWorker.syncSchedule(ctx)
        }
        _uiState.update {
            it.copy(
                backgroundAlertsEnabled = enabled,
                backgroundIntervalMinutes = intervalMinutes.coerceAtLeast(15L),
                snackbarMessage = if (enabled) "Background health checks enabled (every ${intervalMinutes}m)" else "Background health checks disabled"
            )
        }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val appContext = context.applicationContext
                    val db = MetricsHistoryDatabase.getInstance(appContext)
                    return ServerMonitorViewModel(
                        configStore = SharedPrefsServerConfigStore(appContext),
                        metricsHistoryDao = db.metricsHistoryDao(),
                        alertNotifier = AndroidServerAlertNotifier(appContext),
                        appContext = appContext,
                        onWidgetSync = { snapshot ->
                            val latestCfg = SharedPrefsServerConfigStore(appContext).load()
                            ServerMonitorWidgetProvider.saveSnapshotAndRefresh(
                                context = appContext,
                                snapshot = snapshot,
                                pinnedIds = latestCfg.pinnedServiceIds
                            )
                        }
                    ) as T
                }
            }
    }
}

package com.example.servermonitor.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.servermonitor.data.model.ServiceStatus
import com.example.servermonitor.data.model.resolveWebUiUrl
import com.example.servermonitor.ui.ServerMonitorViewModel
import com.example.servermonitor.ui.ServiceFilter
import com.example.servermonitor.ui.components.HostToolsSheet
import com.example.servermonitor.ui.components.ServerConfigSheet
import com.example.servermonitor.ui.components.ServerOverviewCard
import com.example.servermonitor.ui.components.ServiceCard
import com.example.servermonitor.ui.components.ServiceDetailSheet
import com.example.servermonitor.ui.components.ServiceLogsDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerDashboardScreen(
    viewModel: ServerMonitorViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showUpdateAllConfirm by remember { mutableStateOf(false) }

    val openUrl: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    val activeProfileName = uiState.serverConfig.profiles
        .firstOrNull { it.id == uiState.serverConfig.activeProfileId }?.name

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Server Monitor",
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when {
                                uiState.serverConfig.useDemoMode -> "Demo Mode"
                                activeProfileName != null -> "$activeProfileName • ${uiState.serverConfig.normalizedBaseUrl}"
                                else -> uiState.serverConfig.normalizedBaseUrl
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.openConfigSheet() }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Server settings"
                        )
                    }
                    IconButton(
                        onClick = { viewModel.refresh() },
                        enabled = !uiState.isRefreshing
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh status"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        if (uiState.isLoading && uiState.server == null && uiState.connectionError == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (uiState.connectionError != null && uiState.server == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                ElevatedCard(
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Could not connect to server",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = uiState.connectionError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { viewModel.openConfigSheet() }) {
                                Text("Server Settings")
                            }
                            OutlinedButton(onClick = { viewModel.refresh() }) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }
        } else {
            val filtered = remember(uiState.services, uiState.filter, uiState.searchQuery) {
                uiState.filteredServices
            }
            val normalizedUrl = uiState.serverConfig.normalizedBaseUrl
            val listState = rememberLazyListState()

            LaunchedEffect(listState.isScrollInProgress) {
                viewModel.setScrolling(listState.isScrollInProgress)
            }

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { viewModel.refresh() },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    uiState.activeAlertBanner?.let { alert ->
                        item(key = "alert_banner") {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Alert: $alert",
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    uiState.server?.let { server ->
                        item(key = "server_overview") {
                            val runningCount = uiState.services.count { it.status == ServiceStatus.RUNNING }
                            ServerOverviewCard(
                                server = server,
                                runningCount = runningCount,
                                totalCount = uiState.services.size,
                                cpuHistory = uiState.displayedCpuHistory,
                                memoryHistory = uiState.displayedMemoryHistory,
                                selectedRange = uiState.selectedHistoryRange,
                                onSelectRange = viewModel::selectHistoryRange,
                                isPruning = uiState.isPruning,
                                onPruneDockerImages = viewModel::pruneDockerImages,
                                onOpenHostTools = viewModel::openHostTools,
                                onOpenDockerResources = viewModel::openDockerResources
                            )
                        }
                    }

                    item(key = "services_header") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Services",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (uiState.updatableCount > 0) {
                                    FilledTonalButton(
                                        onClick = { showUpdateAllConfirm = true },
                                        enabled = !uiState.isUpdatingAll
                                    ) {
                                        Text(
                                            if (uiState.isUpdatingAll) "Updating..."
                                            else "Update All (${uiState.updatableCount})"
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = viewModel::setSearchQuery,
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Search services...") },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null)
                                },
                                trailingIcon = {
                                    if (uiState.searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ServiceFilter.entries.forEach { filter ->
                                    FilterChip(
                                        selected = uiState.filter == filter,
                                        onClick = { viewModel.setFilter(filter) },
                                        label = { Text(filter.label) }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Sort:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                com.example.servermonitor.data.repository.ServiceSortOrder.entries.forEach { order ->
                                    FilterChip(
                                        selected = uiState.serverConfig.sortOrder == order,
                                        onClick = { viewModel.setSortOrder(order) },
                                        label = { Text(order.label) }
                                    )
                                }
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item(key = "empty_services", contentType = "empty") {
                            Text(
                                text = "No services match your current filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp)
                            )
                        }
                    } else {
                        items(
                            items = filtered,
                            key = { it.id },
                            contentType = { "service_card" }
                        ) { service ->
                            val webUiUrl = remember(service.id, service.status, service.port, normalizedUrl) {
                                service.resolveWebUiUrl(normalizedUrl)
                            }
                            val pinnedIds = uiState.serverConfig.pinnedServiceIds
                            val pinIdx = pinnedIds.indexOf(service.id)
                            ServiceCard(
                                service = service,
                                webUiUrl = webUiUrl,
                                isBusy = service.id in uiState.busyServiceIds,
                                isPinned = pinIdx >= 0,
                                canMoveUp = pinIdx > 0,
                                canMoveDown = pinIdx >= 0 && pinIdx < pinnedIds.lastIndex,
                                onTogglePin = { viewModel.togglePinService(service.id) },
                                onMoveUp = { viewModel.movePinnedService(service.id, -1) },
                                onMoveDown = { viewModel.movePinnedService(service.id, 1) },
                                onClick = { viewModel.selectService(service.id) },
                                onStartClick = { viewModel.startService(service.id) },
                                onPauseClick = { viewModel.pauseService(service.id) },
                                onStopClick = { viewModel.stopService(service.id) },
                                onUpdateClick = { viewModel.requestUpdateService(service.id) },
                                onOpenWebUiClick = openUrl
                            )
                        }
                    }
                }
            }
        }
    }

    uiState.selectedService?.let { selected ->
        ServiceDetailSheet(
            service = selected,
            cpuHistory = uiState.serviceCpuHistory[selected.id].orEmpty(),
            inspectInfo = uiState.inspectInfo,
            backupInfo = uiState.detailBackupInfo,
            isLoadingInspect = uiState.isLoadingInspect,
            webUiUrl = selected.resolveWebUiUrl(uiState.serverConfig.normalizedBaseUrl),
            isBusy = selected.id in uiState.busyServiceIds,
            onDismiss = viewModel::dismissServiceDetail,
            onStart = { viewModel.startService(selected.id) },
            onPause = { viewModel.pauseService(selected.id) },
            onStop = { viewModel.stopService(selected.id) },
            onRestart = { viewModel.restartService(selected.id) },
            onUpdate = { viewModel.requestUpdateService(selected.id) },
            onRestoreBackup = { viewModel.restoreServiceBackup(selected.id) },
            onRemove = { viewModel.removeService(selected.id) },
            execOutput = uiState.execOutput,
            isExecutingCommand = uiState.isExecutingCommand,
            onExecCommand = { cmd -> viewModel.execInService(selected.id, cmd) },
            onViewFullLogs = { viewModel.openFullLogs(selected.id) },
            onOpenWebUi = openUrl
        )
    }

    if (uiState.showHostToolsSheet) {
        HostToolsSheet(
            server = uiState.server,
            processes = uiState.hostProcesses,
            toolsInfo = uiState.hostToolsInfo,
            isLoading = uiState.isLoadingHostTools,
            onRefresh = viewModel::refreshHostTools,
            onDismiss = viewModel::dismissHostTools
        )
    }

    if (uiState.showDockerResourcesSheet) {
        com.example.servermonitor.ui.components.DockerResourcesSheet(
            resources = uiState.dockerResources,
            isLoading = uiState.isLoadingDockerResources,
            onRefresh = viewModel::refreshDockerResources,
            onDeleteImage = viewModel::deleteDockerImage,
            onDeleteVolume = viewModel::deleteDockerVolume,
            onDeleteNetwork = viewModel::deleteDockerNetwork,
            onDismiss = viewModel::dismissDockerResources
        )
    }

    if (showUpdateAllConfirm) {
        AlertDialog(
            onDismissRequest = { showUpdateAllConfirm = false },
            title = { Text("Update All Services?") },
            text = { Text("This will pull and recreate ${uiState.updatableCount} services with available updates.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUpdateAllConfirm = false
                        viewModel.updateAllServices()
                    }
                ) {
                    Text("Update All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUpdateAllConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    uiState.logsServiceName?.let { serviceName ->
        ServiceLogsDialog(
            serviceName = serviceName,
            logs = uiState.fullLogs,
            isLoading = uiState.isLoadingLogs,
            onRefresh = viewModel::refreshFullLogs,
            onDismiss = viewModel::dismissFullLogs
        )
    }

    if (uiState.showConfigSheet) {
        ServerConfigSheet(
            currentConfig = uiState.serverConfig,
            onDismiss = viewModel::dismissConfigSheet,
            onSave = viewModel::saveServerConfig
        )
    }

    uiState.pendingBackupServiceId?.let { svcId ->
        val info = uiState.pendingBackupInfo
        val svcName = uiState.services.find { it.id == svcId }?.name ?: svcId
        AlertDialog(
            onDismissRequest = viewModel::dismissUpdateBackupDialog,
            title = { Text("Update $svcName?") },
            text = {
                val estText = info?.let {
                    String.format(
                        java.util.Locale.US,
                        "Config: %s\nEstimated size: %.0f MB • Free disk: %.1f GB",
                        it.configPath,
                        it.estimatedMb,
                        it.freeGb
                    )
                } ?: "Would you like to back up /config before updating?"
                Text(estText)
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmUpdateWithBackup(createBackup = true) }) {
                    Text("Backup & Update")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = viewModel::dismissUpdateBackupDialog) {
                        Text("Cancel")
                    }
                    TextButton(onClick = { viewModel.confirmUpdateWithBackup(createBackup = false) }) {
                        Text("Update Only")
                    }
                }
            }
        )
    }
}

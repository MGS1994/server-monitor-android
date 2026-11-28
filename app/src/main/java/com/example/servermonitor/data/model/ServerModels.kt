package com.example.servermonitor.data.model

import androidx.compose.runtime.Immutable

enum class ServerHealth {
    ONLINE,
    DEGRADED,
    OFFLINE
}

enum class ServiceStatus {
    RUNNING,
    PAUSED,
    STOPPED,
    UPDATING,
    ERROR
}

@Immutable
data class ServerStatus(
    val name: String,
    val host: String,
    val osInfo: String,
    val uptime: String,
    val health: ServerHealth,
    val cpuUsagePercent: Float,
    val memoryUsedGb: Float,
    val memoryTotalGb: Float,
    val diskUsedGb: Float,
    val diskTotalGb: Float,
    val networkInMbps: Float,
    val networkOutMbps: Float,
    val dockerDiskSummary: String? = null,
    val lastUpdatedEpochMs: Long
) {
    val memoryUsageFraction: Float
        get() = if (memoryTotalGb > 0f) (memoryUsedGb / memoryTotalGb).coerceIn(0f, 1f) else 0f

    val diskUsageFraction: Float
        get() = if (diskTotalGb > 0f) (diskUsedGb / diskTotalGb).coerceIn(0f, 1f) else 0f
}

@Immutable
data class ServiceInfo(
    val id: String,
    val name: String,
    val description: String,
    val image: String = "",
    val portsSummary: String = "",
    val healthNote: String? = null,
    val extraSummary: String? = null,
    val status: ServiceStatus,
    val currentVersion: String,
    val availableUpdateVersion: String? = null,
    val port: Int?,
    val pid: Int?,
    val cpuPercent: Float,
    val memoryMb: Int,
    val uptime: String,
    val recentLogs: List<String> = emptyList()
) {
    val hasUpdate: Boolean
        get() = !availableUpdateVersion.isNullOrBlank() && availableUpdateVersion != currentVersion
}

data class ServerSnapshot(
    val server: ServerStatus,
    val services: List<ServiceInfo>
)

@Immutable
data class HostProcess(
    val pid: Int,
    val command: String,
    val cpuPercent: Float,
    val memoryPercent: Float
)

@Immutable
data class HostToolsInfo(
    val diskDf: String,
    val memoryFree: String,
    val tailscaleStatus: String
)

@Immutable
data class ContainerMount(
    val source: String,
    val destination: String,
    val rw: Boolean
)

@Immutable
data class ContainerNetwork(
    val name: String,
    val ip: String
)

@Immutable
data class ContainerEnvVar(
    val key: String,
    val value: String
)

@Immutable
data class ContainerInspectInfo(
    val mounts: List<ContainerMount>,
    val networks: List<ContainerNetwork>,
    val env: List<ContainerEnvVar>
)

enum class HistoryRange(val label: String, val apiKey: String, val durationMs: Long) {
    LIVE("Live", "live", 60_000L),
    ONE_HOUR("1h", "1h", 3_600_000L),
    TWENTY_FOUR_HOURS("24h", "24h", 86_400_000L),
    SEVEN_DAYS("7d", "7d", 7L * 86_400_000L)
}

@Immutable
data class MetricsSample(
    val timestampMs: Long,
    val cpuPercent: Float,
    val memoryPercent: Float,
    val diskPercent: Float,
    val networkInMbps: Float,
    val networkOutMbps: Float
)

/**
 * Resolves a clickable Web UI URL for a service based on the active server host.
 */
fun ServiceInfo.resolveWebUiUrl(serverBaseUrl: String): String? {
    if (status != ServiceStatus.RUNNING) return null
    val host = runCatching { java.net.URI(serverBaseUrl).host }.getOrNull()
        ?.takeIf { it.isNotBlank() } ?: return null

    return when (name.lowercase()) {
        "qbittorrent" -> "http://$host/torrent/"
        "pihole" -> "http://$host:${port ?: 8800}/admin"
        "nginx" -> "http://$host/"
        "mariadb_server", "redis" -> null
        else -> port?.let { "http://$host:$it" }
    }
}

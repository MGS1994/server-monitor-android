package com.example.servermonitor.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.servermonitor.R
import com.example.servermonitor.data.model.HistoryRange
import com.example.servermonitor.data.model.ServerHealth
import com.example.servermonitor.data.model.ServerStatus
import com.example.servermonitor.ui.theme.StatusColors
import java.util.Locale

@Composable
fun ServerOverviewCard(
    server: ServerStatus,
    runningCount: Int,
    totalCount: Int,
    cpuHistory: List<Float>,
    memoryHistory: List<Float>,
    selectedRange: HistoryRange,
    onSelectRange: (HistoryRange) -> Unit,
    isPruning: Boolean,
    readOnly: Boolean = false,
    updatableCount: Int = 0,
    topConsumerTitle: String? = null,
    topConsumerSubtitle: String? = null,
    connectionModeLabel: String = "",
    onOpenServicesTab: () -> Unit = {},
    onOpenTopConsumer: () -> Unit = {},
    onPruneDockerImages: () -> Unit,
    onOpenHostTools: () -> Unit,
    onOpenDockerResources: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showPruneConfirm by remember { mutableStateOf(false) }
    var disksExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Server Identity Card
        Surface(
            color = StatusColors.frostedCardBg,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, StatusColors.frostedBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_dns),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = server.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${server.host} • ${server.osInfo}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val hwParts = listOfNotNull(
                                server.cpuModel.takeIf { it.isNotBlank() },
                                server.cpuCores.takeIf { it > 0 }?.let { "$it cores" },
                                server.cpuArch.takeIf { it.isNotBlank() },
                                server.cpuTempC?.let { String.format(Locale.US, "%.1f°C", it) }
                            )
                            if (hwParts.isNotEmpty()) {
                                Text(
                                    text = hwParts.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    HealthBadge(health = server.health)
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Uptime: ${server.uptime}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$runningCount / $totalCount running",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HistoryRange.entries.forEach { range ->
                        FilterChip(
                            selected = selectedRange == range,
                            onClick = { onSelectRange(range) },
                            label = { Text(range.label) }
                        )
                    }
                }
            }
        }

        // 2x2 Bento Telemetry Grid (CPU Gauge + Memory Gauge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BentoGaugeCard(
                title = "CPU",
                centerLabel = String.format(Locale.US, "%.0f%%", server.cpuUsagePercent),
                subtitle = server.cpuTempC?.let { String.format(Locale.US, "%.1f°C", it) }
                    ?: (server.cpuCores.takeIf { it > 0 }?.let { "$it cores" } ?: "Load"),
                progress = (server.cpuUsagePercent / 100f).coerceIn(0f, 1f),
                history = cpuHistory,
                modifier = Modifier.weight(1f)
            )
            BentoGaugeCard(
                title = "Memory",
                centerLabel = String.format(Locale.US, "%.0f%%", server.memoryUsageFraction * 100f),
                subtitle = String.format(Locale.US, "%.1f / %.0f GB", server.memoryUsedGb, server.memoryTotalGb),
                progress = server.memoryUsageFraction,
                history = memoryHistory,
                modifier = Modifier.weight(1f)
            )
        }

        // Second Bento Row: Containers Summary + Top Consumer + Connection Tile
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenServicesTab)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Containers",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$runningCount / $totalCount up",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold
                    )
                    if (updatableCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "$updatableCount updates",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    } else {
                        Text(
                            text = if (connectionModeLabel.isNotBlank()) connectionModeLabel else "All up to date",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusColors.running,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(enabled = topConsumerTitle != null, onClick = onOpenTopConsumer)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Top Consumer",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = topConsumerTitle ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = topConsumerSubtitle ?: "No active load",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Storage & Network Bento Card
        Surface(
            color = StatusColors.frostedCardBg,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, StatusColors.frostedBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                val diskFreeText = if (server.diskFreeGb > 0f) {
                    String.format(Locale.US, " (%.0f GB free)", server.diskFreeGb)
                } else {
                    ""
                }
                val diskLabel = if (server.disks.size > 1) {
                    "Disk (${server.disks.size} drives)"
                } else {
                    "Disk"
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = server.disks.isNotEmpty()) {
                            disksExpanded = !disksExpanded
                        }
                        .padding(vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            MetricProgressRow(
                                label = diskLabel,
                                valueLabel = String.format(
                                    Locale.US,
                                    "%.0f / %.0f GB%s",
                                    server.diskUsedGb,
                                    server.diskTotalGb,
                                    diskFreeText
                                ),
                                progress = server.diskUsageFraction
                            )
                        }
                        if (server.disks.isNotEmpty()) {
                            Icon(
                                imageVector = if (disksExpanded) {
                                    Icons.Default.KeyboardArrowUp
                                } else {
                                    Icons.Default.KeyboardArrowDown
                                },
                                contentDescription = if (disksExpanded) "Collapse drives" else "Expand drives",
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AnimatedVisibility(visible = disksExpanded && server.disks.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, top = 8.dp, end = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            server.disks.forEach { disk ->
                                val tag = if (disk.isLocal) "" else " • Cloud"
                                MetricProgressRow(
                                    label = "${disk.mountPoint}$tag",
                                    valueLabel = String.format(
                                        Locale.US,
                                        "%.0f / %.0f GB (%.0f GB free)",
                                        disk.usedGb,
                                        disk.totalGb,
                                        disk.freeGb
                                    ),
                                    progress = disk.usageFraction
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_swap_vert),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Network",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = String.format(Locale.US, "↓ %.1f Mbps", server.networkInMbps),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = StatusColors.running,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = String.format(Locale.US, "↑ %.1f Mbps", server.networkOutMbps),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                server.dockerDiskSummary?.let { dockerDisk ->
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = dockerDisk,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { showPruneConfirm = true },
                            enabled = !isPruning && !readOnly
                        ) {
                            if (isPruning) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Prune")
                        }
                    }
                }
            }
        }
    }

    if (showPruneConfirm) {
        AlertDialog(
            onDismissRequest = { showPruneConfirm = false },
            title = { Text("Prune Unused Images?") },
            text = { Text("This runs `docker image prune -a -f` on your server to remove unused images and free disk space.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPruneConfirm = false
                        onPruneDockerImages()
                    }
                ) {
                    Text("Prune")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPruneConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun BentoGaugeCard(
    title: String,
    centerLabel: String,
    subtitle: String,
    progress: Float,
    history: List<Float>,
    modifier: Modifier = Modifier
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320),
        label = "arcGauge"
    )
    val gaugeColor = when {
        progress >= 0.85f -> MaterialTheme.colorScheme.error
        progress >= 0.65f -> StatusColors.paused
        else -> MaterialTheme.colorScheme.primary
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        color = StatusColors.frostedCardBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, StatusColors.frostedBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier.size(84.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(78.dp)) {
                    val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                    val glowStroke = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(
                        color = trackColor,
                        startAngle = 140f,
                        sweepAngle = 260f,
                        useCenter = false,
                        style = stroke
                    )
                    drawArc(
                        color = gaugeColor.copy(alpha = 0.18f),
                        startAngle = 140f,
                        sweepAngle = 260f * animated,
                        useCenter = false,
                        style = glowStroke
                    )
                    drawArc(
                        color = gaugeColor,
                        startAngle = 140f,
                        sweepAngle = 260f * animated,
                        useCenter = false,
                        style = stroke
                    )
                }
                Text(
                    text = centerLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold
                )
            }
            if (history.size >= 2) {
                SparklineChart(
                    values = history,
                    lineColor = gaugeColor,
                    maxValue = 100f
                )
            }
        }
    }
}

@Composable
private fun HealthBadge(health: ServerHealth) {
    val (label, color) = when (health) {
        ServerHealth.ONLINE -> "Online" to StatusColors.running
        ServerHealth.DEGRADED -> "Degraded" to StatusColors.paused
        ServerHealth.OFFLINE -> "Offline" to StatusColors.stopped
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun MetricProgressRow(
    label: String,
    valueLabel: String,
    progress: Float,
    history: List<Float> = emptyList()
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 320),
        label = "metricProgress"
    )
    val barColor: Color = when {
        progress >= 0.85f -> MaterialTheme.colorScheme.error
        progress >= 0.65f -> StatusColors.paused
        else -> MaterialTheme.colorScheme.primary
    }

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        if (history.size >= 2) {
            Spacer(modifier = Modifier.height(4.dp))
            SparklineChart(
                values = history,
                lineColor = barColor,
                maxValue = 100f
            )
        }
    }
}

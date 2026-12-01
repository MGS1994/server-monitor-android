package com.example.servermonitor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.servermonitor.R
import com.example.servermonitor.data.model.ServiceInfo
import com.example.servermonitor.data.model.ServiceStatus
import com.example.servermonitor.ui.theme.StatusColors
import java.util.Locale

private val CardShape = RoundedCornerShape(20.dp)
private val BadgeShape = RoundedCornerShape(12.dp)
private val PillShape = RoundedCornerShape(50)
private val UpdateShape = RoundedCornerShape(8.dp)
private val ActionPillPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)

@Composable
fun ServiceCard(
    service: ServiceInfo,
    webUiUrl: String?,
    isBusy: Boolean,
    readOnly: Boolean = false,
    isPinned: Boolean = false,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onTogglePin: () -> Unit = {},
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    onClick: () -> Unit,
    onStartClick: () -> Unit,
    onPauseClick: () -> Unit,
    onStopClick: () -> Unit,
    onRestartClick: () -> Unit = {},
    onUpdateClick: () -> Unit,
    onOpenWebUiClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColor = when (service.status) {
        ServiceStatus.RUNNING -> StatusColors.running
        ServiceStatus.PAUSED -> StatusColors.paused
        ServiceStatus.STOPPED, ServiceStatus.ERROR -> StatusColors.stopped
        ServiceStatus.UPDATING -> StatusColors.updating
    }

    val (badgeText, badgeColor) = remember(service.name) {
        val lower = service.name.lowercase()
        when {
            "jellyfin" in lower -> "JF" to Color(0xFF8B5CF6)
            "sonarr" in lower -> "SN" to Color(0xFF0EA5E9)
            "prowlarr" in lower -> "PR" to Color(0xFFF97316)
            "pihole" in lower -> "PH" to Color(0xFFEF4444)
            "qbittorrent" in lower -> "QB" to Color(0xFF3B82F6)
            "nginx" in lower -> "NX" to Color(0xFF10B981)
            "mariadb" in lower -> "DB" to Color(0xFFF59E0B)
            "redis" in lower -> "RD" to Color(0xFFDC2626)
            "uptime" in lower -> "UK" to Color(0xFF22C55E)
            else -> service.name.take(2).uppercase() to Color(0xFF64748B)
        }
    }

    Surface(
        color = StatusColors.frostedCardBg,
        shape = CardShape,
        border = BorderStroke(
            1.dp,
            if (isPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else StatusColors.frostedBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                    Surface(
                        color = badgeColor.copy(alpha = 0.18f),
                        shape = BadgeShape,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = service.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "v${service.currentVersion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    val netText = if (service.netInMbps > 0f || service.netOutMbps > 0f) {
                        String.format(Locale.US, " • ↓%.1f ↑%.1fM", service.netInMbps, service.netOutMbps)
                    } else ""
                    val memText = if (service.memoryLimitMb > 0) {
                        "${service.memoryMb}/${service.memoryLimitMb} MB"
                    } else {
                        "${service.memoryMb} MB"
                    }
                    val isOomRisk = service.memoryLimitMb > 0 && service.memoryMb >= (service.memoryLimitMb * 0.85f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "CPU %.1f%% • %s%s",
                                service.cpuPercent,
                                memText,
                                netText
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = if (isOomRisk) StatusColors.paused else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isOomRisk) {
                            Surface(
                                color = StatusColors.stopped.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "OOM RISK",
                                    color = StatusColors.stopped,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                if (isPinned) {
                    if (canMoveUp) {
                        IconButton(onClick = onMoveUp, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                        }
                    }
                    if (canMoveDown) {
                        IconButton(onClick = onMoveDown, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                IconButton(onClick = onTogglePin, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = if (isPinned) "Unpin" else "Pin",
                        tint = if (isPinned) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (webUiUrl != null) {
                    TextButton(
                        onClick = { onOpenWebUiClick(webUiUrl) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("UI", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }

            if (service.oomKilled || (service.exitCode != 0 && service.status != ServiceStatus.RUNNING)) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = UpdateShape
                ) {
                    Text(
                        text = if (service.oomKilled) {
                            "OOM Killed (Exit ${service.exitCode})"
                        } else {
                            "Exited with code ${service.exitCode}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (service.hasUpdate) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = UpdateShape
                ) {
                    Text(
                        text = "Update available: v${service.availableUpdateVersion}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (!readOnly) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (service.status == ServiceStatus.RUNNING) {
                        OutlinedButton(
                            onClick = onPauseClick,
                            enabled = !isBusy,
                            shape = PillShape,
                            contentPadding = ActionPillPadding,
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(painterResource(R.drawable.ic_pause), contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pause", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = onStopClick,
                            enabled = !isBusy,
                            shape = PillShape,
                            contentPadding = ActionPillPadding,
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("Stop", style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onStartClick,
                            enabled = !isBusy && service.status != ServiceStatus.UPDATING,
                            shape = PillShape,
                            contentPadding = ActionPillPadding,
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Start", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    OutlinedButton(
                        onClick = onRestartClick,
                        enabled = !isBusy && service.status != ServiceStatus.UPDATING,
                        shape = PillShape,
                        contentPadding = ActionPillPadding,
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Restart", style = MaterialTheme.typography.labelSmall)
                    }

                    if (service.oomKilled || (service.exitCode != 0 && service.status != ServiceStatus.RUNNING)) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = UpdateShape
                ) {
                    Text(
                        text = if (service.oomKilled) {
                            "OOM Killed (Exit ${service.exitCode})"
                        } else {
                            "Exited with code ${service.exitCode}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (service.hasUpdate) {
                        FilledTonalButton(
                            onClick = onUpdateClick,
                            enabled = !isBusy,
                            shape = PillShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            contentPadding = ActionPillPadding,
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(painterResource(R.drawable.ic_system_update), contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Update", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ServiceStatusPill(status: ServiceStatus) {
    val (label, color) = when (status) {
        ServiceStatus.RUNNING -> "Running" to StatusColors.running
        ServiceStatus.PAUSED -> "Paused" to StatusColors.paused
        ServiceStatus.STOPPED -> "Stopped" to StatusColors.stopped
        ServiceStatus.UPDATING -> "Updating" to StatusColors.updating
        ServiceStatus.ERROR -> "Error" to StatusColors.stopped
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = PillShape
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

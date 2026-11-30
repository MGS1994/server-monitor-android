package com.example.servermonitor.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.servermonitor.data.repository.ServerConfig
import com.example.servermonitor.data.repository.ServerProfile
import com.example.servermonitor.data.updater.AppReleaseInfo
import com.example.servermonitor.data.updater.AppUpdater
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerConfigSheet(
    currentConfig: ServerConfig,
    onDismiss: () -> Unit,
    onSave: (ServerConfig) -> Unit
) {
    var baseUrl by remember(currentConfig) { mutableStateOf(currentConfig.baseUrl) }
    var fallbackUrl by remember(currentConfig) { mutableStateOf(currentConfig.fallbackUrl) }
    var authToken by remember(currentConfig) { mutableStateOf(currentConfig.authToken) }
    var useDemoMode by remember(currentConfig) { mutableStateOf(currentConfig.useDemoMode) }
    var alertsEnabled by remember(currentConfig) { mutableStateOf(currentConfig.alertsEnabled) }
    var refreshIntervalSec by remember(currentConfig) { mutableStateOf(currentConfig.refreshIntervalSec) }
    var connectionMode by remember(currentConfig) { mutableStateOf(currentConfig.connectionMode) }
    var sshHost by remember(currentConfig) { mutableStateOf(currentConfig.sshHost) }
    var sshPort by remember(currentConfig) { mutableStateOf(currentConfig.sshPort.toString()) }
    var sshUser by remember(currentConfig) { mutableStateOf(currentConfig.sshUser) }
    var sshPassword by remember(currentConfig) { mutableStateOf(currentConfig.sshPassword) }
    var sshPrivateKey by remember(currentConfig) { mutableStateOf(currentConfig.sshPrivateKey) }
    var sshPassphrase by remember(currentConfig) { mutableStateOf(currentConfig.sshPassphrase) }
    var profiles by remember(currentConfig) { mutableStateOf(currentConfig.profiles) }
    var activeProfileId by remember(currentConfig) { mutableStateOf(currentConfig.activeProfileId) }
    var profileName by remember { mutableStateOf("") }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentAppVersion = remember { AppUpdater.currentVersionName(context) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var releaseInfo by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }

    val trimmedUrl = baseUrl.trim().trimEnd('/')
    val normalizedUrl = if (trimmedUrl.isNotEmpty() && !trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://")) {
        "http://$trimmedUrl"
    } else {
        trimmedUrl
    }
    val urlValid = useDemoMode ||
        (connectionMode == com.example.servermonitor.data.repository.ConnectionMode.SSH && sshHost.isNotBlank() && sshUser.isNotBlank()) ||
        (connectionMode == com.example.servermonitor.data.repository.ConnectionMode.AGENT && (normalizedUrl.startsWith("http://") || normalizedUrl.startsWith("https://")))

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Server Connection",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.example.servermonitor.data.repository.ConnectionMode.entries.forEach { mode ->
                    FilterChip(
                        selected = connectionMode == mode,
                        onClick = { connectionMode = mode },
                        label = { Text(mode.label) }
                    )
                }
            }

            if (connectionMode == com.example.servermonitor.data.repository.ConnectionMode.AGENT) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        activeProfileId = null
                        if (it.isNotBlank()) useDemoMode = false
                    },
                    label = { Text("Server IP or URL") },
                    placeholder = { Text("192.168.1.100:8085 or http://192.168.1.100:8085") },
                    supportingText = {
                        Text("Entering an IP/URL automatically switches off Demo Mode")
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = authToken,
                    onValueChange = { authToken = it },
                    label = { Text("Bearer Token (optional)") },
                    placeholder = { Text("my-secret-token") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                val trimmedFallback = fallbackUrl.trim()
                val fallbackInvalid = trimmedFallback.isNotEmpty() &&
                    !trimmedFallback.startsWith("http://", ignoreCase = true) &&
                    !trimmedFallback.startsWith("https://", ignoreCase = true) &&
                    !trimmedFallback.contains(".")

                OutlinedTextField(
                    value = fallbackUrl,
                    onValueChange = { fallbackUrl = it },
                    label = { Text("Fallback URL (e.g. Tailscale, optional)") },
                    placeholder = { Text("http://100.x.x.x:8085") },
                    isError = fallbackInvalid,
                    supportingText = if (fallbackInvalid) {
                        { Text("Enter a valid URL like http://100.x.x.x:8085 (not a token)") }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = sshHost,
                    onValueChange = {
                        sshHost = it
                        if (it.isNotBlank()) useDemoMode = false
                    },
                    label = { Text("SSH Host / IP") },
                    placeholder = { Text("192.168.1.7") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sshUser,
                        onValueChange = { sshUser = it },
                        label = { Text("SSH User") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sshPort,
                        onValueChange = { sshPort = it.filter(Char::isDigit) },
                        label = { Text("Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.6f)
                    )
                }
                OutlinedTextField(
                    value = sshPassword,
                    onValueChange = { sshPassword = it },
                    label = { Text("SSH Password (optional if using key)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sshPrivateKey,
                    onValueChange = { sshPrivateKey = it },
                    label = { Text("SSH Private Key (Ed25519 / RSA, optional)") },
                    placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----") },
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (sshPrivateKey.isNotBlank()) {
                    OutlinedTextField(
                        value = sshPassphrase,
                        onValueChange = { sshPassphrase = it },
                        label = { Text("Key Passphrase (optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (profiles.isNotEmpty()) {
                Text(
                    text = "Saved Profiles",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    profiles.forEach { profile ->
                        FilterChip(
                            selected = !useDemoMode && activeProfileId == profile.id,
                            onClick = {
                                useDemoMode = false
                                activeProfileId = profile.id
                                baseUrl = profile.baseUrl
                                fallbackUrl = profile.fallbackUrl
                                authToken = profile.authToken
                                profileName = profile.name
                            },
                            label = { Text(profile.name) },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        profiles = profiles.filterNot { it.id == profile.id }
                                        if (activeProfileId == profile.id) activeProfileId = null
                                    },
                                    modifier = Modifier.height(20.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Delete profile")
                                }
                            }
                        )
                    }
                }
            }

            if (normalizedUrl.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = profileName,
                        onValueChange = { profileName = it },
                        label = { Text("Profile Name (e.g. Home Wi-Fi)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            val name = profileName.trim().ifEmpty { "Server ${profiles.size + 1}" }
                            val existingIdx = activeProfileId?.let { id -> profiles.indexOfFirst { it.id == id } } ?: -1
                            if (existingIdx >= 0) {
                                val updated = profiles[existingIdx].copy(
                                    name = name,
                                    baseUrl = normalizedUrl,
                                    fallbackUrl = fallbackUrl.trim().trimEnd('/'),
                                    authToken = authToken.trim()
                                )
                                profiles = profiles.toMutableList().apply { set(existingIdx, updated) }
                            } else {
                                val newProfile = ServerProfile(
                                    name = name,
                                    baseUrl = normalizedUrl,
                                    fallbackUrl = fallbackUrl.trim().trimEnd('/'),
                                    authToken = authToken.trim()
                                )
                                profiles = profiles + newProfile
                                activeProfileId = newProfile.id
                            }
                        }
                    ) {
                        Text(if (activeProfileId != null) "Update Profile" else "Save Profile")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Demo Mode", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Use built-in sample server data",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = useDemoMode, onCheckedChange = { useDemoMode = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Health & Resource Alerts", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Notify when containers stop or disk/CPU is high",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = alertsEnabled, onCheckedChange = { alertsEnabled = it })
            }

            Text(
                text = "Refresh Interval",
                style = MaterialTheme.typography.titleMedium
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(2 to "2s", 5 to "5s", 10 to "10s", 30 to "30s", 60 to "1m").forEach { (sec, label) ->
                    FilterChip(
                        selected = refreshIntervalSec == sec,
                        onClick = { refreshIntervalSec = sec },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val finalProfiles = if (!useDemoMode && activeProfileId != null) {
                            val idx = profiles.indexOfFirst { it.id == activeProfileId }
                            if (idx >= 0) {
                                val editedName = profileName.trim().ifEmpty { profiles[idx].name }
                                val updated = profiles[idx].copy(
                                    name = editedName,
                                    baseUrl = normalizedUrl,
                                    fallbackUrl = fallbackUrl.trim().trimEnd('/'),
                                    authToken = authToken.trim()
                                )
                                profiles.toMutableList().apply { set(idx, updated) }
                            } else {
                                profiles
                            }
                        } else {
                            profiles
                        }
                        onSave(
                            ServerConfig(
                                baseUrl = if (useDemoMode) trimmedUrl else normalizedUrl,
                                fallbackUrl = fallbackUrl.trim().trimEnd('/'),
                                authToken = authToken.trim(),
                                useDemoMode = useDemoMode,
                                profiles = finalProfiles,
                                activeProfileId = activeProfileId,
                                alertsEnabled = alertsEnabled,
                                refreshIntervalSec = refreshIntervalSec,
                                pinnedServiceIds = currentConfig.pinnedServiceIds,
                                sortOrder = currentConfig.sortOrder,
                                connectionMode = connectionMode,
                                sshHost = sshHost.trim(),
                                sshPort = sshPort.toIntOrNull()?.coerceIn(1, 65535) ?: 22,
                                sshUser = sshUser.trim(),
                                sshPassword = sshPassword,
                                sshPrivateKey = sshPrivateKey,
                                sshPassphrase = sshPassphrase
                            )
                        )
                    },
                    enabled = urlValid,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Connect")
                }
            }

            if (com.example.servermonitor.BuildConfig.ENABLE_SELF_UPDATE) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Updates",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Installed: v$currentAppVersion",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    enabled = !isCheckingUpdate && !isDownloadingUpdate,
                    onClick = {
                        isCheckingUpdate = true
                        updateStatusText = null
                        scope.launch {
                            AppUpdater.checkForUpdate(context)
                                .onSuccess { info ->
                                    releaseInfo = info
                                    updateStatusText = if (info.isNewer) {
                                        "v${info.latestVersion} is available!"
                                    } else {
                                        "You are on the latest version."
                                    }
                                }
                                .onFailure { err ->
                                    updateStatusText = err.message ?: "Update check failed"
                                }
                            isCheckingUpdate = false
                        }
                    }
                ) {
                    if (isCheckingUpdate) {
                        CircularProgressIndicator(modifier = Modifier.height(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Check for Update")
                    }
                }
            }

            updateStatusText?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = msg, style = MaterialTheme.typography.bodySmall)
                        val info = releaseInfo
                        if (info != null && info.isNewer) {
                            if (info.releaseNotes.isNotBlank()) {
                                Text(
                                    text = info.releaseNotes.take(300),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                enabled = !isDownloadingUpdate,
                                onClick = {
                                    isDownloadingUpdate = true
                                    scope.launch {
                                        AppUpdater.downloadAndInstall(context, info.downloadUrl)
                                            .onFailure { err ->
                                                updateStatusText = err.message ?: "Download failed"
                                            }
                                        isDownloadingUpdate = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (isDownloadingUpdate) "Downloading APK..."
                                    else "Download & Install v${info.latestVersion}"
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

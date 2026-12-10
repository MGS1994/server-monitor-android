package com.example.servermonitor.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class StackPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val image: String,
    val port: String,
    val volume: String,
    val env: String = ""
)

private val HOMELAB_PRESETS = listOf(
    StackPreset(
        id = "uptime-kuma",
        title = "Uptime Kuma",
        subtitle = "Self-hosted status & uptime monitor",
        image = "louislam/uptime-kuma:2",
        port = "3001:3001",
        volume = "./data:/app/data"
    ),
    StackPreset(
        id = "vaultwarden",
        title = "Vaultwarden",
        subtitle = "Lightweight Bitwarden-compatible server",
        image = "vaultwarden/server:latest",
        port = "8080:80",
        volume = "./vw-data:/data"
    ),
    StackPreset(
        id = "pihole",
        title = "Pi-hole",
        subtitle = "Network-wide DNS ad-blocker",
        image = "pihole/pihole:latest",
        port = "8081:80",
        volume = "./etc-pihole:/etc/pihole",
        env = "TZ=UTC"
    ),
    StackPreset(
        id = "jellyfin",
        title = "Jellyfin",
        subtitle = "Open-source media server",
        image = "lscr.io/linuxserver/jellyfin:latest",
        port = "8096:8096",
        volume = "./config:/config",
        env = "PUID=1000\nPGID=1000\nTZ=UTC"
    ),
    StackPreset(
        id = "nginx",
        title = "Nginx",
        subtitle = "Lightweight web server / static site",
        image = "nginx:alpine",
        port = "8088:80",
        volume = "./html:/usr/share/nginx/html:ro"
    )
)

internal fun buildComposeYamlFromForm(
    serviceName: String,
    image: String,
    portMapping: String,
    volumeMapping: String,
    envLines: String,
    restartPolicy: String
): String {
    val safeService = serviceName.trim().ifBlank { "app" }
    val safeImage = image.trim().ifBlank { "nginx:alpine" }
    val sb = StringBuilder()
    sb.appendLine("services:")
    sb.appendLine("  $safeService:")
    sb.appendLine("    image: $safeImage")
    sb.appendLine("    container_name: $safeService")
    sb.appendLine("    restart: ${restartPolicy.ifBlank { "unless-stopped" }}")

    val ports = portMapping.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (ports.isNotEmpty()) {
        sb.appendLine("    ports:")
        ports.forEach { p -> sb.appendLine("      - \"$p\"") }
    }

    val volumes = volumeMapping.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (volumes.isNotEmpty()) {
        sb.appendLine("    volumes:")
        volumes.forEach { v -> sb.appendLine("      - \"$v\"") }
    }

    val envs = envLines.lines().map { it.trim() }.filter { it.contains("=") }
    if (envs.isNotEmpty()) {
        sb.appendLine("    environment:")
        envs.forEach { e -> sb.appendLine("      - \"$e\"") }
    }
    return sb.toString()
}

internal fun extractHostPortsFromMappings(portMapping: String): List<Int> {
    return portMapping.lines()
        .map { it.trim().trim('"', '\'') }
        .filter { it.isNotEmpty() && ":" in it }
        .mapNotNull { line ->
            // Supports "8080:80", "127.0.0.1:8080:80/tcp"
            val parts = line.substringBefore("/").split(":")
            val hostStr = if (parts.size >= 3) parts[parts.size - 2] else parts[0]
            hostStr.toIntOrNull()?.takeIf { it in 1..65535 }
        }
        .distinct()
}

internal fun extractHostPortsFromYaml(yaml: String): List<Int> {
    val ports = mutableListOf<Int>()
    val regex = Regex("""["']?(?:\d{1,3}(?:\.\d{1,3}){3}:)?(\d{1,5}):\d{1,5}(?:/(?:tcp|udp))?["']?""")
    regex.findAll(yaml).forEach { m ->
        m.groupValues.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..65535 }?.let { ports.add(it) }
    }
    return ports.distinct()
}

internal fun findNextFreePort(preferred: Int, usedPorts: Set<Int>): Int {
    var candidate = preferred.coerceIn(1024, 65000)
    while (candidate in usedPorts && candidate < 65535) {
        candidate++
    }
    return candidate
}

internal fun parseDockerRunToCompose(command: String): Pair<String, String> {
    val tokens = mutableListOf<String>()
    val cur = StringBuilder()
    var quote: Char? = null
    val cleaned = command.replace("\\\n", " ").replace("\r", " ").replace("\n", " ").trim()
    var i = 0
    while (i < cleaned.length) {
        val ch = cleaned[i]
        if (quote != null) {
            if (ch == quote) {
                quote = null
            } else {
                cur.append(ch)
            }
        } else {
            when {
                ch == '"' || ch == '\'' -> quote = ch
                ch.isWhitespace() -> {
                    if (cur.isNotEmpty()) {
                        tokens.add(cur.toString())
                        cur.clear()
                    }
                }
                else -> cur.append(ch)
            }
        }
        i++
    }
    if (cur.isNotEmpty()) tokens.add(cur.toString())

    var idx = 0
    if (tokens.getOrNull(idx) == "sudo") idx++
    if (tokens.getOrNull(idx) == "docker") idx++
    if (tokens.getOrNull(idx) == "run") idx++

    var name = ""
    var restart = "unless-stopped"
    val ports = mutableListOf<String>()
    val volumes = mutableListOf<String>()
    val envs = mutableListOf<String>()
    var network = ""
    var image = ""

    while (idx < tokens.size) {
        val tok = tokens[idx]
        when {
            tok == "-d" || tok == "--detach" || tok == "--rm" || tok == "-it" || tok == "-i" || tok == "-t" -> idx++
            tok == "--name" && idx + 1 < tokens.size -> { name = tokens[idx + 1]; idx += 2 }
            tok.startsWith("--name=") -> { name = tok.substringAfter("="); idx++ }
            (tok == "-p" || tok == "--publish") && idx + 1 < tokens.size -> { ports.add(tokens[idx + 1]); idx += 2 }
            tok.startsWith("-p=") || tok.startsWith("--publish=") -> { ports.add(tok.substringAfter("=")); idx++ }
            (tok == "-v" || tok == "--volume") && idx + 1 < tokens.size -> { volumes.add(tokens[idx + 1]); idx += 2 }
            tok.startsWith("-v=") || tok.startsWith("--volume=") -> { volumes.add(tok.substringAfter("=")); idx++ }
            (tok == "-e" || tok == "--env") && idx + 1 < tokens.size -> { envs.add(tokens[idx + 1]); idx += 2 }
            tok.startsWith("-e=") || tok.startsWith("--env=") -> { envs.add(tok.substringAfter("=")); idx++ }
            tok == "--restart" && idx + 1 < tokens.size -> { restart = tokens[idx + 1]; idx += 2 }
            tok.startsWith("--restart=") -> { restart = tok.substringAfter("="); idx++ }
            (tok == "--network" || tok == "--net") && idx + 1 < tokens.size -> { network = tokens[idx + 1]; idx += 2 }
            tok.startsWith("--network=") -> { network = tok.substringAfter("="); idx++ }
            tok.startsWith("-") -> {
                // Skip unknown flag with value if next token doesn't start with '-' and isn't the last image token
                idx += if (idx + 2 < tokens.size && !tokens[idx + 1].startsWith("-") && !tok.contains("=")) 2 else 1
            }
            else -> {
                image = tok
                break
            }
        }
    }

    val safeService = name.ifBlank {
        image.substringAfterLast("/").substringBefore(":").replace(Regex("[^a-zA-Z0-9._-]"), "-")
    }.ifBlank { "app" }
    val yaml = buildString {
        appendLine(
            buildComposeYamlFromForm(
                serviceName = safeService,
                image = image.ifBlank { "nginx:alpine" },
                portMapping = ports.joinToString("\n"),
                volumeMapping = volumes.joinToString("\n"),
                envLines = envs.joinToString("\n"),
                restartPolicy = restart
            ).trimEnd()
        )
        if (network.isNotBlank() && network != "host") {
            appendLine("    network_mode: $network")
        }
    }
    return safeService to yaml
}

internal fun isPresetInstalled(
    preset: StackPreset,
    installedServices: List<com.example.servermonitor.data.model.ServiceInfo>
): Boolean {
    val presetImageRepo = preset.image.substringBefore(":").substringAfterLast("/").lowercase()
    return installedServices.any { svc ->
        val n = svc.name.lowercase()
        val img = svc.image.lowercase()
        preset.id in n || presetImageRepo in img
    }
}

@Composable
fun DeployStackDialog(
    isDeploying: Boolean,
    usedHostPorts: Set<Int> = emptySet(),
    installedServices: List<com.example.servermonitor.data.model.ServiceInfo> = emptyList(),
    stackDeployEnabled: Boolean = true,
    initialProject: String = "",
    initialYaml: String? = null,
    onDeploy: (project: String, content: String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var copiedEnableCmd by remember { mutableStateOf(false) }
    var hideInstalledPresets by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableIntStateOf(if (initialYaml != null) 2 else 0) } // 0 = Quick Form, 1 = Presets, 2 = YAML
    var stackName by remember { mutableStateOf(initialProject) }
    var imageName by remember { mutableStateOf("") }
    var portMapping by remember { mutableStateOf("") }
    var volumeMapping by remember { mutableStateOf("") }
    var envVars by remember { mutableStateOf("") }
    var restartPolicy by remember { mutableStateOf("unless-stopped") }
    var yamlContent by remember {
        mutableStateOf(
            initialYaml
                ?: "services:\n  app:\n    image: nginx:alpine\n    restart: unless-stopped\n    ports:\n      - \"8088:80\"\n"
        )
    }
    var showConfirm by remember { mutableStateOf(false) }

    val effectiveYaml = if (selectedTab == 2) {
        yamlContent
    } else {
        buildComposeYamlFromForm(
            serviceName = stackName,
            image = imageName,
            portMapping = portMapping,
            volumeMapping = volumeMapping,
            envLines = envVars,
            restartPolicy = restartPolicy
        )
    }

    val canDeploy = stackName.trim().matches(Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{0,63}$")) &&
        (selectedTab == 2 && yamlContent.isNotBlank() || selectedTab == 0 && imageName.isNotBlank()) &&
        !isDeploying

    Dialog(
        onDismissRequest = { if (!isDeploying) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Deploy New Stack",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Validated with docker compose config -q",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(enabled = !isDeploying, onClick = onDismiss) {
                        Text("Close")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (!stackDeployEnabled) {
                    Surface(
                        color = com.example.servermonitor.ui.theme.StatusColors.paused.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "⚠ Stack deployment is disabled on this agent",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = com.example.servermonitor.ui.theme.StatusColors.paused
                            )
                            Text(
                                text = "Add ALLOW_STACK_DEPLOY=true to /etc/server-monitor/agent.env and restart server-monitor-agent.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    clipboard.setText(
                                        androidx.compose.ui.text.AnnotatedString(
                                            "printf '\\nALLOW_STACK_DEPLOY=true\\n' | sudo tee -a /etc/server-monitor/agent.env && sudo systemctl restart server-monitor-agent"
                                        )
                                    )
                                    copiedEnableCmd = true
                                }
                            ) {
                                Text(if (copiedEnableCmd) "✓ Copied Enable Command" else "Copy Enable Command")
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Quick Form", "Presets", "YAML").forEachIndexed { idx, label ->
                        FilterChip(
                            selected = selectedTab == idx,
                            onClick = {
                                if (idx == 2 && selectedTab == 0 && imageName.isNotBlank()) {
                                    yamlContent = buildComposeYamlFromForm(
                                        stackName, imageName, portMapping, volumeMapping, envVars, restartPolicy
                                    )
                                }
                                selectedTab = idx
                            },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = stackName,
                    onValueChange = { stackName = it },
                    label = { Text("Stack Name (e.g. uptime-kuma)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                when (selectedTab) {
                    0 -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = imageName,
                                onValueChange = { imageName = it },
                                label = { Text("Docker Image (e.g. louislam/uptime-kuma:2)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = portMapping,
                                onValueChange = { portMapping = it },
                                label = { Text("Ports (one per line, e.g. 3001:3001)") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            val enteredPorts = remember(portMapping) { extractHostPortsFromMappings(portMapping) }
                            val conflictingPorts = remember(enteredPorts, usedHostPorts) {
                                enteredPorts.filter { it in usedHostPorts }
                            }
                            if (enteredPorts.isNotEmpty() && usedHostPorts.isNotEmpty()) {
                                if (conflictingPorts.isNotEmpty()) {
                                    val firstConflict = conflictingPorts.first()
                                    val suggested = findNextFreePort(firstConflict + 1, usedHostPorts)
                                    Surface(
                                        color = com.example.servermonitor.ui.theme.StatusColors.paused.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "⚠ Port $firstConflict is already in use",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = com.example.servermonitor.ui.theme.StatusColors.paused,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = {
                                                    portMapping = portMapping.replaceFirst(
                                                        "$firstConflict:",
                                                        "$suggested:"
                                                    )
                                                }
                                            ) {
                                                Text("Use $suggested")
                                            }
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "✓ Port ${enteredPorts.joinToString(", ")} available",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = com.example.servermonitor.ui.theme.StatusColors.running
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = volumeMapping,
                                onValueChange = { volumeMapping = it },
                                label = { Text("Volumes (one per line, e.g. ./data:/app/data)") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = envVars,
                                onValueChange = { envVars = it },
                                label = { Text("Environment (KEY=VALUE per line)") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Restart:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                listOf("unless-stopped", "always", "on-failure", "no").forEach { policy ->
                                    FilterChip(
                                        selected = restartPolicy == policy,
                                        onClick = { restartPolicy = policy },
                                        label = { Text(policy) }
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val installedCount = remember(installedServices) {
                                HOMELAB_PRESETS.count { isPresetInstalled(it, installedServices) }
                            }
                            if (installedCount > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$installedCount preset(s) already running",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FilterChip(
                                        selected = hideInstalledPresets,
                                        onClick = { hideInstalledPresets = !hideInstalledPresets },
                                        label = { Text(if (hideInstalledPresets) "Show installed" else "Hide installed") }
                                    )
                                }
                            }
                            val visiblePresets = HOMELAB_PRESETS.filter {
                                !hideInstalledPresets || !isPresetInstalled(it, installedServices)
                            }
                            if (visiblePresets.isEmpty()) {
                                Text(
                                    text = "All built-in presets are already installed! Tap \"Show installed\" or use Quick Form / YAML.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            visiblePresets.forEach { preset ->
                                val alreadyInstalled = isPresetInstalled(preset, installedServices)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    tonalElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(preset.title, fontWeight = FontWeight.SemiBold)
                                                if (alreadyInstalled) {
                                                    Text(
                                                        text = "✓ Installed",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = com.example.servermonitor.ui.theme.StatusColors.running
                                                    )
                                                }
                                            }
                                            Text(
                                                preset.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "${preset.image} • ${preset.port}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                stackName = preset.id
                                                imageName = preset.image
                                                portMapping = preset.port
                                                volumeMapping = preset.volume
                                                envVars = preset.env
                                                restartPolicy = "unless-stopped"
                                                yamlContent = buildComposeYamlFromForm(
                                                    preset.id,
                                                    preset.image,
                                                    preset.port,
                                                    preset.volume,
                                                    preset.env,
                                                    "unless-stopped"
                                                )
                                                selectedTab = 0
                                            }
                                        ) {
                                            Text("Use")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        var showDockerRunBox by remember { mutableStateOf(false) }
                        var dockerRunInput by remember { mutableStateOf("") }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "compose.yaml",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = { showDockerRunBox = !showDockerRunBox }) {
                                    Text(if (showDockerRunBox) "Hide Converter" else "From docker run")
                                }
                            }
                            if (showDockerRunBox) {
                                OutlinedTextField(
                                    value = dockerRunInput,
                                    onValueChange = { dockerRunInput = it },
                                    label = { Text("Paste docker run command...") },
                                    placeholder = { Text("docker run -d --name app -p 8088:80 nginx:alpine") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(
                                    onClick = {
                                        val (parsedName, parsedYaml) = parseDockerRunToCompose(dockerRunInput)
                                        if (stackName.isBlank()) stackName = parsedName
                                        yamlContent = parsedYaml
                                        showDockerRunBox = false
                                    },
                                    enabled = dockerRunInput.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Convert to compose.yaml")
                                }
                            }
                            OutlinedTextField(
                                value = yamlContent,
                                onValueChange = { yamlContent = it },
                                textStyle = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = { showConfirm = true },
                    enabled = canDeploy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isDeploying) "Deploying..." else "Validate & Deploy Stack")
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Deploy Stack \"${stackName.trim()}\"?") },
            text = {
                Text(
                    "The agent will check security policy, validate syntax with `docker compose config -q`, save `compose.yaml` under its stacks directory, and run `docker compose up -d`.\n\nRequires `ALLOW_STACK_DEPLOY=true` on the server agent."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showConfirm = false
                    onDeploy(stackName.trim(), effectiveYaml)
                }) {
                    Text("Deploy")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

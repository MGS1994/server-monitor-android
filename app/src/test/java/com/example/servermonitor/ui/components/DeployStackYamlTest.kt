package com.example.servermonitor.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeployStackYamlTest {
    @Test
    fun buildComposeYamlFromForm_generatesValidCompose() {
        val yaml = buildComposeYamlFromForm(
            serviceName = "uptime-kuma",
            image = "louislam/uptime-kuma:2",
            portMapping = "3001:3001",
            volumeMapping = "./data:/app/data",
            envLines = "TZ=UTC",
            restartPolicy = "unless-stopped"
        )
        assertTrue(yaml.contains("services:"))
        assertTrue(yaml.contains("  uptime-kuma:"))
        assertTrue(yaml.contains("    image: louislam/uptime-kuma:2"))
        assertTrue(yaml.contains("    restart: unless-stopped"))
        assertTrue(yaml.contains("      - \"3001:3001\""))
        assertTrue(yaml.contains("      - \"./data:/app/data\""))
        assertTrue(yaml.contains("      - \"TZ=UTC\""))
    }

    @Test
    fun portConflictHelpers_extractAndSuggestFreePort() {
        val ports = extractHostPortsFromMappings("8080:80\n127.0.0.1:3001:3001/tcp")
        assertEquals(listOf(8080, 3001), ports)
        assertEquals(8082, findNextFreePort(8080, setOf(8080, 8081, 3001)))
    }

    @Test
    fun formatServiceDisplayName_capitalizesBrandsAndCustomNames() {
        assertEquals("Sonarr", formatServiceDisplayName("sonarr"))
        assertEquals("Jellyfin", formatServiceDisplayName("jellyfin"))
        assertEquals("Uptime Kuma", formatServiceDisplayName("uptime-kuma"))
        assertEquals("Pi-hole", formatServiceDisplayName("pihole"))
        assertEquals("qBittorrent", formatServiceDisplayName("qbittorrent"))
        assertEquals("My Custom App", formatServiceDisplayName("my-custom-app"))
    }

    @Test
    fun isPresetInstalled_matchesRunningServiceByNameOrImage() {
        val services = listOf(
            com.example.servermonitor.data.model.ServiceInfo(
                id = "jellyfin",
                name = "jellyfin",
                description = "",
                image = "lscr.io/linuxserver/jellyfin:latest",
                portsSummary = "",
                status = com.example.servermonitor.data.model.ServiceStatus.RUNNING,
                currentVersion = "latest",
                availableUpdateVersion = null,
                port = 8096,
                pid = 1,
                cpuPercent = 0f,
                memoryMb = 0,
                uptime = ""
            )
        )
        val jellyfinPreset = StackPreset("jellyfin", "Jellyfin", "", "lscr.io/linuxserver/jellyfin:latest", "8096:8096", "./config:/config")
        val nginxPreset = StackPreset("nginx", "Nginx", "", "nginx:alpine", "8088:80", "./html:/usr/share/nginx/html:ro")
        assertTrue(isPresetInstalled(jellyfinPreset, services))
        org.junit.Assert.assertFalse(isPresetInstalled(nginxPreset, services))
    }
}

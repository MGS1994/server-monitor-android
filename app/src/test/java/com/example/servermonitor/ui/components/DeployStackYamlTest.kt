package com.example.servermonitor.ui.components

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
}

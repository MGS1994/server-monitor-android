package com.example.servermonitor.data.repository

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ServerProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val baseUrl: String,
    val authToken: String = ""
)

data class ServerConfig(
    val baseUrl: String = "",
    val authToken: String = "",
    val useDemoMode: Boolean = true,
    val profiles: List<ServerProfile> = emptyList(),
    val activeProfileId: String? = null,
    val alertsEnabled: Boolean = true
) {
    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')

    val isConfigured: Boolean
        get() = useDemoMode || normalizedBaseUrl.startsWith("http://") || normalizedBaseUrl.startsWith("https://")
}

interface ServerConfigStore {
    fun load(): ServerConfig
    fun save(config: ServerConfig)
}

class SharedPrefsServerConfigStore(context: Context) : ServerConfigStore {
    private val prefs = context.getSharedPreferences("server_monitor_prefs", Context.MODE_PRIVATE)

    override fun load(): ServerConfig {
        val profilesJson = prefs.getString(KEY_PROFILES, null)
        val profiles = if (!profilesJson.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(profilesJson)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            ServerProfile(
                                id = obj.optString("id", UUID.randomUUID().toString()),
                                name = obj.optString("name", "Server"),
                                baseUrl = obj.optString("baseUrl", ""),
                                authToken = obj.optString("authToken", "")
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        return ServerConfig(
            baseUrl = prefs.getString(KEY_BASE_URL, "") ?: "",
            authToken = prefs.getString(KEY_AUTH_TOKEN, "") ?: "",
            useDemoMode = prefs.getBoolean(KEY_DEMO_MODE, true),
            profiles = profiles,
            activeProfileId = prefs.getString(KEY_ACTIVE_PROFILE_ID, null),
            alertsEnabled = prefs.getBoolean(KEY_ALERTS_ENABLED, true)
        )
    }

    override fun save(config: ServerConfig) {
        val arr = JSONArray().apply {
            config.profiles.forEach { p ->
                put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("baseUrl", p.baseUrl.trim().trimEnd('/'))
                        put("authToken", p.authToken.trim())
                    }
                )
            }
        }
        prefs.edit()
            .putString(KEY_BASE_URL, config.normalizedBaseUrl)
            .putString(KEY_AUTH_TOKEN, config.authToken.trim())
            .putBoolean(KEY_DEMO_MODE, config.useDemoMode)
            .putString(KEY_PROFILES, arr.toString())
            .putString(KEY_ACTIVE_PROFILE_ID, config.activeProfileId)
            .putBoolean(KEY_ALERTS_ENABLED, config.alertsEnabled)
            .apply()
    }

    private companion object {
        const val KEY_BASE_URL = "base_url"
        const val KEY_AUTH_TOKEN = "auth_token"
        const val KEY_DEMO_MODE = "use_demo_mode"
        const val KEY_PROFILES = "server_profiles"
        const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        const val KEY_ALERTS_ENABLED = "alerts_enabled"
    }
}

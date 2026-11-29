package com.example.servermonitor.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ConnectionMode(val label: String) {
    AGENT("Server Agent"),
    SSH("Agentless SSH")
}

enum class ServiceSortOrder(val label: String) {
    PINNED("Pinned"),
    NAME_ASC("Name A–Z"),
    RUNNING_FIRST("Running"),
    CPU_DESC("CPU ↓"),
    MEMORY_DESC("Memory ↓")
}

data class ServerProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val baseUrl: String,
    val authToken: String = "",
    val fallbackUrl: String = ""
)

data class ServerConfig(
    val baseUrl: String = "",
    val fallbackUrl: String = "",
    val authToken: String = "",
    val useDemoMode: Boolean = true,
    val profiles: List<ServerProfile> = emptyList(),
    val activeProfileId: String? = null,
    val alertsEnabled: Boolean = true,
    val refreshIntervalSec: Int = 2,
    val pinnedServiceIds: List<String> = emptyList(),
    val sortOrder: ServiceSortOrder = ServiceSortOrder.PINNED,
    val connectionMode: ConnectionMode = ConnectionMode.AGENT,
    val sshHost: String = "",
    val sshPort: Int = 22,
    val sshUser: String = "mgs",
    val sshPassword: String = "",
    val sshPrivateKey: String = "",
    val sshPassphrase: String = ""
) {
    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')

    val normalizedFallbackUrl: String
        get() = fallbackUrl.trim().trimEnd('/').let {
            if (it.isNotEmpty() && !it.startsWith("http://") && !it.startsWith("https://")) "http://$it" else it
        }

    val isConfigured: Boolean
        get() = useDemoMode ||
            (connectionMode == ConnectionMode.SSH && sshHost.isNotBlank() && sshUser.isNotBlank()) ||
            (connectionMode == ConnectionMode.AGENT && (normalizedBaseUrl.startsWith("http://") || normalizedBaseUrl.startsWith("https://")))
}

interface ServerConfigStore {
    fun load(): ServerConfig
    fun save(config: ServerConfig)
}

class SharedPrefsServerConfigStore(context: Context) : ServerConfigStore {

    private val prefs: SharedPreferences = createEncryptedPrefs(context.applicationContext)

    private fun createEncryptedPrefs(appContext: Context): SharedPreferences {
        return runCatching {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            val encrypted = EncryptedSharedPreferences.create(
                appContext,
                ENCRYPTED_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
            // One-time migration from legacy plaintext prefs if present
            val legacy = appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            if (legacy.all.isNotEmpty() && encrypted.all.isEmpty()) {
                val cfg = readFrom(legacy)
                writeTo(encrypted, cfg)
                legacy.edit().clear().apply()
            }
            encrypted
        }.getOrElse {
            appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    override fun load(): ServerConfig = readFrom(prefs)

    override fun save(config: ServerConfig) = writeTo(prefs, config)

    private fun readFrom(source: SharedPreferences): ServerConfig {
        val profilesJson = source.getString(KEY_PROFILES, null)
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
                                authToken = obj.optString("authToken", ""),
                                fallbackUrl = obj.optString("fallbackUrl", "")
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val pinnedJson = source.getString(KEY_PINNED_IDS, null)
        val pinnedIds = if (!pinnedJson.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(pinnedJson)
                buildList {
                    for (i in 0 until arr.length()) {
                        val id = arr.optString(i, "").trim()
                        if (id.isNotEmpty()) add(id)
                    }
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val sortName = source.getString(KEY_SORT_ORDER, ServiceSortOrder.PINNED.name)
        val sortOrder = runCatching {
            ServiceSortOrder.valueOf(sortName ?: ServiceSortOrder.PINNED.name)
        }.getOrDefault(ServiceSortOrder.PINNED)

        val modeName = source.getString(KEY_CONNECTION_MODE, ConnectionMode.AGENT.name)
        val connectionMode = runCatching {
            ConnectionMode.valueOf(modeName ?: ConnectionMode.AGENT.name)
        }.getOrDefault(ConnectionMode.AGENT)

        return ServerConfig(
            baseUrl = source.getString(KEY_BASE_URL, "") ?: "",
            fallbackUrl = source.getString(KEY_FALLBACK_URL, "") ?: "",
            authToken = source.getString(KEY_AUTH_TOKEN, "") ?: "",
            useDemoMode = source.getBoolean(KEY_DEMO_MODE, true),
            profiles = profiles,
            activeProfileId = source.getString(KEY_ACTIVE_PROFILE_ID, null),
            alertsEnabled = source.getBoolean(KEY_ALERTS_ENABLED, true),
            refreshIntervalSec = source.getInt(KEY_REFRESH_INTERVAL_SEC, 2).coerceIn(2, 60),
            pinnedServiceIds = pinnedIds,
            sortOrder = sortOrder,
            connectionMode = connectionMode,
            sshHost = source.getString(KEY_SSH_HOST, "") ?: "",
            sshPort = source.getInt(KEY_SSH_PORT, 22).coerceIn(1, 65535),
            sshUser = source.getString(KEY_SSH_USER, "mgs") ?: "mgs",
            sshPassword = source.getString(KEY_SSH_PASSWORD, "") ?: "",
            sshPrivateKey = source.getString(KEY_SSH_PRIVATE_KEY, "") ?: "",
            sshPassphrase = source.getString(KEY_SSH_PASSPHRASE, "") ?: ""
        )
    }

    private fun writeTo(target: SharedPreferences, config: ServerConfig) {
        val arr = JSONArray().apply {
            config.profiles.forEach { p ->
                put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("baseUrl", p.baseUrl.trim().trimEnd('/'))
                        put("authToken", p.authToken.trim())
                        put("fallbackUrl", p.fallbackUrl.trim().trimEnd('/'))
                    }
                )
            }
        }
        target.edit()
            .putString(KEY_BASE_URL, config.normalizedBaseUrl)
            .putString(KEY_FALLBACK_URL, config.normalizedFallbackUrl)
            .putString(KEY_AUTH_TOKEN, config.authToken.trim())
            .putBoolean(KEY_DEMO_MODE, config.useDemoMode)
            .putString(KEY_PROFILES, arr.toString())
            .putString(KEY_ACTIVE_PROFILE_ID, config.activeProfileId)
            .putBoolean(KEY_ALERTS_ENABLED, config.alertsEnabled)
            .putInt(KEY_REFRESH_INTERVAL_SEC, config.refreshIntervalSec.coerceIn(2, 60))
            .putString(KEY_PINNED_IDS, JSONArray(config.pinnedServiceIds).toString())
            .putString(KEY_SORT_ORDER, config.sortOrder.name)
            .putString(KEY_CONNECTION_MODE, config.connectionMode.name)
            .putString(KEY_SSH_HOST, config.sshHost.trim())
            .putInt(KEY_SSH_PORT, config.sshPort.coerceIn(1, 65535))
            .putString(KEY_SSH_USER, config.sshUser.trim())
            .putString(KEY_SSH_PASSWORD, config.sshPassword)
            .putString(KEY_SSH_PRIVATE_KEY, config.sshPrivateKey)
            .putString(KEY_SSH_PASSPHRASE, config.sshPassphrase)
            .apply()
    }

    private companion object {
        const val LEGACY_PREFS_NAME = "server_monitor_prefs"
        const val ENCRYPTED_PREFS_NAME = "server_monitor_prefs_enc"
        const val KEY_BASE_URL = "base_url"
        const val KEY_FALLBACK_URL = "fallback_url"
        const val KEY_AUTH_TOKEN = "auth_token"
        const val KEY_DEMO_MODE = "use_demo_mode"
        const val KEY_PROFILES = "server_profiles"
        const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        const val KEY_ALERTS_ENABLED = "alerts_enabled"
        const val KEY_REFRESH_INTERVAL_SEC = "refresh_interval_sec"
        const val KEY_PINNED_IDS = "pinned_service_ids"
        const val KEY_SORT_ORDER = "service_sort_order"
        const val KEY_CONNECTION_MODE = "connection_mode"
        const val KEY_SSH_HOST = "ssh_host"
        const val KEY_SSH_PORT = "ssh_port"
        const val KEY_SSH_USER = "ssh_user"
        const val KEY_SSH_PASSWORD = "ssh_password"
        const val KEY_SSH_PRIVATE_KEY = "ssh_private_key"
        const val KEY_SSH_PASSPHRASE = "ssh_passphrase"
    }
}

package com.example.servermonitor.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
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
    val alertsEnabled: Boolean = true,
    val refreshIntervalSec: Int = 2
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
            baseUrl = source.getString(KEY_BASE_URL, "") ?: "",
            authToken = source.getString(KEY_AUTH_TOKEN, "") ?: "",
            useDemoMode = source.getBoolean(KEY_DEMO_MODE, true),
            profiles = profiles,
            activeProfileId = source.getString(KEY_ACTIVE_PROFILE_ID, null),
            alertsEnabled = source.getBoolean(KEY_ALERTS_ENABLED, true),
            refreshIntervalSec = source.getInt(KEY_REFRESH_INTERVAL_SEC, 2).coerceIn(2, 60)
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
                    }
                )
            }
        }
        target.edit()
            .putString(KEY_BASE_URL, config.normalizedBaseUrl)
            .putString(KEY_AUTH_TOKEN, config.authToken.trim())
            .putBoolean(KEY_DEMO_MODE, config.useDemoMode)
            .putString(KEY_PROFILES, arr.toString())
            .putString(KEY_ACTIVE_PROFILE_ID, config.activeProfileId)
            .putBoolean(KEY_ALERTS_ENABLED, config.alertsEnabled)
            .putInt(KEY_REFRESH_INTERVAL_SEC, config.refreshIntervalSec.coerceIn(2, 60))
            .apply()
    }

    private companion object {
        const val LEGACY_PREFS_NAME = "server_monitor_prefs"
        const val ENCRYPTED_PREFS_NAME = "server_monitor_prefs_enc"
        const val KEY_BASE_URL = "base_url"
        const val KEY_AUTH_TOKEN = "auth_token"
        const val KEY_DEMO_MODE = "use_demo_mode"
        const val KEY_PROFILES = "server_profiles"
        const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        const val KEY_ALERTS_ENABLED = "alerts_enabled"
        const val KEY_REFRESH_INTERVAL_SEC = "refresh_interval_sec"
    }
}

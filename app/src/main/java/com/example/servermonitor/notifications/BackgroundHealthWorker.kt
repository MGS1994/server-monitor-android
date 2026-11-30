package com.example.servermonitor.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.servermonitor.data.model.ServiceStatus
import com.example.servermonitor.data.repository.ConnectionMode
import com.example.servermonitor.data.repository.HttpServerRepository
import com.example.servermonitor.data.repository.SharedPrefsServerConfigStore
import java.util.concurrent.TimeUnit

object AlertPreferences {
    private const val PREFS_NAME = "server_alert_prefs"
    private const val KEY_BG_ENABLED = "bg_alerts_enabled"
    private const val KEY_BG_INTERVAL_MIN = "bg_interval_minutes"
    private const val KEY_MUTED_UNTIL = "alerts_muted_until_ms"
    private const val KEY_ACTIVE_ALERTS = "active_alert_keys"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isBackgroundAlertsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BG_ENABLED, true)

    fun setBackgroundAlertsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BG_ENABLED, enabled).apply()
    }

    fun getIntervalMinutes(context: Context): Long =
        prefs(context).getLong(KEY_BG_INTERVAL_MIN, 15L).coerceAtLeast(15L)

    fun setIntervalMinutes(context: Context, minutes: Long) {
        prefs(context).edit().putLong(KEY_BG_INTERVAL_MIN, minutes.coerceAtLeast(15L)).apply()
    }

    fun getMutedUntilEpochMs(context: Context): Long =
        prefs(context).getLong(KEY_MUTED_UNTIL, 0L)

    fun isMutedNow(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        getMutedUntilEpochMs(context) > nowMs

    fun muteForHours(context: Context, hours: Int) {
        val until = if (hours <= 0) 0L else System.currentTimeMillis() + hours * 3_600_000L
        prefs(context).edit().putLong(KEY_MUTED_UNTIL, until).apply()
    }

    fun getActiveAlertKeys(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_ACTIVE_ALERTS, emptySet()) ?: emptySet()

    fun setActiveAlertKeys(context: Context, keys: Set<String>) {
        prefs(context).edit().putStringSet(KEY_ACTIVE_ALERTS, keys).apply()
    }
}

class BackgroundHealthWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!AlertPreferences.isBackgroundAlertsEnabled(applicationContext)) {
            return Result.success()
        }
        if (AlertPreferences.isMutedNow(applicationContext)) {
            return Result.success()
        }

        val cfg = SharedPrefsServerConfigStore(applicationContext).load()
        if (cfg.useDemoMode || cfg.connectionMode != ConnectionMode.AGENT) {
            return Result.success()
        }
        val targets = cfg.profiles
            .filter { it.baseUrl.isNotBlank() }
            .ifEmpty {
                if (cfg.normalizedBaseUrl.isNotBlank()) {
                    listOf(
                        com.example.servermonitor.data.repository.ServerProfile(
                            id = "default",
                            name = "Server",
                            baseUrl = cfg.normalizedBaseUrl,
                            authToken = cfg.authToken,
                            fallbackUrl = cfg.normalizedFallbackUrl
                        )
                    )
                } else emptyList()
            }
        if (targets.isEmpty()) return Result.success()

        val notifier = AndroidServerAlertNotifier(applicationContext)
        val previousKeys = AlertPreferences.getActiveAlertKeys(applicationContext)
        val currentKeys = mutableSetOf<String>()

        for (profile in targets) {
            val primaryUrl = profile.baseUrl.trim().trimEnd('/').let {
                if (it.startsWith("http://") || it.startsWith("https://")) it else "http://$it"
            }
            val fallbackUrl = profile.fallbackUrl.trim().trimEnd('/').let {
                if (it.isBlank()) "" else if (it.startsWith("http://") || it.startsWith("https://")) it else "http://$it"
            }
            val repo = HttpServerRepository(
                baseUrl = primaryUrl,
                authToken = profile.authToken,
                fallbackBaseUrl = fallbackUrl
            )
            val snap = repo.fetchSnapshot().getOrNull() ?: continue
            val serverLabel = profile.name.ifBlank { snap.server.name }

            val diskPct = (snap.server.diskUsageFraction * 100f).toInt()
            if (diskPct >= 85) {
                val key = "bg_disk_${profile.id}"
                currentKeys.add(key)
                if (key !in previousKeys) {
                    notifier.notify(
                        key = key,
                        title = "$serverLabel: Disk usage high ($diskPct%)",
                        message = "Storage is at $diskPct% (${String.format("%.1f", snap.server.diskFreeGb)} GB free). Open Disk Cleanup to reclaim space."
                    )
                }
            }

            for (svc in snap.services) {
                val isOom = svc.oomKilled || svc.exitCode == 137
                val isDown = svc.status == ServiceStatus.ERROR || svc.status == ServiceStatus.STOPPED
                if (isOom || isDown) {
                    val key = "bg_svc_${profile.id}_${svc.id}"
                    currentKeys.add(key)
                    if (key !in previousKeys) {
                        val reason = when {
                            isOom -> "OOM killed (ExitCode 137)"
                            svc.status == ServiceStatus.ERROR -> "entered ERROR state (exit ${svc.exitCode})"
                            else -> "stopped unexpectedly"
                        }
                        notifier.notify(
                            key = key,
                            title = "$serverLabel: ${svc.name} alert",
                            message = "${svc.name} $reason."
                        )
                    }
                }
            }
        }

        AlertPreferences.setActiveAlertKeys(applicationContext, currentKeys)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "server_monitor_bg_health"

        fun syncSchedule(context: Context) {
            val wm = WorkManager.getInstance(context)
            if (!AlertPreferences.isBackgroundAlertsEnabled(context)) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val intervalMin = AlertPreferences.getIntervalMinutes(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<BackgroundHealthWorker>(intervalMin, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}

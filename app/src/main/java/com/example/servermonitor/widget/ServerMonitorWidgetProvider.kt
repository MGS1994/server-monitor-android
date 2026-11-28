package com.example.servermonitor.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.servermonitor.MainActivity
import com.example.servermonitor.R

class ServerMonitorWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        private const val PREFS_NAME = "server_monitor_widget"
        private const val KEY_SERVER_NAME = "server_name"
        private const val KEY_HEALTH = "health"
        private const val KEY_METRICS = "metrics"
        private const val KEY_SERVICES = "services"

        fun saveSnapshotAndRefresh(
            context: Context,
            serverName: String,
            health: String,
            metrics: String,
            servicesSummary: String
        ) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_SERVER_NAME, serverName)
                .putString(KEY_HEALTH, health)
                .putString(KEY_METRICS, metrics)
                .putString(KEY_SERVICES, servicesSummary)
                .apply()

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, ServerMonitorWidgetProvider::class.java)
            )
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val serverName = prefs.getString(KEY_SERVER_NAME, "Server Monitor") ?: "Server Monitor"
            val health = prefs.getString(KEY_HEALTH, "READY") ?: "READY"
            val metrics = prefs.getString(KEY_METRICS, "CPU: — • RAM: —") ?: "CPU: — • RAM: —"
            val services = prefs.getString(KEY_SERVICES, "Tap to open app") ?: "Tap to open app"

            val launchIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val views = RemoteViews(context.packageName, R.layout.widget_server_monitor).apply {
                setTextViewText(R.id.widget_server_name, serverName)
                setTextViewText(R.id.widget_health, health)
                setTextViewText(R.id.widget_metrics, metrics)
                setTextViewText(R.id.widget_services, services)
                setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

package com.example.servermonitor.data.repository

import com.example.servermonitor.data.model.HistoryRange
import com.example.servermonitor.data.model.HostProcess
import com.example.servermonitor.data.model.HostToolsInfo
import com.example.servermonitor.data.model.MetricsSample
import com.example.servermonitor.data.model.ServerHealth
import com.example.servermonitor.data.model.ServerSnapshot
import com.example.servermonitor.data.model.ServerStatus
import com.example.servermonitor.data.model.ServiceInfo
import com.example.servermonitor.data.model.ServiceStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

class HttpServerRepository(
    private val baseUrl: String,
    private val authToken: String = ""
) : ServerRepository {

    override suspend fun fetchSnapshot(): Result<ServerSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("GET", "$baseUrl/api/status")
            parseSnapshot(json)
        }
    }

    override fun observeSnapshots(): Flow<Result<ServerSnapshot>> = flow {
        var connection: HttpURLConnection? = null
        try {
            connection = (URI("$baseUrl/api/events").toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 15_000
                setRequestProperty("Accept", "text/event-stream")
                if (authToken.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $authToken")
                }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IOException("SSE HTTP $code")
            }
            val reader = connection.inputStream.bufferedReader()
            while (currentCoroutineContext().isActive) {
                val line = reader.readLine() ?: break
                if (line.startsWith("data:")) {
                    val data = line.removePrefix("data:").trim()
                    if (data.isNotEmpty()) {
                        emit(runCatching { parseSnapshot(JSONObject(data)) })
                    }
                }
            }
            emit(Result.failure(IOException("SSE stream closed")))
        } catch (t: Throwable) {
            emit(Result.failure(t))
        } finally {
            connection?.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun fetchHistory(range: HistoryRange): Result<List<MetricsSample>> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("GET", "$baseUrl/api/history?range=${range.apiKey}")
            val arr = json.optJSONArray("samples") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        MetricsSample(
                            timestampMs = obj.optLong("ts", 0L),
                            cpuPercent = obj.optDouble("cpu", 0.0).toFloat(),
                            memoryPercent = obj.optDouble("mem", 0.0).toFloat(),
                            diskPercent = obj.optDouble("disk", 0.0).toFloat(),
                            networkInMbps = obj.optDouble("netIn", 0.0).toFloat(),
                            networkOutMbps = obj.optDouble("netOut", 0.0).toFloat()
                        )
                    )
                }
            }
        }
    }

    override suspend fun startService(serviceId: String): Result<ServiceInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("POST", "$baseUrl/api/services/$serviceId/start")
            parseService(json)
        }
    }

    override suspend fun pauseService(serviceId: String): Result<ServiceInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("POST", "$baseUrl/api/services/$serviceId/pause")
            parseService(json)
        }
    }

    override suspend fun restartService(serviceId: String): Result<ServiceInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("POST", "$baseUrl/api/services/$serviceId/restart", readTimeoutMs = 45_000)
            parseService(json)
        }
    }

    override suspend fun updateService(serviceId: String): Result<ServiceInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("POST", "$baseUrl/api/services/$serviceId/update", readTimeoutMs = 120_000)
            parseService(json)
        }
    }

    override suspend fun fetchServiceLogs(serviceId: String, tail: Int): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("GET", "$baseUrl/api/services/$serviceId/logs?tail=$tail")
            val arr = json.optJSONArray("logs") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    add(arr.optString(i))
                }
            }
        }
    }

    override suspend fun pruneDockerImages(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("POST", "$baseUrl/api/docker/prune", readTimeoutMs = 60_000)
            json.optString("message", "Unused images pruned")
        }
    }

    override suspend fun fetchHostProcesses(): Result<List<HostProcess>> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("GET", "$baseUrl/api/host/processes")
            val arr = json.optJSONArray("processes") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        HostProcess(
                            pid = obj.optInt("pid", 0),
                            command = obj.optString("command", ""),
                            cpuPercent = obj.optDouble("cpuPercent", 0.0).toFloat(),
                            memoryPercent = obj.optDouble("memoryPercent", 0.0).toFloat()
                        )
                    )
                }
            }
        }
    }

    override suspend fun fetchHostTools(): Result<HostToolsInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("GET", "$baseUrl/api/host/tools")
            HostToolsInfo(
                diskDf = json.optString("diskDf", ""),
                memoryFree = json.optString("memoryFree", ""),
                tailscaleStatus = json.optString("tailscaleStatus", "")
            )
        }
    }

    private fun requestJson(
        method: String,
        urlString: String,
        readTimeoutMs: Int = 10_000
    ): JSONObject {
        val connection = (URI(urlString).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8000
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            if (authToken.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer $authToken")
            }
            if (method == "POST") {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write("{}".toByteArray()) }
            }
        }

        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IOException("HTTP $code: ${body.ifBlank { connection.responseMessage }}")
            }
            JSONObject(body.ifBlank { "{}" })
        } finally {
            connection.disconnect()
        }
    }

    private fun parseSnapshot(root: JSONObject): ServerSnapshot {
        val srv = root.optJSONObject("server") ?: root
        val dockerSummary = srv.optString("dockerDiskSummary", "")
            .takeIf { it.isNotBlank() && it != "null" }

        val serverStatus = ServerStatus(
            name = srv.optString("name", "Server"),
            host = srv.optString("host", baseUrl),
            osInfo = srv.optString("osInfo", srv.optString("os", "Linux")),
            uptime = srv.optString("uptime", "—"),
            health = parseHealth(srv.optString("health", "ONLINE")),
            cpuUsagePercent = srv.optDouble("cpuUsagePercent", srv.optDouble("cpu", 0.0)).toFloat(),
            memoryUsedGb = srv.optDouble("memoryUsedGb", 0.0).toFloat(),
            memoryTotalGb = srv.optDouble("memoryTotalGb", 1.0).toFloat(),
            diskUsedGb = srv.optDouble("diskUsedGb", 0.0).toFloat(),
            diskTotalGb = srv.optDouble("diskTotalGb", 1.0).toFloat(),
            networkInMbps = srv.optDouble("networkInMbps", 0.0).toFloat(),
            networkOutMbps = srv.optDouble("networkOutMbps", 0.0).toFloat(),
            dockerDiskSummary = dockerSummary,
            lastUpdatedEpochMs = System.currentTimeMillis()
        )

        val servicesArray = root.optJSONArray("services") ?: JSONArray()
        val services = buildList {
            for (i in 0 until servicesArray.length()) {
                add(parseService(servicesArray.getJSONObject(i)))
            }
        }
        return ServerSnapshot(server = serverStatus, services = services)
    }

    private fun parseService(obj: JSONObject): ServiceInfo {
        val logsArray = obj.optJSONArray("recentLogs") ?: obj.optJSONArray("logs")
        val logs = buildList {
            if (logsArray != null) {
                for (i in 0 until logsArray.length()) {
                    add(logsArray.optString(i))
                }
            }
        }
        val portVal = obj.optInt("port", -1).takeIf { it > 0 }
        val pidVal = obj.optInt("pid", -1).takeIf { it > 0 }
        val updateVer = obj.optString("availableUpdateVersion", "")
            .takeIf { it.isNotBlank() && it != "null" }
        val healthNote = obj.optString("healthNote", "")
            .takeIf { it.isNotBlank() && it != "null" }
        val extraSummary = obj.optString("extraSummary", "")
            .takeIf { it.isNotBlank() && it != "null" }

        return ServiceInfo(
            id = obj.optString("id", obj.optString("name")),
            name = obj.optString("name", "unknown"),
            description = obj.optString("description", obj.optString("image", "")),
            image = obj.optString("image", ""),
            portsSummary = obj.optString("portsSummary", obj.optString("ports", "")),
            healthNote = healthNote,
            extraSummary = extraSummary,
            status = parseServiceStatus(obj.optString("status", "RUNNING")),
            currentVersion = obj.optString("currentVersion", obj.optString("version", "latest")),
            availableUpdateVersion = updateVer,
            port = portVal,
            pid = pidVal,
            cpuPercent = obj.optDouble("cpuPercent", obj.optDouble("cpu", 0.0)).toFloat(),
            memoryMb = obj.optInt("memoryMb", 0),
            uptime = obj.optString("uptime", "—"),
            recentLogs = logs
        )
    }

    private fun parseHealth(raw: String): ServerHealth = when (raw.uppercase()) {
        "DEGRADED" -> ServerHealth.DEGRADED
        "OFFLINE" -> ServerHealth.OFFLINE
        else -> ServerHealth.ONLINE
    }

    private fun parseServiceStatus(raw: String): ServiceStatus = when (raw.uppercase()) {
        "PAUSED" -> ServiceStatus.PAUSED
        "STOPPED", "INACTIVE", "DEAD" -> ServiceStatus.STOPPED
        "UPDATING" -> ServiceStatus.UPDATING
        "ERROR", "FAILED" -> ServiceStatus.ERROR
        else -> ServiceStatus.RUNNING
    }
}

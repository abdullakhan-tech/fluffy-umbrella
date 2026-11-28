package com.example.data.remote

import android.net.Uri
import com.example.BuildConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val TAG = "CompanionBackendClient"
private const val CONNECT_TIMEOUT_MS = 6000
private const val READ_TIMEOUT_MS = 30000

data class CompanionHealth(
    val status: String,
    val app: String,
    val version: String,
    val environment: String
)

data class CompanionChatMessage(
    val role: String,
    val content: String
)

data class CompanionChatResponse(
    val reply: String,
    val modelUsed: String,
    val provider: String,
    val executionTimeMs: Double,
    val sessionId: String?
)

data class CompanionOrbState(
    val state: String,
    val pulseRateHz: Double,
    val glowColorHex: String,
    val activeConnections: Int
)

data class CompanionAgentTaskResponse(
    val status: String,
    val toolUsed: String,
    val summary: String,
    val executionTimeMs: Double
)

data class CompanionMemory(
    val memoryId: String,
    val content: String,
    val tags: List<String>,
    val createdAt: String,
    val updatedAt: String
)

class CompanionBackendClient(
    private val defaultBaseUrl: String = "http://10.0.2.2:8000"
) {

    internal fun normalizeUrl(baseUrl: String): String {
        val normalized = baseUrl.trim().trimEnd('/')
        val uri = Uri.parse(normalized)
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        val localDevelopmentHosts = setOf("localhost", "127.0.0.1", "::1", "10.0.2.2")
        require(!host.isNullOrBlank()) { "A backend host is required." }
        val secure = scheme == "https"
        val permittedDebugLoopback = BuildConfig.DEBUG && scheme == "http" && host in localDevelopmentHosts
        require(secure || permittedDebugLoopback) {
            "The companion backend must use HTTPS. HTTP is allowed only for debug loopback development."
        }
        require(uri.userInfo.isNullOrBlank()) {
            "Backend URLs must not embed usernames or passwords."
        }
        return normalized
    }

    private suspend fun applyFirebaseAuthHeaders(connection: HttpURLConnection) {
        val user = FirebaseAuth.getInstance().currentUser
            ?: error("Sign in to Zaythar AI before using the companion backend.")
        val idToken = user.getIdToken(false).await().token
            ?: error("Firebase authentication token is unavailable.")
        val appCheckToken = FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
            ?: error("Firebase App Check attestation is unavailable.")
        connection.setRequestProperty("Authorization", "Bearer $idToken")
        connection.setRequestProperty("X-Firebase-AppCheck", appCheckToken)
    }

    suspend fun checkHealth(baseUrl: String = defaultBaseUrl): Result<CompanionHealth> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetUrl = "${normalizeUrl(baseUrl)}/health"
                val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = CONNECT_TIMEOUT_MS
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    val code = conn.responseCode
                    if (code != HttpURLConnection.HTTP_OK) {
                        error("Health check failed with HTTP $code")
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    CompanionHealth(
                        status = json.optString("status", "unknown"),
                        app = json.optString("app", "Zaythar AI Companion Backend"),
                        version = json.optString("version", "1.0.0"),
                        environment = json.optString("environment", "production")
                    )
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun getOrbVisualState(baseUrl: String = defaultBaseUrl): Result<CompanionOrbState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetUrl = "${normalizeUrl(baseUrl)}/api/v1/orb/animation-state"
                val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = CONNECT_TIMEOUT_MS
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    val code = conn.responseCode
                    if (code != HttpURLConnection.HTTP_OK) {
                        error("Orb state request failed with HTTP $code")
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    CompanionOrbState(
                        state = json.optString("state", "idle"),
                        pulseRateHz = json.optDouble("pulse_rate_hz", 1.2),
                        glowColorHex = json.optString("glow_color_hex", "#00D2FF"),
                        activeConnections = json.optInt("active_connections", 1)
                    )
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun sendChatMessage(
        baseUrl: String = defaultBaseUrl,
        messages: List<CompanionChatMessage>,
        provider: String = "auto",
        model: String? = null,
        temperature: Float = 0.7f,
        sessionId: String? = null,
        persona: String? = null,
        honorific: String? = null
    ): Result<CompanionChatResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = "${normalizeUrl(baseUrl)}/api/v1/chat"
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }

            applyFirebaseAuthHeaders(conn)

            val payload = JSONObject().apply {
                val msgArray = JSONArray()
                messages.forEach { m ->
                    msgArray.put(JSONObject().apply {
                        put("role", m.role)
                        put("content", m.content)
                    })
                }
                put("messages", msgArray)
                put("provider", provider)
                if (!model.isNullOrBlank()) put("model", model)
                put("temperature", temperature.toDouble())
                if (!sessionId.isNullOrBlank()) put("session_id", sessionId)
                if (!persona.isNullOrBlank()) put("persona", persona)
                if (!honorific.isNullOrBlank()) put("honorific", honorific)
            }

            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    error("Chat failed with HTTP $code")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                CompanionChatResponse(
                    reply = json.optString("reply", ""),
                    modelUsed = json.optString("model_used", "companion-local"),
                    provider = json.optString("provider_used", json.optString("provider", provider)),
                    executionTimeMs = json.optDouble("execution_time_ms", 0.0),
                    sessionId = json.optString("session_id").takeIf { it.isNotBlank() }
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    fun streamChatMessage(
        baseUrl: String = defaultBaseUrl,
        messages: List<CompanionChatMessage>,
        provider: String = "auto",
        model: String? = null,
        temperature: Float = 0.7f,
        persona: String? = null,
        honorific: String? = null
    ): Flow<String> = flow {
        val targetUrl = "${normalizeUrl(baseUrl)}/api/v1/chat/stream"
        val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "text/event-stream")
        }

        applyFirebaseAuthHeaders(conn)

        val payload = JSONObject().apply {
            val msgArray = JSONArray()
            messages.forEach { m ->
                msgArray.put(JSONObject().apply {
                    put("role", m.role)
                    put("content", m.content)
                })
            }
            put("messages", msgArray)
            put("provider", provider)
            if (!model.isNullOrBlank()) put("model", model)
            put("temperature", temperature.toDouble())
            if (!persona.isNullOrBlank()) put("persona", persona)
            if (!honorific.isNullOrBlank()) put("honorific", honorific)
        }

        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Stream request failed with HTTP $code")
            }

            val reader = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val currentLine = line ?: break
                if (currentLine.startsWith("data:")) {
                    val rawData = currentLine.removePrefix("data:").trim()
                    if (rawData.isNotEmpty()) {
                        val token = runCatching {
                            val json = JSONObject(rawData)
                            json.optString("chunk", json.optString("token", ""))
                        }.getOrDefault(rawData)
                        if (token.isNotEmpty()) {
                            emit(token)
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun executeAgentTask(
        baseUrl: String = defaultBaseUrl,
        task: String,
        context: String? = null,
        toolHint: String? = null
    ): Result<CompanionAgentTaskResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = "${normalizeUrl(baseUrl)}/api/v1/agent/task"
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }

            applyFirebaseAuthHeaders(conn)

            val payload = JSONObject().apply {
                put("task", task)
                if (!context.isNullOrBlank()) put("context", context)
                if (!toolHint.isNullOrBlank()) put("tool_hint", toolHint)
            }

            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    error("Agent task failed with HTTP $code")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                CompanionAgentTaskResponse(
                    status = json.optString("status", "unknown"),
                    toolUsed = json.optString("tool_used", "none"),
                    summary = json.optString("summary", ""),
                    executionTimeMs = json.optDouble("execution_time_ms", 0.0)
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun parseMemory(json: JSONObject): CompanionMemory {
        val tagsJson = json.optJSONArray("tags") ?: JSONArray()
        val tags = (0 until tagsJson.length()).mapNotNull { index ->
            tagsJson.optString(index).takeIf { it.isNotBlank() }
        }
        return CompanionMemory(
            memoryId = json.optString("memory_id"),
            content = json.optString("content"),
            tags = tags,
            createdAt = json.optString("created_at"),
            updatedAt = json.optString("updated_at")
        )
    }

    suspend fun saveMemory(
        baseUrl: String = defaultBaseUrl,
        content: String,
        tags: List<String> = emptyList()
    ): Result<CompanionMemory> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("${normalizeUrl(baseUrl)}/api/v1/memories").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }
            applyFirebaseAuthHeaders(conn)
            val payload = JSONObject().apply {
                put("content", content)
                put("tags", JSONArray(tags))
            }
            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
                if (conn.responseCode != HttpURLConnection.HTTP_CREATED) {
                    error("Memory save failed with HTTP ${conn.responseCode}")
                }
                parseMemory(JSONObject(conn.inputStream.bufferedReader().use { it.readText() }))
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun searchMemories(
        baseUrl: String = defaultBaseUrl,
        query: String = "",
        limit: Int = 20
    ): Result<List<CompanionMemory>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedQuery = URLEncoder.encode(query, Charsets.UTF_8.name())
            val safeLimit = limit.coerceIn(1, 50)
            val target = "${normalizeUrl(baseUrl)}/api/v1/memories?q=$encodedQuery&limit=$safeLimit"
            val conn = (URL(target).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
            }
            applyFirebaseAuthHeaders(conn)
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    error("Memory search failed with HTTP ${conn.responseCode}")
                }
                val array = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                (0 until array.length()).map { index -> parseMemory(array.getJSONObject(index)) }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun deleteMemory(
        baseUrl: String = defaultBaseUrl,
        memoryId: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            require(memoryId.matches(Regex("^[a-f0-9]{32}$"))) { "Invalid memory identifier." }
            val conn = (URL("${normalizeUrl(baseUrl)}/api/v1/memories/$memoryId").openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
            }
            applyFirebaseAuthHeaders(conn)
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    error("Memory delete failed with HTTP ${conn.responseCode}")
                }
                JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optBoolean("deleted")
            } finally {
                conn.disconnect()
            }
        }
    }

}

package com.example.domain

import android.util.Log
import com.example.data.local.ZaytharPreferences
import com.example.data.remote.CompanionBackendClient
import com.example.data.remote.CompanionChatMessage
import com.example.data.remote.FirestoreSessionMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.FlowCollector

private const val TAG = "CompanionAiBridge"

object CompanionAiBridge {
    val client = CompanionBackendClient()

    /**
     * Routes text chat to the configured server-side provider. API keys never enter the Android app.
     * The provider's internal reasoning is not exposed; the server returns only the final answer.
     */
    suspend fun streamFromCompanion(
        prefs: ZaytharPreferences,
        message: String,
        recentHistory: List<FirestoreSessionMessage>,
        temperature: Float,
        provider: String,
        model: String?,
        sessionId: String,
        reasoningEffort: String,
        collector: FlowCollector<ChatStreamEvent>
    ) {
        require(message.isNotBlank()) { "Enter a message before sending." }
        require(provider in setOf("auto", "openai", "anthropic", "gemini", "ollama")) {
            "Unsupported companion provider."
        }

        val companionMessages = recentHistory
            .filter { it.text.isNotBlank() && it.text != "PROCESSING REQUEST…" }
            .takeLast(10)
            .map { item ->
                CompanionChatMessage(
                    role = if (item.role == "user") "user" else "assistant",
                    content = item.text.take(4000)
                )
            }
            .plus(CompanionChatMessage(role = "user", content = message))

        val label = model?.let { "$provider:$it" } ?: "companion:$provider"
        try {
            val accumulated = StringBuilder()
            client.streamChatMessage(
                baseUrl = prefs.companionBackendUrl,
                messages = companionMessages,
                provider = provider,
                model = model,
                temperature = temperature,
                persona = prefs.selectedPersona,
                honorific = prefs.honorific,
                sessionId = sessionId,
                reasoningEffort = reasoningEffort
            ).collect { token ->
                accumulated.append(token)
                collector.emit(
                    ChatStreamEvent.Chunk(
                        accumulatedText = accumulated.toString(),
                        modelLabel = label
                    )
                )
            }
            val finalText = accumulated.toString().trim()
            if (finalText.isBlank()) {
                throw IllegalStateException("The companion server returned an empty response.")
            }
            collector.emit(ChatStreamEvent.Completed(finalText = finalText, modelLabel = label))
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            Log.w(TAG, "Companion provider request failed (${failure.javaClass.simpleName}).")
            throw IllegalStateException(
                "Companion AI is unavailable. Check the HTTPS backend URL, server provider key, and Firebase App Check configuration.",
                failure
            )
        }
    }
}

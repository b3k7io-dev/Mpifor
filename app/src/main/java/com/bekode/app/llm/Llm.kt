package com.bekode.app.llm

import com.bekode.app.core.ChatMessage
import com.bekode.app.core.ToolCallData
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
enum class ProviderType(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
) {
    GEMINI("gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-pro"),
    ANTHROPIC("anthropic", "Anthropic", "https://api.anthropic.com", "claude-3-7-sonnet-20250219"),
    OPENAI("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4.1"),
    DEEPSEEK("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
    OPENROUTER("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.5-pro"),
    OPENAI_COMPAT("custom", "OpenAI-Compatible", "http://127.0.0.1:11434/v1", "llama3.2"),
}

@Serializable
data class ProviderConfig(
    val id: String,
    val type: ProviderType,
    val model: String,
    val baseUrl: String,
)

data class ToolSchema(
    val name: String,
    val description: String,
    val parametersJson: JsonObject,
)

sealed interface StreamEvent {
    data class TextDelta(val text: String) : StreamEvent
    data class ThinkingDelta(val text: String) : StreamEvent
    data class ToolCallReady(val call: ToolCallData) : StreamEvent
    data class Usage(val outputTokens: Int) : StreamEvent
    data class Failure(val message: String, val code: Int? = null) : StreamEvent
    data class ProviderFallback(val fromId: String, val toId: String, val reason: String) : StreamEvent
    data object Done : StreamEvent
}

interface LlmProvider {
    fun streamChat(
        config: ProviderConfig,
        apiKey: String,
        systemPrompt: String,
        messages: List<ChatMessage>,
        tools: List<ToolSchema>,
        includeImages: Boolean,
    ): Flow<StreamEvent>
}

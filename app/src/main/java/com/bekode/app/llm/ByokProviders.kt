package com.bekode.app.llm

import com.bekode.app.core.ChatMessage
import com.bekode.app.core.Role
import com.bekode.app.core.ToolCallData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

object ByokClient {
    val json = Json { ignoreUnknownKeys = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    fun providerFor(type: ProviderType): LlmProvider = when (type) {
        ProviderType.GEMINI -> GeminiByokProvider(httpClient, json)
        ProviderType.ANTHROPIC -> AnthropicByokProvider(httpClient, json)
        ProviderType.OPENAI,
        ProviderType.DEEPSEEK,
        ProviderType.OPENROUTER,
        ProviderType.OPENAI_COMPAT -> OpenAiCompatByokProvider(httpClient, json)
    }

    fun streamWithFallback(
        primary: ProviderConfig,
        primaryKey: String,
        fallback: Pair<ProviderConfig, String>?,
        systemPrompt: String,
        messages: List<ChatMessage>,
        tools: List<ToolSchema>,
        includeImages: Boolean,
    ): Flow<StreamEvent> = flow {
        var emittedOutput = false
        var failed: StreamEvent.Failure? = null
        providerFor(primary.type).streamChat(primary, primaryKey, systemPrompt, messages, tools, includeImages).collect { ev ->
            when (ev) {
                is StreamEvent.TextDelta, is StreamEvent.ToolCallReady -> {
                    emittedOutput = true
                    emit(ev)
                }
                is StreamEvent.Failure -> failed = ev
                StreamEvent.Done -> if (failed == null) emit(ev)
                else -> emit(ev)
            }
        }
        val err = failed
        if (err != null) {
            if (!emittedOutput && fallback != null && fallback.second.isNotBlank()) {
                emit(StreamEvent.ProviderFallback(primary.id, fallback.first.id, err.message))
                providerFor(fallback.first.type)
                    .streamChat(fallback.first, fallback.second, systemPrompt, messages, tools, includeImages)
                    .collect { emit(it) }
            } else {
                emit(err)
            }
        }
    }

    suspend fun testConnection(config: ProviderConfig, apiKey: String): Result<String> = runCatching {
        val isLocal = config.baseUrl.contains("127.0.0.1") || config.baseUrl.contains("localhost")
        if (apiKey.isBlank() && !isLocal) error("API key is empty")
        val testMsgs = listOf(ChatMessage(role = Role.USER, text = "Reply OK"))
        val sb = StringBuilder()
        var failureMsg: String? = null
        providerFor(config.type).streamChat(config, apiKey, "Reply concisely.", testMsgs, emptyList(), false).collect { ev ->
            when (ev) {
                is StreamEvent.TextDelta -> sb.append(ev.text)
                is StreamEvent.Failure -> failureMsg = ev.message
                else -> Unit
            }
        }
        if (failureMsg != null) error(failureMsg!!)
        sb.toString().trim().ifBlank { "OK" }
    }

    internal fun buildJsonRequest(url: String, body: JsonObject, headers: Map<String, String>): Request {
        val rb = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMedia))
        headers.forEach { (k, v) -> rb.header(k, v) }
        return rb.build()
    }

    internal fun sseFlow(request: Request): Flow<String> = callbackFlow {
        val call = httpClient.newCall(request)
        val job = launch(Dispatchers.IO) {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = resp.body?.string()?.take(600).orEmpty()
                        close(IOException("HTTP ${resp.code}: ${errBody.ifBlank { resp.message }}"))
                        return@launch
                    }
                    val source = resp.body?.source() ?: run {
                        close()
                        return@launch
                    }
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val payload = line.removePrefix("data:").trim()
                        if (payload == "[DONE]") break
                        if (payload.isNotEmpty()) send(payload)
                    }
                }
                close()
            } catch (e: Exception) {
                close(e)
            }
        }
        awaitClose {
            call.cancel()
            job.cancel()
        }
    }.flowOn(Dispatchers.IO)
}

private class GeminiByokProvider(
    private val client: OkHttpClient,
    private val json: Json,
) : LlmProvider {
    override fun streamChat(
        config: ProviderConfig,
        apiKey: String,
        systemPrompt: String,
        messages: List<ChatMessage>,
        tools: List<ToolSchema>,
        includeImages: Boolean,
    ): Flow<StreamEvent> = flow {
        val contents = buildJsonArray {
            messages.filter { it.role != Role.SYSTEM }.forEach { msg ->
                when (msg.role) {
                    Role.USER -> add(buildJsonObject {
                        put("role", "user")
                        put("parts", buildJsonArray {
                            if (msg.text.isNotBlank()) add(buildJsonObject { put("text", msg.text) })
                            if (includeImages) {
                                msg.imageData.forEach { img ->
                                    add(buildJsonObject {
                                        put("inlineData", buildJsonObject {
                                            put("mimeType", img.mime)
                                            put("data", img.base64)
                                        })
                                    })
                                }
                            }
                        })
                    })
                    Role.ASSISTANT -> add(buildJsonObject {
                        put("role", "model")
                        put("parts", buildJsonArray {
                            if (msg.text.isNotBlank()) add(buildJsonObject { put("text", msg.text) })
                            msg.toolCalls.forEach { tc ->
                                val argsObj = runCatching { json.parseToJsonElement(tc.argumentsJson).jsonObject }
                                    .getOrDefault(buildJsonObject {})
                                add(buildJsonObject {
                                    put("functionCall", buildJsonObject {
                                        put("name", tc.name)
                                        put("args", argsObj)
                                    })
                                })
                            }
                        })
                    })
                    Role.TOOL -> add(buildJsonObject {
                        put("role", "user")
                        put("parts", buildJsonArray {
                            add(buildJsonObject {
                                put("functionResponse", buildJsonObject {
                                    put("name", msg.toolName ?: "tool")
                                    put("response", buildJsonObject {
                                        put("result", msg.text.take(12_000))
                                    })
                                })
                            })
                            if (includeImages) {
                                msg.imageData.forEach { img ->
                                    add(buildJsonObject {
                                        put("inlineData", buildJsonObject {
                                            put("mimeType", img.mime)
                                            put("data", img.base64)
                                        })
                                    })
                                }
                            }
                        })
                    })
                    else -> Unit
                }
            }
        }

        val body = buildJsonObject {
            if (systemPrompt.isNotBlank()) {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", systemPrompt) }) })
                })
            }
            put("contents", contents)
            if (tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    add(buildJsonObject {
                        put("functionDeclarations", buildJsonArray {
                            tools.forEach { t ->
                                add(buildJsonObject {
                                    put("name", t.name)
                                    put("description", t.description)
                                    put("parameters", t.parametersJson)
                                })
                            }
                        })
                    })
                })
            }
        }

        val base = config.baseUrl.trimEnd('/')
        val url = "$base/models/${config.model}:streamGenerateContent?alt=sse&key=$apiKey"
        val request = ByokClient.buildJsonRequest(url, body, emptyMap())

        try {
            ByokClient.sseFlow(request).collect { payload ->
                val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return@collect
                val candidates = root["candidates"]?.jsonArray ?: return@collect
                val first = candidates.firstOrNull()?.jsonObject ?: return@collect
                val parts = first["content"]?.jsonObject?.get("parts")?.jsonArray ?: return@collect
                for (p in parts) {
                    val obj = p.jsonObject
                    val thought = obj["thought"]?.jsonPrimitive?.content == "true"
                    val text = obj["text"]?.jsonPrimitive?.content
                    if (!text.isNullOrEmpty()) {
                        if (thought) emit(StreamEvent.ThinkingDelta(text))
                        else emit(StreamEvent.TextDelta(text))
                    }
                    val fc = obj["functionCall"]?.jsonObject
                    if (fc != null) {
                        val name = fc["name"]?.jsonPrimitive?.content ?: continue
                        val args = fc["args"]?.toString() ?: "{}"
                        emit(StreamEvent.ToolCallReady(ToolCallData(UUID.randomUUID().toString(), name, args)))
                    }
                }
                val outTokens = root["usageMetadata"]?.jsonObject?.get("candidatesTokenCount")?.jsonPrimitive?.content?.toIntOrNull()
                if (outTokens != null) emit(StreamEvent.Usage(outTokens))
            }
            emit(StreamEvent.Done)
        } catch (e: Exception) {
            emit(StreamEvent.Failure(e.message ?: "Gemini request failed"))
        }
    }
}

private class OpenAiCompatByokProvider(
    private val client: OkHttpClient,
    private val json: Json,
) : LlmProvider {
    override fun streamChat(
        config: ProviderConfig,
        apiKey: String,
        systemPrompt: String,
        messages: List<ChatMessage>,
        tools: List<ToolSchema>,
        includeImages: Boolean,
    ): Flow<StreamEvent> = flow {
        val msgArray = buildJsonArray {
            if (systemPrompt.isNotBlank()) {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                })
            }
            messages.filter { it.role != Role.SYSTEM }.forEach { msg ->
                when (msg.role) {
                    Role.USER -> add(buildJsonObject {
                        put("role", "user")
                        if (includeImages && msg.imageData.isNotEmpty()) {
                            put("content", buildJsonArray {
                                if (msg.text.isNotBlank()) add(buildJsonObject {
                                    put("type", "text")
                                    put("text", msg.text)
                                })
                                msg.imageData.forEach { img ->
                                    add(buildJsonObject {
                                        put("type", "image_url")
                                        put("image_url", buildJsonObject {
                                            put("url", "data:${img.mime};base64,${img.base64}")
                                        })
                                    })
                                }
                            })
                        } else {
                            put("content", msg.text)
                        }
                    })
                    Role.ASSISTANT -> add(buildJsonObject {
                        put("role", "assistant")
                        put("content", msg.text)
                        if (msg.toolCalls.isNotEmpty()) {
                            put("tool_calls", buildJsonArray {
                                msg.toolCalls.forEach { tc ->
                                    add(buildJsonObject {
                                        put("id", tc.id)
                                        put("type", "function")
                                        put("function", buildJsonObject {
                                            put("name", tc.name)
                                            put("arguments", tc.argumentsJson)
                                        })
                                    })
                                }
                            })
                        }
                    })
                    Role.TOOL -> {
                        add(buildJsonObject {
                            put("role", "tool")
                            put("tool_call_id", msg.toolCallId ?: "")
                            put("content", msg.text.take(12_000))
                        })
                        if (includeImages && msg.imageData.isNotEmpty()) {
                            add(buildJsonObject {
                                put("role", "user")
                                put("content", buildJsonArray {
                                    add(buildJsonObject {
                                        put("type", "text")
                                        put("text", "Captured preview frame(s) from ${msg.toolName ?: "preview"}:")
                                    })
                                    msg.imageData.forEach { img ->
                                        add(buildJsonObject {
                                            put("type", "image_url")
                                            put("image_url", buildJsonObject {
                                                put("url", "data:${img.mime};base64,${img.base64}")
                                            })
                                        })
                                    }
                                })
                            })
                        }
                    }
                    else -> Unit
                }
            }
        }

        val body = buildJsonObject {
            put("model", config.model)
            put("stream", true)
            put("messages", msgArray)
            if (tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    tools.forEach { t ->
                        add(buildJsonObject {
                            put("type", "function")
                            put("function", buildJsonObject {
                                put("name", t.name)
                                put("description", t.description)
                                put("parameters", t.parametersJson)
                            })
                        })
                    }
                })
            }
        }

        val headers = buildMap {
            if (apiKey.isNotBlank()) put("Authorization", "Bearer $apiKey")
            if (config.type == ProviderType.OPENROUTER) put("X-Title", "Mpifor")
        }
        val url = "${config.baseUrl.trimEnd('/')}/chat/completions"
        val request = ByokClient.buildJsonRequest(url, body, headers)

        val tcBuilders = linkedMapOf<Int, Triple<String, String, StringBuilder>>()
        try {
            ByokClient.sseFlow(request).collect { payload ->
                val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return@collect
                val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@collect
                val delta = choice["delta"]?.jsonObject ?: return@collect
                delta["reasoning_content"]?.jsonPrimitive?.content?.takeIf { it.isNotEmpty() }?.let {
                    emit(StreamEvent.ThinkingDelta(it))
                }
                delta["content"]?.jsonPrimitive?.content?.takeIf { it.isNotEmpty() }?.let {
                    emit(StreamEvent.TextDelta(it))
                }
                delta["tool_calls"]?.jsonArray?.forEach { elem ->
                    val tc = elem.jsonObject
                    val idx = tc["index"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                    val id = tc["id"]?.jsonPrimitive?.content
                    val fn = tc["function"]?.jsonObject
                    val name = fn?.get("name")?.jsonPrimitive?.content
                    val argChunk = fn?.get("arguments")?.jsonPrimitive?.content.orEmpty()
                    val existing = tcBuilders[idx]
                    if (existing == null) {
                        tcBuilders[idx] = Triple(id ?: UUID.randomUUID().toString(), name.orEmpty(), StringBuilder(argChunk))
                    } else {
                        val mergedId = id ?: existing.first
                        val mergedName = if (!name.isNullOrEmpty()) name else existing.second
                        existing.third.append(argChunk)
                        tcBuilders[idx] = Triple(mergedId, mergedName, existing.third)
                    }
                }
            }
            tcBuilders.values.forEach { (id, name, args) ->
                if (name.isNotBlank()) {
                    emit(StreamEvent.ToolCallReady(ToolCallData(id, name, args.toString().ifBlank { "{}" })))
                }
            }
            emit(StreamEvent.Done)
        } catch (e: Exception) {
            emit(StreamEvent.Failure(e.message ?: "Provider request failed"))
        }
    }
}

private class AnthropicByokProvider(
    private val client: OkHttpClient,
    private val json: Json,
) : LlmProvider {
    override fun streamChat(
        config: ProviderConfig,
        apiKey: String,
        systemPrompt: String,
        messages: List<ChatMessage>,
        tools: List<ToolSchema>,
        includeImages: Boolean,
    ): Flow<StreamEvent> = flow {
        val msgArray = buildJsonArray {
            messages.filter { it.role != Role.SYSTEM }.forEach { msg ->
                when (msg.role) {
                    Role.USER -> add(buildJsonObject {
                        put("role", "user")
                        if (includeImages && msg.imageData.isNotEmpty()) {
                            put("content", buildJsonArray {
                                if (msg.text.isNotBlank()) add(buildJsonObject {
                                    put("type", "text")
                                    put("text", msg.text)
                                })
                                msg.imageData.forEach { img ->
                                    add(buildJsonObject {
                                        put("type", "image")
                                        put("source", buildJsonObject {
                                            put("type", "base64")
                                            put("media_type", img.mime)
                                            put("data", img.base64)
                                        })
                                    })
                                }
                            })
                        } else {
                            put("content", msg.text)
                        }
                    })
                    Role.ASSISTANT -> add(buildJsonObject {
                        put("role", "assistant")
                        put("content", buildJsonArray {
                            if (msg.text.isNotBlank()) add(buildJsonObject {
                                put("type", "text")
                                put("text", msg.text)
                            })
                            msg.toolCalls.forEach { tc ->
                                val input = runCatching { json.parseToJsonElement(tc.argumentsJson).jsonObject }
                                    .getOrDefault(buildJsonObject {})
                                add(buildJsonObject {
                                    put("type", "tool_use")
                                    put("id", tc.id)
                                    put("name", tc.name)
                                    put("input", input)
                                })
                            }
                        })
                    })
                    Role.TOOL -> add(buildJsonObject {
                        put("role", "user")
                        put("content", buildJsonArray {
                            add(buildJsonObject {
                                put("type", "tool_result")
                                put("tool_use_id", msg.toolCallId ?: "")
                                if (includeImages && msg.imageData.isNotEmpty()) {
                                    put("content", buildJsonArray {
                                        add(buildJsonObject {
                                            put("type", "text")
                                            put("text", msg.text.take(12_000))
                                        })
                                        msg.imageData.forEach { img ->
                                            add(buildJsonObject {
                                                put("type", "image")
                                                put("source", buildJsonObject {
                                                    put("type", "base64")
                                                    put("media_type", img.mime)
                                                    put("data", img.base64)
                                                })
                                            })
                                        }
                                    })
                                } else {
                                    put("content", msg.text.take(12_000))
                                }
                            })
                        })
                    })
                    else -> Unit
                }
            }
        }

        val body = buildJsonObject {
            put("model", config.model)
            put("max_tokens", 4096)
            put("stream", true)
            if (systemPrompt.isNotBlank()) put("system", systemPrompt)
            put("messages", msgArray)
            if (tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    tools.forEach { t ->
                        add(buildJsonObject {
                            put("name", t.name)
                            put("description", t.description)
                            put("input_schema", t.parametersJson)
                        })
                    }
                })
            }
        }

        val headers = mapOf(
            "x-api-key" to apiKey,
            "anthropic-version" to "2023-06-01",
        )
        val url = "${config.baseUrl.trimEnd('/')}/v1/messages"
        val request = ByokClient.buildJsonRequest(url, body, headers)

        var activeToolId: String? = null
        var activeToolName: String? = null
        val activeToolArgs = StringBuilder()

        try {
            ByokClient.sseFlow(request).collect { payload ->
                val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return@collect
                when (root["type"]?.jsonPrimitive?.content) {
                    "content_block_start" -> {
                        val cb = root["content_block"]?.jsonObject ?: return@collect
                        if (cb["type"]?.jsonPrimitive?.content == "tool_use") {
                            activeToolId = cb["id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString()
                            activeToolName = cb["name"]?.jsonPrimitive?.content
                            activeToolArgs.clear()
                        }
                    }
                    "content_block_delta" -> {
                        val delta = root["delta"]?.jsonObject ?: return@collect
                        when (delta["type"]?.jsonPrimitive?.content) {
                            "text_delta" -> delta["text"]?.jsonPrimitive?.content?.let { emit(StreamEvent.TextDelta(it)) }
                            "thinking_delta" -> delta["thinking"]?.jsonPrimitive?.content?.let { emit(StreamEvent.ThinkingDelta(it)) }
                            "input_json_delta" -> delta["partial_json"]?.jsonPrimitive?.content?.let { activeToolArgs.append(it) }
                        }
                    }
                    "content_block_stop" -> {
                        val name = activeToolName
                        if (!name.isNullOrBlank()) {
                            emit(StreamEvent.ToolCallReady(ToolCallData(activeToolId ?: UUID.randomUUID().toString(), name, activeToolArgs.toString().ifBlank { "{}" })))
                        }
                        activeToolId = null
                        activeToolName = null
                        activeToolArgs.clear()
                    }
                }
            }
            emit(StreamEvent.Done)
        } catch (e: Exception) {
            emit(StreamEvent.Failure(e.message ?: "Anthropic request failed"))
        }
    }
}

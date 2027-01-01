package com.bekode.app.agent

import com.bekode.app.core.AppLanguage
import com.bekode.app.core.ChatMessage
import com.bekode.app.core.Role
import com.bekode.app.core.ToolCallData
import com.bekode.app.core.VideoProject
import com.bekode.app.data.AppSettings
import com.bekode.app.data.db.HarnessDao
import com.bekode.app.data.db.MessageEntity
import com.bekode.app.data.storage.KeyStoreManager
import com.bekode.app.llm.ByokClient
import com.bekode.app.llm.ProviderConfig
import com.bekode.app.llm.ProviderType
import com.bekode.app.llm.StreamEvent
import com.bekode.app.skills.SkillStore
import com.bekode.app.tools.VideoToolCallbacks
import com.bekode.app.tools.VideoToolRegistry
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID

data class AgentLiveState(
    val isRunning: Boolean = false,
    val statusText: String = "",
    val streamingText: String = "",
    val streamingThinking: String = "",
    val activeToolName: String? = null,
    val isInspectingPreview: Boolean = false,
    val awaitingApproval: Boolean = false,
)

class VideoAgentEngine(
    private val dao: HarnessDao,
    private val keyStore: KeyStoreManager,
    private val skillStore: SkillStore,
    private val toolRegistry: VideoToolRegistry,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun buildSystemPrompt(
        project: VideoProject,
        activeSkillTags: Set<String>,
        settings: AppSettings,
        activeGoal: String?,
    ): String {
        val langName = when (settings.language) {
            AppLanguage.RU -> "Russian (Русский)"
            AppLanguage.EN -> "English"
            AppLanguage.SYSTEM -> if (Locale.getDefault().language == "ru") "Russian (Русский)" else "English"
        }
        val skillsText = skillStore.getSkillsByTag(activeSkillTags).joinToString("\n\n") {
            "## Skill @${it.name}\n${it.body.take(2500)}"
        }
        val webRule = if (settings.allowWebMedia) {
            "Web media tools (search_web_media, download_media_asset) are ENABLED."
        } else {
            "Web media tools are DISABLED (local files only). Never attempt to download remote assets."
        }
        return buildString {
            appendLine("You are Mpifor, a concise, expert AI mobile video editing & motion-graphics agent.")
            appendLine("ALWAYS reply in $langName.")
            appendLine("Active project: \"${project.name}\" (${project.width}x${project.height}, ${project.fps}fps, ${project.durationSec}s).")
            appendLine("Active composition HTML: ${project.compositionPath}")
            appendLine("Strict 4 GB RAM budget: keep assets lightweight, never create infinite loops, always keep window.__timelines[id] paused and driven by seek(t).")
            appendLine(webRule)
            if (!activeGoal.isNullOrBlank()) appendLine("Active /goal: $activeGoal")
            appendLine("After editing compositions/index.html, call lint_composition and preview_reload, then call inspect_preview (multi-frame start/mid/end + lint) or capture_frame(time_sec) to visually verify your work.")
            appendLine("If vision_attached is false during preview inspection, NEVER guess what the frame looks like—ask the user to enable Vision Frame Permission in Settings.")
            appendLine("Cloud rendering: you have access to get_cloud_render_status and request_cloud_render (targets: github_actions, google_colab, export_zip, remote_producer). request_cloud_render ALWAYS asks the user for explicit approval before executing. Never claim a cloud render started if approved is false.")
            if (skillsText.isNotBlank()) {
                appendLine()
                appendLine(skillsText)
            }
        }
    }

    suspend fun runTurn(
        project: VideoProject,
        sessionId: String,
        userText: String,
        activeSkillTags: Set<String>,
        settings: AppSettings,
        activeGoal: String?,
        callbacks: VideoToolCallbacks,
        onState: (AgentLiveState) -> Unit,
    ): String? {
        val turnId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        dao.insertMessage(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                role = Role.USER.name,
                text = userText,
                toolCallsJson = "[]",
                toolCallId = null,
                toolName = null,
                isError = false,
                turnId = turnId,
                createdAt = now,
            )
        )

        if (settings.activeProviderId.isBlank() || settings.activeModelId.isBlank()) {
            return "MODEL_NOT_CONFIGURED"
        }
        val primaryType = ProviderType.entries.firstOrNull { it.id == settings.activeProviderId }
            ?: return "MODEL_NOT_CONFIGURED"
        val primaryConfig = ProviderConfig(
            primaryType.id,
            primaryType,
            settings.activeModelId,
            settings.activeBaseUrl.ifBlank { primaryType.defaultBaseUrl },
        )
        val primaryKey = keyStore.getApiKey(primaryType.id)
        val isLocal = primaryConfig.baseUrl.contains("127.0.0.1") || primaryConfig.baseUrl.contains("localhost")
        if (primaryKey.isBlank() && !isLocal) {
            return "API_KEY_MISSING"
        }

        val fallbackPair = if (settings.modelFallback) {
            val fbType = ProviderType.entries.firstOrNull { it.id == settings.fallbackProviderId && it.id != primaryType.id }
            val fbKey = fbType?.let { keyStore.getApiKey(it.id) }.orEmpty()
            if (fbType != null && fbKey.isNotBlank()) {
                ProviderConfig(fbType.id, fbType, fbType.defaultModel, fbType.defaultBaseUrl) to fbKey
            } else null
        } else null

        val systemPrompt = buildSystemPrompt(project, activeSkillTags, settings, activeGoal)
        val schemas = toolRegistry.schemas()

        val history = dao.messages(sessionId).map { it.toDomain() }.toMutableList()

        for (step in 0 until 6) {
            onState(AgentLiveState(isRunning = true, statusText = "Thinking…"))
            val textBuf = StringBuilder()
            val thinkBuf = StringBuilder()
            val toolCalls = mutableListOf<ToolCallData>()
            var outTokens = 0
            var failMsg: String? = null
            val thinkStart = System.currentTimeMillis()

            ByokClient.streamWithFallback(
                primary = primaryConfig,
                primaryKey = primaryKey,
                fallback = fallbackPair,
                systemPrompt = systemPrompt,
                messages = history,
                tools = schemas,
                includeImages = settings.visionFramePermission,
            ).collect { ev ->
                when (ev) {
                    is StreamEvent.TextDelta -> {
                        textBuf.append(ev.text)
                        onState(AgentLiveState(true, "Generating…", textBuf.toString(), thinkBuf.toString()))
                    }
                    is StreamEvent.ThinkingDelta -> {
                        thinkBuf.append(ev.text)
                        onState(AgentLiveState(true, "Thinking…", textBuf.toString(), thinkBuf.toString()))
                    }
                    is StreamEvent.ToolCallReady -> toolCalls.add(ev.call)
                    is StreamEvent.Usage -> outTokens = ev.outputTokens
                    is StreamEvent.ProviderFallback -> onState(AgentLiveState(true, "Fallback → ${ev.toId}", textBuf.toString(), thinkBuf.toString()))
                    is StreamEvent.Failure -> failMsg = ev.message
                    StreamEvent.Done -> Unit
                }
            }

            if (failMsg != null) {
                dao.insertMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        role = Role.ASSISTANT.name,
                        text = failMsg!!,
                        toolCallsJson = "[]",
                        toolCallId = null,
                        toolName = null,
                        isError = true,
                        turnId = turnId,
                        createdAt = System.currentTimeMillis(),
                    )
                )
                onState(AgentLiveState(isRunning = false))
                return failMsg
            }

            val assistantMsg = ChatMessage(
                role = Role.ASSISTANT,
                text = textBuf.toString(),
                toolCalls = toolCalls,
                thinking = thinkBuf.toString(),
                thinkingMs = System.currentTimeMillis() - thinkStart,
                outputTokens = outTokens,
                turnId = turnId,
            )
            history.add(assistantMsg)
            dao.insertMessage(
                MessageEntity(
                    id = UUID.randomUUID().toString(),
                    sessionId = sessionId,
                    role = Role.ASSISTANT.name,
                    text = assistantMsg.text,
                    toolCallsJson = json.encodeToString(toolCalls),
                    toolCallId = null,
                    toolName = null,
                    isError = false,
                    thinking = assistantMsg.thinking,
                    thinkingMs = assistantMsg.thinkingMs,
                    outputTokens = outTokens,
                    turnId = turnId,
                    createdAt = System.currentTimeMillis(),
                )
            )

            if (toolCalls.isEmpty()) break

            for (tc in toolCalls) {
                onState(
                    AgentLiveState(
                        isRunning = true,
                        statusText = "${tc.name}…",
                        activeToolName = tc.name,
                        isInspectingPreview = tc.name == "inspect_preview" || tc.name == "capture_frame",
                        awaitingApproval = tc.name == "request_cloud_render",
                    )
                )
                val res = toolRegistry.execute(tc.name, tc.argumentsJson, project.id, sessionId, turnId, settings, callbacks)
                val toolMsg = ChatMessage(
                    role = Role.TOOL,
                    text = res.outputJson,
                    toolCallId = tc.id,
                    toolName = tc.name,
                    isError = res.isError,
                    imageData = res.attachedImages,
                    turnId = turnId,
                )
                history.add(toolMsg)
                dao.insertMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        role = Role.TOOL.name,
                        text = res.outputJson,
                        toolCallsJson = json.encodeToString(res.codeChanges),
                        toolCallId = tc.id,
                        toolName = tc.name,
                        isError = res.isError,
                        imagesJson = json.encodeToString(res.previewThumbnailPaths),
                        turnId = turnId,
                        createdAt = System.currentTimeMillis(),
                    )
                )
            }
        }

        onState(AgentLiveState(isRunning = false))
        return null
    }

    private fun MessageEntity.toDomain(): ChatMessage {
        val parsedRole = Role.entries.firstOrNull { it.name == role } ?: Role.USER
        val calls = if (parsedRole == Role.ASSISTANT) {
            runCatching { json.decodeFromString<List<ToolCallData>>(toolCallsJson) }.getOrDefault(emptyList())
        } else emptyList()
        return ChatMessage(
            role = parsedRole,
            text = text,
            toolCalls = calls,
            toolCallId = toolCallId,
            toolName = toolName,
            isError = isError,
            thinking = thinking,
            thinkingMs = thinkingMs,
            outputTokens = outputTokens,
            turnId = turnId,
            id = id,
            createdAt = createdAt,
        )
    }
}

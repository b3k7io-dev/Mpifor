package com.bekode.app.core

import kotlinx.serialization.Serializable

enum class Role { SYSTEM, USER, ASSISTANT, TOOL }

@Serializable
data class ToolCallData(
    val id: String,
    val name: String,
    val argumentsJson: String,
    val codeChanges: List<ToolCodeChange> = emptyList(),
)

@Serializable
data class ToolCodeChange(
    val path: String,
    val added: Int,
    val removed: Int,
)

@Serializable
data class ImageRef(
    val name: String,
    val mime: String,
    val localPath: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val bytes: Long? = null,
)

data class ImageData(
    val mime: String,
    val base64: String,
)

data class ChatMessage(
    val role: Role,
    val text: String = "",
    val toolCalls: List<ToolCallData> = emptyList(),
    val toolCallId: String? = null,
    val toolName: String? = null,
    val isError: Boolean = false,
    val thinking: String = "",
    val thinkingMs: Long = 0,
    val outputTokens: Int = 0,
    val images: List<ImageRef> = emptyList(),
    val imageData: List<ImageData> = emptyList(),
    val turnId: String? = null,
    val id: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

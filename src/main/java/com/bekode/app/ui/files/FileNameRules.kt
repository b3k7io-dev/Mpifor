package com.bekode.app.ui.files

/** Shared validation and smart-selection rules for renaming and creating files/folders. */
object FileNameRules {

    enum class Error {
        EMPTY,
        INVALID_CHARS,
        RESERVED,
        DUPLICATE,
    }

    data class Result(
        val trimmed: String,
        val error: Error?,
        val errorMessage: String? = null,
        val extensionChanged: Boolean = false,
        val oldExtension: String = "",
        val newExtension: String = "",
    ) {
        val isValid: Boolean get() = error == null
    }

    fun extensionOf(name: String): String {
        val lastDot = name.lastIndexOf('.')
        // Leading dot only (".env", ".gitignore") is a dotfile, not an extension.
        if (lastDot <= 0 || lastDot == name.length - 1) return ""
        return name.substring(lastDot + 1).lowercase()
    }

    /**
     * Selection end index when opening the rename dialog:
     * - Files with an extension select only the stem before the last dot.
     * - Folders and dotfiles without an extension select the full name.
     */
    fun selectionEndForRename(name: String, isDirectory: Boolean): Int {
        if (isDirectory) return name.length
        val lastDot = name.lastIndexOf('.')
        return if (lastDot > 0) lastDot else name.length
    }

    fun validate(
        raw: String,
        takenNames: Set<String>,
        currentName: String? = null,
        isDirectory: Boolean = false,
    ): Result {
        val trimmed = raw.trim()
        val oldExt = if (currentName != null && !isDirectory) extensionOf(currentName) else ""
        val newExt = if (!isDirectory) extensionOf(trimmed) else ""
        val extChanged = currentName != null && !isDirectory && trimmed.isNotEmpty() && oldExt != newExt

        return when {
            trimmed.isEmpty() -> Result(
                trimmed = trimmed,
                error = Error.EMPTY,
                errorMessage = "Введите имя",
            )
            trimmed == "." || trimmed == ".." -> Result(
                trimmed = trimmed,
                error = Error.RESERVED,
                errorMessage = "Имена «.» и «..» зарезервированы системой",
            )
            trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains('\u0000') -> Result(
                trimmed = trimmed,
                error = Error.INVALID_CHARS,
                errorMessage = "Имя не может содержать символы / \\ или NUL",
            )
            trimmed != currentName && takenNames.any { it == trimmed } -> Result(
                trimmed = trimmed,
                error = Error.DUPLICATE,
                errorMessage = "Элемент с именем «$trimmed» уже существует",
            )
            else -> Result(
                trimmed = trimmed,
                error = null,
                extensionChanged = extChanged,
                oldExtension = oldExt,
                newExtension = newExt,
            )
        }
    }
}

package com.offcalls.ui.screens.settings

/** URL validation for the号码簿 source (PRD §5.1.1). Pure → unit-tested. */
object SettingsValidation {

    private const val MAX_URL_LEN = 2000

    /** Returns an error message for display, or null when [url] is acceptable (incl. blank = unconfigured). */
    fun validateUrl(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (!trimmed.startsWith("https://")) return "URL 必须以 https:// 开头"
        if (trimmed.length > MAX_URL_LEN) return "URL 过长"
        return null
    }

    /** Normalize for storage/use: trim whitespace (PRD §5.1.1 空格剔除). */
    fun normalize(url: String): String = url.trim()
}

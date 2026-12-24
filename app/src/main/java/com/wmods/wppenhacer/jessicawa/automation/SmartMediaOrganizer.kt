package com.wmods.wppenhacer.jessicawa.automation

/**
 * Organizes downloaded Status and View Once media into sanitized per-contact subfolders:
 * `<DownloadDir>/JessicaWA/<SanitizedContactName>/`.
 */
object SmartMediaOrganizer {

    const val PREF_SMART_MEDIA_ORGANIZER = "jessicawa_smart_media_organizer"
    private const val MAX_FOLDER_NAME_LEN = 48
    private const val FALLBACK_CONTACT = "Unknown"

    private val ILLEGAL_CHARS_REGEX = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun sanitizeContactFolder(rawName: String?): String {
        if (rawName.isNullOrBlank()) return FALLBACK_CONTACT
        val cleaned = rawName
            .replace("..", "_")
            .replace(ILLEGAL_CHARS_REGEX, "_")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim(' ', '.', '_')
            .take(MAX_FOLDER_NAME_LEN)
            .trim(' ', '.', '_')
        return cleaned.ifBlank { FALLBACK_CONTACT }
    }

    fun resolveSubfolder(
        contactName: String?,
        defaultFolder: String,
        enabled: Boolean
    ): String {
        if (!enabled) return defaultFolder
        val sanitized = sanitizeContactFolder(contactName)
        return "JessicaWA/$sanitized"
    }
}

package com.fitmap.bridge

import android.content.Context

data class ParsedNav(
    val action: String,
    val distance: String,
    val instruction: String,
    val title: String,
    val body: String
)

object MapParser {

    const val KEY_TOTAL_SLOTS = "cfg_total_slots"
    const val KEY_LEFT_STEM = "cfg_left_stem"
    const val KEY_RIGHT_STEM = "cfg_right_stem"
    const val KEY_DIST_OFFSET = "cfg_dist_offset"

    @Volatile var totalSlots: Int = 24
    @Volatile var leftStemSpaces: Int = 6
    @Volatile var rightStemSpaces: Int = 0
    @Volatile var distOffset: Int = 0

    private val distanceRegex = Regex("""(\d+(?:[.,]\d+)?\s*(?:km|m|ft|mi))""", RegexOption.IGNORE_CASE)

    fun loadConfig(context: Context) {
        val prefs = context.getSharedPreferences(MapsListenerService.PREFS_NAME, Context.MODE_PRIVATE)
        totalSlots = prefs.getInt(KEY_TOTAL_SLOTS, 24)
        leftStemSpaces = prefs.getInt(KEY_LEFT_STEM, 6)
        rightStemSpaces = prefs.getInt(KEY_RIGHT_STEM, 0)
        distOffset = prefs.getInt(KEY_DIST_OFFSET, 0)
    }

    fun saveConfig(context: Context) {
        context.getSharedPreferences(MapsListenerService.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_TOTAL_SLOTS, totalSlots)
            .putInt(KEY_LEFT_STEM, leftStemSpaces)
            .putInt(KEY_RIGHT_STEM, rightStemSpaces)
            .putInt(KEY_DIST_OFFSET, distOffset)
            .apply()
    }

    private fun padCenter(text: String, visualWidth: Int = text.length, extraOffset: Int = 0): String {
        val spaces = (((totalSlots - visualWidth) / 2) + extraOffset).coerceAtLeast(0)
        return "\u00A0".repeat(spaces) + text
    }

    fun parse(rawTitle: String, rawText: String, singleLineMode: Boolean): ParsedNav {
        val combined = "$rawTitle $rawText".trim()
        val lower = combined.lowercase()

        val distance = distanceRegex.find(combined)?.value?.replace(" ", "") ?: ""
        val rawBody = rawText
            .replace(distanceRegex, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifEmpty { rawTitle.trim() }

        val action = detectAction(lower)

        val street = rawBody
            .replace(
                Regex(
                    """(?i)^(rẽ phải vào|rẽ trái vào|đi thẳng về hướng|đi thẳng vào|đi thẳng theo|về hướng|tiếp tục đi thẳng|tiếp tục|chếch phải vào|chếch trái vào|chếch sang phải|chếch sang trái|quay đầu tại|quay đầu|turn right onto|turn left onto|head toward|continue onto|keep right onto|keep left onto)\s*"""
                ),
                ""
            )
            .replace(Regex("""^[•\-–:,.\s]+"""), "")
            .trim()
            .take(45)

        if (singleLineMode) {
            val arrow = when (action) {
                "LEFT" -> "←"
                "RIGHT" -> "→"
                "SLIGHT_LEFT" -> "↖"
                "SLIGHT_RIGHT" -> "↗"
                "UTURN" -> "←↑"
                "ROUNDABOUT" -> "↗→"
                "ARRIVE" -> "★"
                else -> "↑"
            }
            val header = if (distance.isNotEmpty()) "$arrow $distance" else "$arrow ${actionText(action)}"
            val bodyText = if (street.isNotEmpty() && !street.equals(actionText(action), ignoreCase = true)) {
                street
            } else {
                actionText(action)
            }
            return ParsedNav(action, distance, rawBody, header, bodyText)
        }

        val leftPad = ((totalSlots - 4) / 2).coerceAtLeast(0)
        val rightPad = ((totalSlots - 4) / 2).coerceAtLeast(0)

        val diagram = when (action) {
            "RIGHT" -> listOf(
                "\u00A0".repeat(rightPad) + "┏━→",
                "\u00A0".repeat((rightPad + rightStemSpaces).coerceAtLeast(0)) + "┃"
            ).joinToString("\n")
            "LEFT" -> listOf(
                "\u00A0".repeat(leftPad) + "←━┓",
                "\u00A0".repeat((leftPad + leftStemSpaces).coerceAtLeast(0)) + "┃"
            ).joinToString("\n")
            "SLIGHT_RIGHT" -> padCenter("↗", 2)
            "SLIGHT_LEFT" -> padCenter("↖", 2)
            "UTURN" -> listOf(
                padCenter("┏━┓", 4),
                padCenter("┃ ┃", 4)
            ).joinToString("\n")
            "ROUNDABOUT" -> listOf(
                padCenter("┌─┐", 4),
                padCenter("│O│→", 5),
                padCenter("└─┘", 4)
            ).joinToString("\n")
            "ARRIVE" -> padCenter("[X] ĐÍCH", 8)
            else -> padCenter("↑", 2)
        }

        val lines = mutableListOf<String>()
        lines.add(diagram)

        if (distance.isNotEmpty()) {
            lines.add(padCenter(distance, distance.length, distOffset))
        }

        if (street.isNotEmpty() && !street.equals(actionText(action), ignoreCase = true)) {
            lines.add(street)
        }

        val title = actionText(action)
        val body = lines.joinToString("\n")
        return ParsedNav(action, distance, rawBody, title, body)
    }

    private fun detectAction(lower: String): String {
        return when {
            lower.contains("quay đầu") || lower.contains("u-turn") -> "UTURN"
            lower.contains("vòng xuyến") || lower.contains("bùng binh") || lower.contains("roundabout") -> "ROUNDABOUT"
            lower.contains("chếch trái") || lower.contains("slight left") || lower.contains("keep left") -> "SLIGHT_LEFT"
            lower.contains("chếch phải") || lower.contains("slight right") || lower.contains("keep right") -> "SLIGHT_RIGHT"
            lower.contains("rẽ trái") || lower.contains("turn left") || lower.contains("trái") -> "LEFT"
            lower.contains("rẽ phải") || lower.contains("turn right") || lower.contains("phải") -> "RIGHT"
            lower.contains("đến nơi") || lower.contains("đích") || lower.contains("arrive") || lower.contains("destination") -> "ARRIVE"
            else -> "STRAIGHT"
        }
    }

    private fun actionText(action: String): String {
        return when (action) {
            "LEFT" -> "Rẽ trái"
            "RIGHT" -> "Rẽ phải"
            "SLIGHT_LEFT" -> "Chếch trái"
            "SLIGHT_RIGHT" -> "Chếch phải"
            "UTURN" -> "Quay đầu"
            "ROUNDABOUT" -> "Vòng xuyến"
            "ARRIVE" -> "Đến nơi"
            else -> "Đi thẳng"
        }
    }
}

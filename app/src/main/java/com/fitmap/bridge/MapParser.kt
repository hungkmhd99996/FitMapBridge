package com.fitmap.bridge

data class ParsedNav(
    val action: String,
    val distance: String,
    val instruction: String,
    val title: String,
    val body: String
)

object MapParser {

    private val distanceRegex = Regex("""(\d+(?:[.,]\d+)?\s*(?:km|m|ft|mi))""", RegexOption.IGNORE_CASE)

    // Chỉnh số này để dịch sơ đồ sang phải (tăng số) hoặc sang trái (giảm số)
    private val p = "\u00A0".repeat(9)
    private val pSmall = "\u00A0".repeat(6)
    private val pTiny = "\u00A0".repeat(4)

    fun parse(rawTitle: String, rawText: String, singleLineMode: Boolean): ParsedNav {
        val combined = "$rawTitle $rawText".trim()
        val lower = combined.lowercase()

        val distance = distanceRegex.find(combined)?.value?.replace(" ", "") ?: ""
        val cleanInstruction = rawText
            .replace(distanceRegex, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifEmpty { rawTitle.trim() }

        val action = detectAction(lower)
        val street = cleanInstruction
            .replace(Regex("""(?i)^(rẽ phải vào|rẽ trái vào|đi thẳng vào|chếch phải vào|chếch trái vào|quay đầu tại|turn right onto|turn left onto)\s*"""), "")
            .trim()
            .ifEmpty { cleanInstruction }
            .take(50)

        if (singleLineMode) {
            val arrow = when (action) {
                "LEFT" -> "<=="
                "RIGHT" -> "==>"
                "SLIGHT_LEFT" -> "\\^"
                "SLIGHT_RIGHT" -> "^/"
                "UTURN" -> "U v"
                "ROUNDABOUT" -> "(O)>"
                "ARRIVE" -> "[X]"
                else -> "^^^"
            }
            val title = "$arrow ${if (distance.isNotEmpty()) distance else actionText(action)}"
            val body = street.ifEmpty { actionText(action) }
            return ParsedNav(action, distance, cleanInstruction, title, body)
        }

        val diagram = when (action) {
            "RIGHT" -> listOf(
                "${p}┃",
                "${p}┣━━>",
                "${p}┃"
            ).joinToString("\n")
            "LEFT" -> listOf(
                "${p}        ┃",
                "${pTiny}<━━┫",
                "${p}        ┃"
            ).joinToString("\n")
            "SLIGHT_RIGHT" -> listOf(
                "${p}     ^",
                "${p}   /",
                "${p}┃"
            ).joinToString("\n")
            "SLIGHT_LEFT" -> listOf(
                "${pSmall}^",
                "${pSmall} \\",
                "${p}┃"
            ).joinToString("\n")
            "UTURN" -> listOf(
                "${pSmall}┏━┓",
                "${pSmall}┃   v",
                "${pSmall}┃"
            ).joinToString("\n")
            "ROUNDABOUT" -> listOf(
                "${pSmall}┌─┐",
                "${pSmall}│O│>",
                "${pSmall}└─┘"
            ).joinToString("\n")
            "ARRIVE" -> listOf(
                "${pTiny}[X] DICH",
                "${p}┃"
            ).joinToString("\n")
            else -> listOf(
                "${p}^",
                "${p}┃",
                "${p}┃"
            ).joinToString("\n")
        }

        val title = if (distance.isNotEmpty()) "$distance - ${actionText(action)}" else actionText(action)
        val body = "$diagram\n$street"
        return ParsedNav(action, distance, cleanInstruction, title, body)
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

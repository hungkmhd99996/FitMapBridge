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

    // Hàm căn giữa tương đối theo chiều ngang màn hình Watch Fit SE (~24 ký tự thường)
    private fun padCenter(text: String, visualWidth: Int = text.length): String {
        val totalSlots = 24
        val spaces = ((totalSlots - visualWidth) / 2).coerceAtLeast(0)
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

        // Lọc bỏ các cụm từ dài dòng để hiện thẳng tên đường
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

        // Sơ đồ mũi tên đã căn giữa bằng khoảng trắng không ngắt dòng (\u00A0)
        val diagram = when (action) {
            "RIGHT" -> listOf(
                padCenter("┏━→", 4),
                padCenter("┃  ", 4)
            ).joinToString("\n")
            "LEFT" -> listOf(
                padCenter("←━┓", 4),
                padCenter("  ┃", 4)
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

        // Chỉ thêm dòng số mét khi thực sự có khoảng cách (không lặp lại chữ "Đi thẳng")
        if (distance.isNotEmpty()) {
            lines.add(padCenter(distance))
        }

        // Chỉ thêm tên đường nếu khác với tiêu đề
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

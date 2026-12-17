package com.creatorpost

/** Builds a caption and hashtags from a video file name, fully offline. */
object CaptionGenerator {

    private val EMOJI = mapOf(
        "beach" to "\uD83C\uDF0A", "sunset" to "\uD83C\uDF07", "sun" to "\u2600\uFE0F",
        "cat" to "\uD83D\uDE3A", "dog" to "\uD83D\uDC36", "food" to "\uD83C\uDF5C",
        "dance" to "\uD83D\uDC83", "music" to "\uD83C\uDFB5", "song" to "\uD83C\uDFB5",
        "city" to "\uD83C\uDFD9\uFE0F", "car" to "\uD83D\uDE97", "game" to "\uD83C\uDFAE",
        "love" to "\u2764\uFE0F", "funny" to "\uD83D\uDE02", "baby" to "\uD83D\uDC76",
        "travel" to "\u2708\uFE0F", "night" to "\uD83C\uDF19", "coffee" to "\u2615",
        "rain" to "\uD83C\uDF27\uFE0F", "sea" to "\uD83C\uDF0A", "sky" to "\uD83C\uDF24\uFE0F",
        "work" to "\uD83D\uDCBC", "gym" to "\uD83D\uDCAA", "art" to "\uD83C\uDFA8"
    )

    fun caption(videoName: String): String {
        val words = words(videoName)
        if (words.isEmpty()) return "New video \u2728"
        val title = words.joinToString(" ") { w ->
            w.replaceFirstChar { ch -> ch.uppercase() }
        }
        val emoji = words.firstNotNullOfOrNull { EMOJI[it] } ?: "\u2728"
        return "$title $emoji"
    }

    fun hashtags(videoName: String): String {
        val tags = LinkedHashSet<String>()
        for (w in words(videoName)) {
            val clean = w.filter { it.isLetterOrDigit() }
            if (clean.length > 2 && tags.size < 3) tags.add("#$clean")
        }
        tags.add("#fyp")
        tags.add("#foryou")
        return tags.joinToString(" ")
    }

    private fun words(name: String): List<String> =
        name.substringBeforeLast('.')
            .split('[', ']', '(', ')', '_', '-', '.', ' ')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && !it.all { ch -> ch.isDigit() } }
}

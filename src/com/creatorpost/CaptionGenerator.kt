package com.creatorpost

/**
 * Builds a caption and hashtags from what the app can read about a video:
 * its file name, embedded metadata (title/artist) and duration - offline.
 */
object CaptionGenerator {

    private val EMOJI = mapOf(
        "beach" to "\uD83C\uDF0A", "sunset" to "\uD83C\uDF07", "sun" to "\u2600\uFE0F",
        "cat" to "\uD83D\uDE3A", "dog" to "\uD83D\uDC36", "food" to "\uD83C\uDF5C",
        "dance" to "\uD83D\uDC83", "music" to "\uD83C\uDFB5", "song" to "\uD83C\uDFB5",
        "city" to "\uD83C\uDFD9\uFE0F", "car" to "\uD83D\uDE97", "game" to "\uD83C\uDFAE",
        "love" to "\u2764\uFE0F", "funny" to "\uD83D\uDE02", "baby" to "\uD83D\uDC76",
        "travel" to "\u2708\uFE0F", "night" to "\uD83C\uDF19", "coffee" to "\u2615",
        "rain" to "\uD83C\uDF27\uFE0F", "sea" to "\uD83C\uDF0A", "sky" to "\uD83C\uDF24\uFE0F",
        "work" to "\uD83D\uDCBC", "gym" to "\uD83D\uDCAA", "art" to "\uD83C\uDFA8",
        "live" to "\uD83D\uDD34", "vlog" to "\uD83D\uDCF9", "clip" to "\uD83C\uDFAC"
    )

    /** High-reach tag banks per niche, used instead of made-up tags. */
    private val CATEGORY_TAGS: List<Pair<List<String>, List<String>>> = listOf(
        listOf("dance", "choreo", "move") to
            listOf("#dance", "#dancechallenge", "#fyp"),
        listOf("food", "cook", "recipe", "eat", "meal", "coffee", "pizza") to
            listOf("#foodtok", "#recipe", "#fyp"),
        listOf("travel", "trip", "beach", "city", "sunset", "sea", "sky", "road", "sun") to
            listOf("#traveltok", "#wanderlust", "#fyp"),
        listOf("music", "song", "beat", "sing", "audio") to
            listOf("#musictok", "#newmusic", "#fyp"),
        listOf("cat", "dog", "pet", "puppy", "kitten") to
            listOf("#petsoftiktok", "#dogsoftiktok", "#fyp"),
        listOf("gym", "workout", "fit", "run", "sport") to
            listOf("#gymtok", "#fitnesstips", "#fyp"),
        listOf("funny", "comedy", "joke", "meme", "lol") to
            listOf("#funny", "#comedy", "#fyp"),
        listOf("art", "draw", "paint", "edit") to
            listOf("#arttok", "#artistsoftiktok", "#fyp"),
        listOf("vlog", "day", "life", "story", "clip") to
            listOf("#vlog", "#dayinmylife", "#fyp")
    )

    private val GENERIC_TAGS = listOf("#fyp", "#foryou")

    /** Specific content words mapped to their niche tags. */
    private val KEYWORD_TAGS = linkedMapOf(
        "makeup" to "#makeup", "beauty" to "#beautytok", "skincare" to "#skincare",
        "gaming" to "#gaming", "game" to "#gaming", "football" to "#football",
        "soccer" to "#football", "basketball" to "#basketball", "sport" to "#sports",
        "prank" to "#prank", "diy" to "#diy", "craft" to "#crafttok",
        "outfit" to "#fashion", "fashion" to "#fashion", "haul" to "#haul",
        "car" to "#cartok", "bike" to "#bikelife", "nature" to "#nature",
        "rain" to "#rain", "night" to "#nightvibes", "coffee" to "#coffeetok",
        "baby" to "#parenting", "love" to "#relationship", "story" to "#storytime",
        "work" to "#worklife", "school" to "#schoollife", "study" to "#studytok",
        "money" to "#moneytok", "tech" to "#techtok", "phone" to "#techtok",
        "recipe" to "#recipe", "grwm" to "#grwm", "unbox" to "#unboxing"
    )

    private val HOOKS = listOf(
        "%s",
        "POV: %s",
        "Wait for it\u2026 %s",
        "You had to be there: %s",
        "%s \uD83D\uDC40"
    )

    fun caption(videoName: String, extraText: String? = null, durationMs: Long = 0, seed: Int = 0): String {
        val words = words(listOfNotNull(videoName, extraText).joinToString(" "))
        val base = if (words.isEmpty()) {
            "New video"
        } else {
            words.joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
        }
        val emoji = words.firstNotNullOfOrNull { EMOJI[it] } ?: durationEmoji(durationMs)
        val hook = HOOKS[Math.floorMod(videoName.hashCode() + seed, HOOKS.size)]
        val text = if (hook == "%s") base else hook.format(base)
        return "$text $emoji"
    }

    fun title(videoName: String, extraText: String? = null): String {
        val words = words(listOfNotNull(videoName, extraText).joinToString(" "))
        if (words.isEmpty()) return "New video"
        return words.take(4).joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
    }

    fun hashtags(videoName: String, extraText: String? = null): String {
        val hay = listOfNotNull(videoName, extraText).joinToString(" ").lowercase()
        val tags = LinkedHashSet<String>()

        // 1. niche bank for the strongest category match
        for ((keys, bank) in CATEGORY_TAGS) {
            if (keys.any { hay.contains(it) }) {
                tags.addAll(bank)
                break
            }
        }
        // 2. specific tags for words that really appear in the content
        for ((word, tag) in KEYWORD_TAGS) {
            if (tags.size >= 4) break
            if (hay.contains(word)) tags.add(tag)
        }
        // 3. exactly one broad tag for distribution, at most 5 total
        tags.add(GENERIC_TAGS[0])
        return tags.take(5).joinToString(" ")
    }

    private fun durationEmoji(durationMs: Long): String = when {
        durationMs in 1..15_000 -> "\u26A1"
        durationMs < 60_000 -> "\u2728"
        durationMs >= 60_000 -> "\uD83C\uDFAC"
        else -> "\u2728"
    }

    private fun words(name: String): List<String> =
        name.substringBeforeLast('.')
            .split('[', ']', '(', ')', '_', '-', '.', ' ', ',', '|')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && !it.all { ch -> ch.isDigit() } }
}

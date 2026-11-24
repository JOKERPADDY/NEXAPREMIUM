package com.nexapremium.data.filter

import com.nexapremium.data.api.model.SubjectItemDto

object KenyanContentFilter {

    val KENYAN_SERIES_TITLES = listOf(
        "Mpakani",
        "Country Queen",
        "Subterranea",
        "Crime and Justice",
        "Mo-Faya",
        "County 49",
        "Untying Kantai",
        "Big Girl Small World",
        "Volume",
        "Kash Money",
        "Jiji"
    )

    val KENYAN_MOVIE_TITLES = listOf(
        "Married at Work",
        "Rafiki",
        "Blind Love",
        "Soko Sonko",
        "Endangered Species",
        "A Grand Little Lie",
        "40 Sticks",
        "Mvera",
        "Uradi",
        "Supa Modo",
        "A Good Lie",
        "Disconnect: The Wedding Planner",
        "An Instant Dad",
        "Leo",
        "Disconnect",
        "Chaguo",
        "Nairobi Half Life",
        "Lusala"
    )

    private val NORMALIZED_SERIES = KENYAN_SERIES_TITLES.map { normalize(it) }.toSet()
    private val NORMALIZED_MOVIES = KENYAN_MOVIE_TITLES.map { normalize(it) }.toSet()
    private val ALL_NORMALIZED_KENYAN = NORMALIZED_SERIES + NORMALIZED_MOVIES

    private fun normalize(value: String): String =
        value.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim().replace(Regex("\\s+"), " ")

    fun isMusic(item: SubjectItemDto): Boolean {
        val titleNorm = normalize(item.title.orEmpty())
        val genreNorm = normalize(item.genres?.joinToString(" ").orEmpty() + " " + item.genreString.orEmpty())
        val musicKeywords = setOf("music", "song", "soundtrack", "audio", "video clip", "official video", "music video", "mv")
        return musicKeywords.any { titleNorm.contains(it) || genreNorm.contains(it) }
    }

    fun isStrictCountryQueenMatch(item: SubjectItemDto): Boolean {
        val norm = normalize(item.title.orEmpty())
        if (norm != "country queen" && !norm.startsWith("country queen ")) return false
        if (norm.contains("queens") && norm != "country queen") return false
        return true
    }

    fun isKenyanTitle(item: SubjectItemDto): Boolean {
        val norm = normalize(item.title.orEmpty())
        if (norm == "country queen") return true
        if (norm.contains("queens") && norm != "country queen") return false
        return norm in ALL_NORMALIZED_KENYAN
    }

    fun filterSearchResults(query: String, items: List<SubjectItemDto>): List<SubjectItemDto> {
        val normQuery = normalize(query)

        // Specific handling for "Country Queen" to prevent selecting cards ending with "queens"
        if (normQuery.contains("country queen") || normQuery == "country queen") {
            val matching = items.filter { isStrictCountryQueenMatch(it) && !isMusic(it) }
            if (matching.isNotEmpty()) return matching
            return listOf(getCuratedKenyanItem("Country Queen"))
        }

        // Handling for broad Kenyan queries ("kenya", "kenyan", "kenyan movies", "kenyan series")
        val isKenyanQuery = normQuery.contains("kenya") || normQuery.contains("kenyan")
        if (isKenyanQuery) {
            val isSeriesOnly = normQuery.contains("series") || normQuery.contains("tv") || normQuery.contains("show")
            val isMovieOnly = normQuery.contains("movie") || normQuery.contains("film")

            val validKenyan = items.filter { item ->
                !isMusic(item) && isKenyanTitle(item) &&
                (!isSeriesOnly || item.effectiveSubjectType.equals("series", true)) &&
                (!isMovieOnly || item.effectiveSubjectType.equals("movie", true))
            }

            if (validKenyan.isNotEmpty()) {
                return validKenyan
            }

            return getCuratedKenyanList(isSeriesOnly = isSeriesOnly, isMovieOnly = isMovieOnly)
        }

        // General filter to reject music and bad "queens" matches
        return items.filter { item ->
            val titleNorm = normalize(item.title.orEmpty())
            if (titleNorm.contains("queens") && !titleNorm.contains("country queen") && normQuery.contains("country queen")) {
                false
            } else {
                true
            }
        }
    }

    fun getCuratedKenyanList(isSeriesOnly: Boolean = false, isMovieOnly: Boolean = false): List<SubjectItemDto> {
        val list = mutableListOf<SubjectItemDto>()
        if (!isMovieOnly) {
            KENYAN_SERIES_TITLES.forEach { title ->
                list.add(getCuratedKenyanItem(title, isSeries = true))
            }
        }
        if (!isSeriesOnly) {
            KENYAN_MOVIE_TITLES.forEach { title ->
                list.add(getCuratedKenyanItem(title, isSeries = false))
            }
        }
        return list
    }

    fun getCuratedKenyanItem(title: String, isSeries: Boolean? = null): SubjectItemDto {
        val norm = normalize(title)
        val determinedIsSeries = isSeries ?: (norm in NORMALIZED_SERIES)
        val slug = title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')

        return SubjectItemDto(
            id = slug,
            subjectIdSnake = slug,
            detailPathSnake = slug,
            title = title,
            kind = if (determinedIsSeries) "series" else "movie",
            subjectTypeSnake = if (determinedIsSeries) "series" else "movie",
            genreString = "Kenyan, Drama",
            hasResourceSnake = true
        )
    }
}

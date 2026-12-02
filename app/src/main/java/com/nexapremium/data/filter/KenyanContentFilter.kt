package com.nexapremium.data.filter

import com.nexapremium.data.api.model.CoverDto
import com.nexapremium.data.api.model.SubjectItemDto

object KenyanContentFilter {

    val OFFICIAL_KENYAN_SERIES: List<SubjectItemDto> = listOf(
        createItem("Mpakani: Story of the North", "mpakani-story-of-the-north-OfF75ZXji63", "https://pbcdnw.aoneroom.com/image/2026/01/26/78f63e8edb3e3261578749dc7020e645.jpg", isSeries = true),
        createItem("Country Queen", "country-queen-AYzK1ayKEZ4", "https://pbcdnw.aoneroom.com/image/2026/01/26/0831cc4464f8ea9270abf4c750a1c8e6.jpg", isSeries = true),
        createItem("Subterranea", "subterranea-gU2hrUcp2r5", "https://pbcdnw.aoneroom.com/image/2026/01/26/1ebb22e91cb5a6f69ae0e206fbfd4af7.jpg", isSeries = true),
        createItem("Crime and Justice", "crime-and-justice-ePcnx9i9MP5", "https://pbcdnw.aoneroom.com/image/2026/01/26/9c29603f362cef190f25e5b32d9d0170.jpg", isSeries = true),
        createItem("Mo-Faya", "mo-faya-admYXOhIU46", "https://pbcdnw.aoneroom.com/image/2026/01/26/5c2ff6df6d9a8e3fa300e1a1ece1ec4c.jpg", isSeries = true),
        createItem("County 49", "county-49-UcSx2qEJvw7", "https://pbcdnw.aoneroom.com/image/2026/01/26/27def83c139593905fb860bc2e51e38b.jpg", isSeries = true),
        createItem("Untying Kantai", "untying-kantai-0yfIwKhHHc8", "https://pbcdnw.aoneroom.com/image/2026/01/26/c006d4d1995e321916a2b6e40f5d638c.jpg", isSeries = true),
        createItem("Big Girl Small World", "big-girl-small-world-mJrpJ9nNZx8", "https://pbcdnw.aoneroom.com/image/2026/01/26/232a80fc621d1048098d777dbe77fbf6.jpg", isSeries = true),
        createItem("Volume", "volume-ON4TSt88p7a", "https://pbcdnw.aoneroom.com/image/2026/01/26/4384be12bc62b49fa5299a86738e2f9d.jpg", isSeries = true),
        createItem("Kash Money", "kash-money-c2IpS19VOea", "https://pbcdnw.aoneroom.com/image/2026/01/26/9e64238b9d2955a09f34bbd78ac9d2be.jpg", isSeries = true),
        createItem("Jiji S1-S2", "jiji-uFPb4cKdMYa", "https://pbcdnw.aoneroom.com/image/2026/01/26/f5aa4078707aaf58556acde6c245904f.jpg", isSeries = true)
    )

    val OFFICIAL_KENYAN_MOVIES: List<SubjectItemDto> = listOf(
        createItem("Married to Work", "married-to-work-g21S97Pgpv", "https://pbcdnw.aoneroom.com/image/2023/08/11/bf1567ecbe56cbdfdd8800cc4adb9b77.jpg", isSeries = false),
        createItem("Rafiki", "rafiki-SvC2THyZu11", "https://pbcdnw.aoneroom.com/image/2026/01/26/680e8a06ccd1f7fd09e0d9cd41225aeb.jpg", isSeries = false),
        createItem("Blind Love", "blind-love-OzVOZQAB7a3", "https://pbcdnw.aoneroom.com/image/2026/01/26/1df806925d635e40db85ac79e574a067.jpg", isSeries = false),
        createItem("Soko Sonko", "soko-sonko-Us4HRbYpfh3", "https://pbcdnw.aoneroom.com/image/2026/01/27/4bc9b3a296390a061dfa9481861a1ef8.jpg", isSeries = false),
        createItem("Endangered Species", "endangered-species-E2rv7b4Am34", "https://pbcdnw.aoneroom.com/image/2026/01/26/de67b2416ec3cef894de5ab0b20ec468.jpg", isSeries = false),
        createItem("A Grand Little Lie", "a-grand-little-lie-mtzBTBs8Gz4", "https://pbcdnw.aoneroom.com/image/2026/01/26/5ac44e5826c8b542d3b56dd137423f09.jpg", isSeries = false),
        createItem("40 Sticks", "40-sticks-c4d30RkmIL4", "https://pbcdnw.aoneroom.com/image/2026/01/26/3e142c8b26f91adf4125d05d06d3d02a.jpg", isSeries = false),
        createItem("Mvera", "mvera-MkwBshVFvF5", "https://pbcdnw.aoneroom.com/image/2026/01/26/7aa20dec5956a6d1591022d1e02df85f.jpg", isSeries = false),
        createItem("Uradi", "uradi-K7oYphcusM5", "https://pbcdnw.aoneroom.com/image/2025/11/02/5209404e8aecc7c01c37de4890c91c01.jpg", isSeries = false),
        createItem("Supa Modo", "supa-modo-Ee3F67q0su6", "https://pbcdnw.aoneroom.com/image/2026/01/26/8068ad79c1096450b8fd59e3fd4b1f91.jpg", isSeries = false),
        createItem("Disconnect: The Wedding Planner", "disconnect-the-wedding-planner-e7mQpAWqTM7", "https://pbcdnw.aoneroom.com/image/2026/01/26/50840a49de9487c1635752d43a6525db.jpg", isSeries = false),
        createItem("An Instant Dad", "an-instant-dad-sMjTvSCNg98", "https://pbcdnw.aoneroom.com/image/2026/01/26/ecd0ef423bfe310d4a28ac8a853a8547.jpg", isSeries = false),
        createItem("Leo", "leo-6V7A6f461c8", "https://pbcdnw.aoneroom.com/image/2026/01/27/23d1b6c5f5cc4e43bdb0c30b2c09eb45.jpg", isSeries = false),
        createItem("Disconnect", "disconnect-O9UYjDoGCZ8", "https://pbcdnw.aoneroom.com/image/2022/10/14/514ae5615c34d6199215d32637abe227.jpg", isSeries = false),
        createItem("Chaguo", "chaguo-A2uEXfwRWZ8", "https://pbcdnw.aoneroom.com/image/2026/01/26/ea799094d0bca01e06aedec7c237f88c.jpg", isSeries = false),
        createItem("Nairobi Half Life", "nairobi-half-life-SjoVLLHxFy9", "https://pbcdnw.aoneroom.com/image/2026/01/21/5205bec508f1816919e9704c7ac40875.jpg", isSeries = false),
        createItem("Lusala", "lusala-SnMdQkfVURa", "https://pbcdnw.aoneroom.com/image/2023/02/16/211c9067867d9052d0cbd5a5dd894417.jpg", isSeries = false)
    )

    val ALL_OFFICIAL: List<SubjectItemDto> = OFFICIAL_KENYAN_SERIES + OFFICIAL_KENYAN_MOVIES

    private fun createItem(title: String, detailPath: String, coverUrl: String, isSeries: Boolean): SubjectItemDto {
        return SubjectItemDto(
            id = detailPath,
            subjectIdSnake = detailPath,
            detailPathSnake = detailPath,
            title = title,
            kind = if (isSeries) "series" else "movie",
            subjectTypeSnake = if (isSeries) "series" else "movie",
            countryName = "Kenya",
            genreString = "Kenyan, Drama",
            hasResourceSnake = true,
            cover = CoverDto(url = coverUrl)
        )
    }

    fun isMusicOrUnwanted(item: SubjectItemDto): Boolean {
        val titleNorm = item.title.orEmpty().lowercase()
        val genreNorm = (item.genres?.joinToString(" ").orEmpty() + " " + item.genreString.orEmpty()).lowercase()
        val unwantedKeywords = listOf(
            "music", "song", "soundtrack", "audio", "rnb", "rnbs", "throwback", "video clip",
            "official video", "music video", "mv", "dj freon", "bongo", "swahiliwood"
        )
        if (unwantedKeywords.any { titleNorm.contains(it) || genreNorm.contains(it) }) {
            return true
        }
        return false
    }

    fun isStrictCountryQueenMatch(item: SubjectItemDto): Boolean {
        val norm = item.title.orEmpty().lowercase().trim()
        if (norm != "country queen" && !norm.startsWith("country queen ")) return false
        if (norm.contains("queens") && norm != "country queen") return false
        return true
    }

    fun filterKenyanSectionOrSearch(sectionTitle: String?, query: String?, items: List<SubjectItemDto>): List<SubjectItemDto> {
        val normTitle = sectionTitle.orEmpty().lowercase()
        val normQuery = query.orEmpty().lowercase()
        val isKenyanContext = normTitle.contains("kenya") || normQuery.contains("kenya")

        if (normQuery == "country queen" || normQuery.contains("country queen")) {
            val matched = items.filter { isStrictCountryQueenMatch(it) && !isMusicOrUnwanted(it) }
            if (matched.isNotEmpty()) return matched
            return listOf(OFFICIAL_KENYAN_SERIES.first { it.title == "Country Queen" })
        }

        if (isKenyanContext) {
            val isSeriesOnly = normQuery.contains("series") || normTitle.contains("series")
            val isMovieOnly = normQuery.contains("movie") || normTitle.contains("movie")

            val filteredBackend = items.filter { item ->
                !isMusicOrUnwanted(item) &&
                (item.countryName.equals("Kenya", true) || ALL_OFFICIAL.any { off -> off.title.equals(item.title, true) || item.title?.contains(off.title.orEmpty(), true) == true }) &&
                (!isSeriesOnly || item.effectiveSubjectType.equals("series", true)) &&
                (!isMovieOnly || item.effectiveSubjectType.equals("movie", true))
            }

            if (filteredBackend.isNotEmpty()) {
                return filteredBackend
            }

            return getCuratedList(isSeriesOnly = isSeriesOnly, isMovieOnly = isMovieOnly)
        }

        return items.filter { item -> !isMusicOrUnwanted(item) }
    }

    fun getCuratedList(isSeriesOnly: Boolean = false, isMovieOnly: Boolean = false): List<SubjectItemDto> {
        val list = mutableListOf<SubjectItemDto>()
        if (!isMovieOnly) list.addAll(OFFICIAL_KENYAN_SERIES)
        if (!isSeriesOnly) list.addAll(OFFICIAL_KENYAN_MOVIES)
        return list
    }
}

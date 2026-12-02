package com.nexapremium.app.navigation

import android.net.Uri

sealed class Screen(val route: String) {
    object Splash : Screen("splash")
    object Recommended : Screen("recommended")
    object Livestream : Screen("livestream")
    object Movies : Screen("movies")
    object Series : Screen("series")
    object Kids : Screen("kids")
    object Anime : Screen("anime")
    object Search : Screen("search?query={query}") {
        fun createRoute(query: String? = null): String {
            return if (!query.isNullOrEmpty()) {
                val encoded = Uri.encode(query)
                "search?query=$encoded"
            } else {
                "search"
            }
        }
    }
    object SectionItems : Screen("section/{title}") {
        fun createRoute(title: String): String = "section/${Uri.encode(title)}"
    }
    object MovieDetail : Screen("movie_detail/{detailPath}") {
        fun createRoute(detailPath: String): String {
            val encoded = Uri.encode(detailPath)
            return "movie_detail/$encoded"
        }
    }
    object SeriesDetail : Screen("series_detail/{detailPath}") {
        fun createRoute(detailPath: String): String {
            val encoded = Uri.encode(detailPath)
            return "series_detail/$encoded"
        }
    }
    object Player : Screen("player/{detailPath}?season={season}&episode={episode}&offline={offline}&coverUrl={coverUrl}&title={title}") {
        fun createRoute(
            detailPath: String,
            season: Int = 0,
            episode: Int = 0,
            offline: Boolean = false,
            coverUrl: String = "",
            title: String = ""
        ): String {
            val encoded = Uri.encode(detailPath)
            return "player/$encoded?season=$season&episode=$episode&offline=$offline&coverUrl=${Uri.encode(coverUrl)}&title=${Uri.encode(title)}"
        }
    }
    object MyList : Screen("mylist")
    object ContinueWatching : Screen("continuewatching")
    object Downloads : Screen("downloads")
    object SportsPlayer : Screen("sports_player/{matchId}/{title}") {
        fun createRoute(matchId: String, title: String) = "sports_player/${android.net.Uri.encode(matchId)}/${android.net.Uri.encode(title)}"
    }
    object LivePlayer : Screen("live_player?url={url}&title={title}&headers={headers}") {
        fun createRoute(url: String, title: String, headersJson: String = ""): String {
            return "live_player?url=${Uri.encode(url)}&title=${Uri.encode(title)}&headers=${Uri.encode(headersJson)}"
        }
    }
    object Settings : Screen("settings")
}

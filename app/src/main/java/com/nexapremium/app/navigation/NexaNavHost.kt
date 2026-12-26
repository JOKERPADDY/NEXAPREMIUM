package com.nexapremium.app.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.nexapremium.ui.screens.*

@Composable
fun NexaNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    startDestination: String = Screen.Splash.route
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(Screen.Splash.route) {
            SplashScreen(
                onSplashFinished = {
                    navController.navigate(Screen.Recommended.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            )
        }

        val onItemClick: (String, String) -> Unit = { detailPath, subjectType ->
            if (subjectType.equals("series", ignoreCase = true) || subjectType.equals("tv", ignoreCase = true)) {
                navController.navigate(Screen.SeriesDetail.createRoute(detailPath))
            } else {
                navController.navigate(Screen.MovieDetail.createRoute(detailPath))
            }
        }

        val onSectionClick: (String) -> Unit = { title ->
            navController.navigate(Screen.SectionItems.createRoute(title))
        }

        val onContinueWatchingClick: (com.nexapremium.data.db.entity.ContinueWatchingEntity) -> Unit = { item ->
            navController.navigate(
                Screen.Player.createRoute(
                    item.detailPath,
                    item.seasonNumber,
                    item.episodeNumber,
                    coverUrl = item.coverUrl,
                    title = item.title
                )
            )
        }

        val onOpenDetails: (com.nexapremium.data.db.entity.ContinueWatchingEntity) -> Unit = { item ->
            val isSeries = item.subjectType.equals("series", ignoreCase = true) ||
                item.seasonNumber > 0 || item.episodeNumber > 0
            if (isSeries) {
                navController.navigate(Screen.SeriesDetail.createRoute(item.detailPath))
            } else {
                navController.navigate(Screen.MovieDetail.createRoute(item.detailPath))
            }
        }

        composable(Screen.Recommended.route) {
            RecommendedScreen(
                onItemClick = onItemClick,
                onSectionClick = onSectionClick,
                onSportsClick = { id, title -> navController.navigate(Screen.SportsPlayer.createRoute(id, title)) },
                onContinueWatchingClick = onContinueWatchingClick,
                onOpenDetails = onOpenDetails
            )
        }

        composable(
            route = Screen.SportsPlayer.route,
            arguments = listOf(
                navArgument("matchId") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType }
            )
        ) { entry ->
            SportsPlayerScreen(
                matchId = Uri.decode(entry.arguments?.getString("matchId").orEmpty()),
                title = Uri.decode(entry.arguments?.getString("title").orEmpty()),
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Livestream.route) {
            LivestreamScreen(
                onChannelClick = { channel, video ->
                    val headersJson = com.google.gson.Gson().toJson(video.headers)
                    navController.navigate(
                        Screen.LivePlayer.createRoute(video.source, channel.name, headersJson)
                    )
                }
            )
        }

        composable(
            route = Screen.LivePlayer.route,
            arguments = listOf(
                navArgument("url") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType },
                navArgument("headers") { type = NavType.StringType; defaultValue = "" }
            )
        ) { entry ->
            val url = Uri.decode(entry.arguments?.getString("url").orEmpty())
            val title = Uri.decode(entry.arguments?.getString("title").orEmpty())
            val headersJson = Uri.decode(entry.arguments?.getString("headers").orEmpty())
            LivePlayerScreen(
                streamUrl = url,
                channelName = title,
                headersJson = headersJson,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.SectionItems.route,
            arguments = listOf(navArgument("title") { type = NavType.StringType })
        ) { backStackEntry ->
            val encodedTitle = backStackEntry.arguments?.getString("title").orEmpty()
            SectionItemsScreen(
                title = Uri.decode(encodedTitle),
                onBackClick = { navController.popBackStack() },
                onItemClick = onItemClick
            )
        }

        composable(Screen.Movies.route) {
            MoviesScreen(
                onMovieClick = onItemClick,
                onSectionClick = onSectionClick,
                onContinueWatchingClick = onContinueWatchingClick,
                onOpenDetails = onOpenDetails
            )
        }

        composable(Screen.Series.route) {
            SeriesScreen(
                onSeriesClick = onItemClick,
                onSectionClick = onSectionClick,
                onContinueWatchingClick = onContinueWatchingClick,
                onOpenDetails = onOpenDetails
            )
        }

        composable(Screen.Kids.route) {
            KidsScreen(onItemClick = onItemClick, onSectionClick = onSectionClick)
        }

        composable(Screen.Anime.route) {
            AnimeScreen(onItemClick = onItemClick, onSectionClick = onSectionClick)
        }

        composable(
            route = Screen.Search.route,
            arguments = listOf(navArgument("query") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { backStackEntry ->
            val encodedQuery = backStackEntry.arguments?.getString("query")
            val initialQuery = encodedQuery?.let { Uri.decode(it) } ?: ""
            SearchScreen(
                initialQuery = initialQuery,
                onBackClick = { navController.popBackStack() },
                onItemClick = onItemClick
            )
        }

        composable(Screen.MyList.route) {
            MyListScreen(
                onItemClick = onItemClick
            )
        }

        composable(Screen.ContinueWatching.route) {
            ContinueWatchingScreen(
                onItemClick = onContinueWatchingClick,
                onOpenDetails = onOpenDetails
            )
        }

        composable(Screen.Downloads.route) {
            DownloadsScreen(
                onItemClick = { detailPath, season, episode, coverUrl, title ->
                    navController.navigate(
                        Screen.Player.createRoute(
                            detailPath,
                            season,
                            episode,
                            offline = true,
                            coverUrl = coverUrl,
                            title = title
                        )
                    )
                },
                onBrowseClick = {
                    navController.navigate(Screen.Recommended.route) {
                        popUpTo(Screen.Recommended.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onOpenTitle = onItemClick
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen()
        }

        composable(
            route = Screen.MovieDetail.route,
            arguments = listOf(navArgument("detailPath") { type = NavType.StringType })
        ) { backStackEntry ->
            val encodedDetailPath = backStackEntry.arguments?.getString("detailPath") ?: ""
            val detailPath = Uri.decode(encodedDetailPath)
            MovieDetailScreen(
                detailPath = detailPath,
                onPlayClick = { path, season, episode, coverUrl, title ->
                    navController.navigate(
                        Screen.Player.createRoute(path, season, episode, coverUrl = coverUrl, title = title)
                    )
                }
            )
        }

        composable(
            route = Screen.SeriesDetail.route,
            arguments = listOf(navArgument("detailPath") { type = NavType.StringType })
        ) { backStackEntry ->
            val encodedDetailPath = backStackEntry.arguments?.getString("detailPath") ?: ""
            val detailPath = Uri.decode(encodedDetailPath)
            SeriesDetailScreen(
                detailPath = detailPath,
                onPlayClick = { path, season, episode, coverUrl, title ->
                    navController.navigate(
                        Screen.Player.createRoute(path, season, episode, coverUrl = coverUrl, title = title)
                    )
                }
            )
        }

        composable(
            route = Screen.Player.route,
            arguments = listOf(
                navArgument("detailPath") { type = NavType.StringType },
                navArgument("season") { type = NavType.IntType; defaultValue = 0 },
                navArgument("episode") { type = NavType.IntType; defaultValue = 0 },
                navArgument("offline") { type = NavType.BoolType; defaultValue = false },
                navArgument("coverUrl") { type = NavType.StringType; defaultValue = "" },
                navArgument("title") { type = NavType.StringType; defaultValue = "" }
            )
        ) { backStackEntry ->
            val encodedDetailPath = backStackEntry.arguments?.getString("detailPath") ?: ""
            val detailPath = Uri.decode(encodedDetailPath)
            val season = backStackEntry.arguments?.getInt("season") ?: 0
            val episode = backStackEntry.arguments?.getInt("episode") ?: 0
            val offline = backStackEntry.arguments?.getBoolean("offline") ?: false
            val coverUrl = backStackEntry.arguments?.getString("coverUrl").orEmpty()
            val title = backStackEntry.arguments?.getString("title").orEmpty()

            VideoPlayerScreen(
                detailPath = detailPath,
                season = season,
                episode = episode,
                offlineOnly = offline,
                coverUrl = coverUrl,
                initialTitle = title,
                onBackClick = { navController.popBackStack() },
                onNextEpisode = { nextSeason, nextEpisode ->
                    navController.navigate(
                        Screen.Player.createRoute(
                            detailPath = detailPath,
                            season = nextSeason,
                            episode = nextEpisode,
                            offline = offline,
                            coverUrl = coverUrl,
                            title = title
                        )
                    ) {
                        popUpTo(Screen.Player.route) { inclusive = true }
                    }
                },
                onPreviousEpisode = { prevSeason, prevEpisode ->
                    navController.navigate(
                        Screen.Player.createRoute(
                            detailPath = detailPath,
                            season = prevSeason,
                            episode = prevEpisode,
                            offline = offline,
                            coverUrl = coverUrl,
                            title = title
                        )
                    ) {
                        popUpTo(Screen.Player.route) { inclusive = true }
                    }
                }
            )
        }
    }
}

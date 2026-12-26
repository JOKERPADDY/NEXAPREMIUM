package com.nexapremium.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.os.Build
import android.app.PictureInPictureParams
import android.util.Rational
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import com.nexapremium.core.ui.theme.PrimaryRed
import com.nexapremium.core.ui.theme.PureBlack
import com.nexapremium.core.ui.theme.PureWhite
import com.nexapremium.player.NexaPlayerEngine
import com.nexapremium.player.NexaPlayerView
import com.nexapremium.ui.components.FocusableButton
import com.nexapremium.ui.viewmodel.PlayerUiState
import com.nexapremium.ui.viewmodel.PlayerViewModel

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PlayerEngineEntryPoint {
    fun playerEngine(): NexaPlayerEngine
}

@Composable
fun VideoPlayerScreen(
    detailPath: String,
    season: Int = 0,
    episode: Int = 0,
    offlineOnly: Boolean = false,
    coverUrl: String = "",
    initialTitle: String = "",
    onBackClick: () -> Unit,
    onNextEpisode: ((Int, Int) -> Unit)? = null,
    onPreviousEpisode: ((Int, Int) -> Unit)? = null,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val defaultPlaybackSpeed by viewModel.defaultPlaybackSpeed.collectAsState()

    val playerEngine = remember {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            PlayerEngineEntryPoint::class.java
        ).playerEngine()
    }
    val player = remember { playerEngine.getOrCreatePlayer(context) }
    val pictureInPictureClick: (() -> Unit)? = remember(context) {
        val activity = context as? Activity
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            activity?.packageManager?.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) == true
        ) {
            {
                activity.enterPictureInPictureMode(
                    PictureInPictureParams.Builder()
                        .setAspectRatio(Rational(16, 9))
                        .build()
                )
            }
        } else null
    }

    val currentDetailPath by rememberUpdatedState(detailPath)
    val currentSeason by rememberUpdatedState(season)
    val currentEpisode by rememberUpdatedState(episode)
    val currentCoverUrl by rememberUpdatedState(coverUrl)
    val currentInitialTitle by rememberUpdatedState(initialTitle)

    val onBackPressedSafe = remember(onBackClick) {
        var handled = false
        {
            if (!handled) {
                handled = true
                onBackClick()
            }
        }
    }

    // Lock Orientation to Landscape & Hide System Bars for Immersive Landscape Playback
    DisposableEffect(Unit) {
        val activity = context as? Activity
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val enteredInPortrait = activity?.resources?.configuration?.orientation == Configuration.ORIENTATION_PORTRAIT
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        insetsController?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        onDispose {
            activity?.requestedOrientation = when {
                originalOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED -> originalOrientation
                enteredInPortrait -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                else -> originalOrientation
            }
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            val stateVal = viewModel.uiState.value
            if (stateVal is PlayerUiState.Success) {
                val pos = runCatching { player.currentPosition }.getOrDefault(0L)
                val dur = runCatching { player.duration }.getOrDefault(0L)
                viewModel.saveProgress(
                    detailPath = currentDetailPath,
                    title = resolvePlaybackTitle(stateVal.playbackData.title, currentInitialTitle, currentDetailPath),
                    coverUrl = currentCoverUrl,
                    positionMs = pos,
                    durationMs = dur,
                    season = currentSeason,
                    episode = currentEpisode,
                    force = true
                )
            }
            playerEngine.release()
        }
    }

    LaunchedEffect(detailPath, season, episode) {
        viewModel.loadPlayback(detailPath, season, episode, offlineOnly)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        when (val state = uiState) {
            is PlayerUiState.Loading -> {
                CircularProgressIndicator(
                    color = PrimaryRed,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            is PlayerUiState.Success -> {
                val sources = state.playbackData.playableSources
                val title = resolvePlaybackTitle(state.playbackData.title, initialTitle, detailPath)
                val primaryUrl = remember(sources) { sources.firstOrNull()?.url }

                LaunchedEffect(detailPath, season, episode, primaryUrl) {
                    if (sources.isNotEmpty()) {
                        playerEngine.prepareMedia(context, detailPath, sources, state.resumePositionMs)
                    }
                }

                val onNextEpisodeClick: (() -> Unit)? = remember(season, episode, detailPath, coverUrl, initialTitle, onNextEpisode) {
                    if (season > 0 && episode > 0) {
                        {
                            val nextSeason = season
                            val nextEpisode = episode + 1
                            val pos = runCatching { player.duration.coerceAtLeast(0L) }.getOrDefault(0L)
                            val dur = runCatching { player.duration.coerceAtLeast(1L) }.getOrDefault(1L)
                            viewModel.saveProgress(
                                detailPath = detailPath,
                                title = title,
                                coverUrl = coverUrl,
                                positionMs = pos,
                                durationMs = dur,
                                season = season,
                                episode = episode,
                                force = true
                            )
                            player.stop()
                            player.clearMediaItems()
                            if (onNextEpisode != null) {
                                onNextEpisode(nextSeason, nextEpisode)
                            } else {
                                viewModel.loadPlayback(detailPath, nextSeason, nextEpisode, offlineOnly)
                            }
                        }
                    } else null
                }

                val onPreviousEpisodeClick: (() -> Unit)? = remember(season, episode, detailPath, coverUrl, initialTitle, onPreviousEpisode) {
                    if (season > 0 && episode > 1) {
                        {
                            val prevSeason = season
                            val prevEpisode = episode - 1
                            val pos = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                            val dur = runCatching { player.duration.coerceAtLeast(1L) }.getOrDefault(1L)
                            viewModel.saveProgress(
                                detailPath = detailPath,
                                title = title,
                                coverUrl = coverUrl,
                                positionMs = pos,
                                durationMs = dur,
                                season = season,
                                episode = episode,
                                force = true
                            )
                            player.stop()
                            player.clearMediaItems()
                            if (onPreviousEpisode != null) {
                                onPreviousEpisode(prevSeason, prevEpisode)
                            } else {
                                viewModel.loadPlayback(detailPath, prevSeason, prevEpisode, offlineOnly)
                            }
                        }
                    } else null
                }

                NexaPlayerView(
                    player = player,
                    title = title,
                    sources = sources,
                    seasonNumber = season,
                    episodeNumber = episode,
                    captions = state.captions,
                    onBackClick = onBackPressedSafe,
                    onNextEpisodeClick = onNextEpisodeClick,
                    onPreviousEpisodeClick = onPreviousEpisodeClick,
                    onQualitySelected = { selectedSource ->
                        val pos = player.currentPosition
                        playerEngine.prepareSource(context, detailPath, selectedSource, pos)
                    },
                    onPlaybackError = {
                        playerEngine.prepareNextLowerQuality(
                            context = context,
                            detailPath = detailPath,
                            sources = sources,
                            currentPositionMs = player.currentPosition
                        )
                    },
                    onRetryPlayback = {
                        player.prepare()
                        player.playWhenReady = true
                    },
                    onProgressChanged = { pos, dur ->
                        viewModel.saveProgress(
                            detailPath = detailPath,
                            title = title,
                            coverUrl = coverUrl,
                            positionMs = pos,
                            durationMs = dur,
                            season = season,
                            episode = episode
                        )
                    },
                    initialPlaybackSpeed = defaultPlaybackSpeed,
                    onPlaybackSpeedChanged = viewModel::setDefaultPlaybackSpeed,
                    onPlaybackEnded = { viewModel.onPlaybackEnded(detailPath, season, episode) },
                    onPictureInPictureClick = pictureInPictureClick
                )
            }
            is PlayerUiState.Offline -> {
                val download = state.download
                val offlineTitle = resolvePlaybackTitle(download.title, initialTitle, detailPath)
                val onOfflineNextEpisodeClick: (() -> Unit)? = remember(season, episode, detailPath, coverUrl, initialTitle, onNextEpisode) {
                    if (season > 0 && episode > 0) {
                        {
                            if (onNextEpisode != null) {
                                onNextEpisode(season, episode + 1)
                            } else {
                                viewModel.loadPlayback(detailPath, season, episode + 1, offlineOnly = true)
                            }
                        }
                    } else null
                }
                val onOfflinePreviousEpisodeClick: (() -> Unit)? = remember(season, episode, detailPath, coverUrl, initialTitle, onPreviousEpisode) {
                    if (season > 0 && episode > 1) {
                        {
                            if (onPreviousEpisode != null) {
                                onPreviousEpisode(season, episode - 1)
                            } else {
                                viewModel.loadPlayback(detailPath, season, episode - 1, offlineOnly = true)
                            }
                        }
                    } else null
                }
                LaunchedEffect(download.filePath) {
                    player.setMediaItem(androidx.media3.common.MediaItem.fromUri(android.net.Uri.fromFile(java.io.File(download.filePath))))
                    player.prepare()
                    player.playWhenReady = true
                }
                NexaPlayerView(
                    player = player,
                    title = offlineTitle,
                    seasonNumber = season,
                    episodeNumber = episode,
                    onBackClick = onBackPressedSafe,
                    onNextEpisodeClick = onOfflineNextEpisodeClick,
                    onPreviousEpisodeClick = onOfflinePreviousEpisodeClick,
                    initialPlaybackSpeed = defaultPlaybackSpeed,
                    onPlaybackSpeedChanged = viewModel::setDefaultPlaybackSpeed,
                    onPlaybackEnded = { viewModel.onPlaybackEnded(detailPath, season, episode) },
                    onPictureInPictureClick = pictureInPictureClick
                )
            }
            is PlayerUiState.Error -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = state.message, color = PureWhite)
                    Spacer(modifier = Modifier.height(16.dp))
                    FocusableButton(
                        text = "Retry",
                        onClick = { viewModel.loadPlayback(detailPath, season, episode, offlineOnly) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FocusableButton(text = "Back", onClick = onBackPressedSafe, isPrimary = false)
                }
            }
        }
    }
}

private fun resolvePlaybackTitle(apiTitle: String?, initialTitle: String, detailPath: String): String {
    fun usableTitle(value: String?): String? = value
        ?.trim()
        ?.takeIf { it.isNotEmpty() && !it.equals("Playing Title", ignoreCase = true) }

    return usableTitle(apiTitle)
        ?: usableTitle(initialTitle)
        ?: detailPath.substringAfterLast('/').replace(Regex("[-_]+"), " ").ifBlank { "Video" }
}

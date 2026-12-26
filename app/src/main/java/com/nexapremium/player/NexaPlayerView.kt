package com.nexapremium.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.nexapremium.core.ui.theme.*
import com.nexapremium.R
import com.nexapremium.data.api.model.CaptionItemDto
import com.nexapremium.data.api.model.MediaSourceDto
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit
import com.nexapremium.ui.components.TvIconButton
import com.nexapremium.ui.components.isTelevisionDevice
import com.nexapremium.ui.components.tvFocusOutline

@Composable
fun ThinSeekBar(
    currentPosition: Long,
    duration: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableLongStateOf(0L) }

    val activePos = if (isDragging) dragPosition else currentPosition
    val progress = (activePos.toFloat() / duration.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(duration) {
                detectTapGestures { offset ->
                    val newPos = (offset.x / size.width.toFloat() * duration.toFloat()).toLong().coerceIn(0L, duration)
                    onSeek(newPos)
                }
            }
            .pointerInput(duration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragPosition = (offset.x / size.width.toFloat() * duration.toFloat()).toLong().coerceIn(0L, duration)
                    },
                    onDragEnd = {
                        onSeek(dragPosition)
                        isDragging = false
                    },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { _, dragAmount ->
                        val delta = (dragAmount / size.width.toFloat() * duration.toFloat()).toLong()
                        dragPosition = (dragPosition + delta).coerceIn(0L, duration)
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val density = LocalDensity.current

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Color.White.copy(alpha = 0.3f))
        )
        Box(
            modifier = Modifier
                .width((widthPx * progress / density.density).dp)
                .height(2.dp)
                .background(PureWhite)
        )
        Box(
            modifier = Modifier
                .offset(x = ((widthPx * progress) / density.density).dp - 4.dp)
                .size(8.dp)
                .background(PureWhite, CircleShape)
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
fun NexaPlayerView(
    player: ExoPlayer,
    title: String,
    sources: List<MediaSourceDto> = emptyList(),
    seasonNumber: Int = 0,
    episodeNumber: Int = 0,
    captions: List<CaptionItemDto> = emptyList(),
    onBackClick: () -> Unit,
    onQualitySelected: ((MediaSourceDto) -> Unit)? = null,
    onNextEpisodeClick: (() -> Unit)? = null,
    onPreviousEpisodeClick: (() -> Unit)? = null,
    onSkipIntroClick: (() -> Unit)? = null,
    introDurationMs: Long = 85_000L,
    onProgressChanged: ((Long, Long) -> Unit)? = null,
    initialPlaybackSpeed: Float = 1.0f,
    onPlaybackSpeedChanged: ((Float) -> Unit)? = null,
    onPlaybackEnded: (() -> Unit)? = null,
    onPictureInPictureClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    activeSubtitleText: String? = null,
    serverOptions: List<String> = emptyList(),
    selectedServerIndex: Int = -1,
    onServerSelected: ((Int) -> Unit)? = null,
    isServerResolving: Boolean = false,
    serverError: String? = null,
    onPlaybackError: (() -> Unit)? = null,
    onRetryPlayback: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var gestureValue by remember { mutableStateOf<String?>(null) }
    var brightness by remember(activity) {
        mutableFloatStateOf(activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f)
    }
    var volume by remember(audioManager) {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        )
    }
    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var isBuffering by remember { mutableStateOf(player.playbackState == Player.STATE_BUFFERING) }
    var playerError by remember { mutableStateOf<PlaybackException?>(player.playerError) }
    var isLocked by remember { mutableStateOf(false) }
    val currentPositionState = remember { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    var duration by remember { mutableLongStateOf(player.duration.coerceAtLeast(1L)) }
    var currentSpeed by remember(player) { mutableFloatStateOf(initialPlaybackSpeed) }

    var sleepTimerDeadline by remember { mutableLongStateOf(0L) }
    var sleepTimerRemainingSeconds by remember { mutableLongStateOf(0L) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showCastDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showSkipIntro by remember { mutableStateOf(true) }
    var selectedCaption by remember { mutableStateOf<CaptionItemDto?>(null) }
    var subtitleTrack by remember { mutableStateOf(SubtitleTrack.EMPTY) }

    val prefs = remember { context.getSharedPreferences("nexapremium_playback_preferences", Context.MODE_PRIVATE) }
    val defaultFontSize = if (isTelevisionDevice(context)) 22 else 18
    var subtitleFontSize by remember { mutableIntStateOf(prefs.getInt("subtitle_font_size", defaultFontSize)) }
    var subtitleTextColor by remember { mutableLongStateOf(prefs.getLong("subtitle_text_color", 0xFFFFFFFFL)) }
    var subtitleBgColor by remember { mutableLongStateOf(prefs.getLong("subtitle_bg_color", 0xBF000000L)) }
    var subtitlePosition by remember { mutableFloatStateOf(prefs.getFloat("subtitle_position", 0f)) }
    var subtitleShadowEnabled by remember { mutableStateOf(prefs.getBoolean("subtitle_shadow_enabled", true)) }
    var subtitleBackgroundEnabled by remember {
        mutableStateOf(
            prefs.getBoolean(
                "subtitle_background_enabled",
                true
            )
        )
    }

    fun updateSubtitleFontSize(size: Int) {
        subtitleFontSize = size
        prefs.edit().putInt("subtitle_font_size", size).apply()
    }

    fun updateSubtitleTextColor(color: Long) {
        subtitleTextColor = color
        prefs.edit().putLong("subtitle_text_color", color).apply()
    }

    fun updateSubtitlePosition(position: Float) {
        subtitlePosition = position
        prefs.edit().putFloat("subtitle_position", position).apply()
    }

    fun updateSubtitleShadow(enabled: Boolean) {
        subtitleShadowEnabled = enabled
        prefs.edit().putBoolean("subtitle_shadow_enabled", enabled).apply()
    }

    fun updateSubtitleBackground(enabled: Boolean) {
        subtitleBackgroundEnabled = enabled
        prefs.edit().putBoolean("subtitle_background_enabled", enabled).apply()
    }

    LaunchedEffect(captions, sources) {
        Log.d("NexaSubtitle", "captions updated: count=${captions.size}")
        if (captions.isNotEmpty()) {
            val defaultCap = captions.firstOrNull {
                it.language.equals("en", ignoreCase = true) || it.label?.contains("english", ignoreCase = true) == true
            } ?: captions.firstOrNull {
                it.language.equals(Locale.getDefault().language, ignoreCase = true)
            } ?: captions.firstOrNull()
            selectedCaption = defaultCap
            Log.d("NexaSubtitle", "selectedCaption set to: ${defaultCap?.label} (${defaultCap?.url})")
        } else {
            selectedCaption = null
        }
    }

    LaunchedEffect(selectedCaption) {
        val cap = selectedCaption
        if (cap?.url.isNullOrBlank()) {
            subtitleTrack = SubtitleTrack.EMPTY
            Log.d("NexaSubtitle", "selectedCaption URL is null or blank")
            return@LaunchedEffect
        }
        Log.d("NexaSubtitle", "Starting fetch for subtitle URL: ${cap?.url}")
        subtitleTrack = SubtitleTrack.EMPTY
        try {
            val track = withContext(Dispatchers.IO) {
                val client = OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .build()
                val reqBuilder = Request.Builder().url(cap.url!!)
                reqBuilder.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                reqBuilder.header("Referer", "https://themoviebox.xyz")
                reqBuilder.header("Accept", "*/*")
                cap.requestHeaders?.forEach { (k, v) ->
                    reqBuilder.header(k, v)
                }
                client.newCall(reqBuilder.build()).execute().use { response ->
                    Log.d("NexaSubtitle", "Fetch HTTP response code: ${response.code}")
                    if (response.isSuccessful) {
                        val parsed = response.body?.byteStream()?.use { stream ->
                            SRTSubtitleParser.parse(stream)
                        }.orEmpty()
                        Log.d("NexaSubtitle", "Parsed ${parsed.size} cues successfully")
                        SubtitleTrack.fromSorted(parsed)
                    } else {
                        Log.e("NexaSubtitle", "Fetch failed: code=${response.code}, message=${response.message}")
                        SubtitleTrack.EMPTY
                    }
                }
            }
            subtitleTrack = track
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("NexaSubtitle", "Exception during subtitle fetch", e)
            subtitleTrack = SubtitleTrack.EMPTY
        }
    }

    val currentSubText = remember(currentPositionState.longValue, subtitleTrack) {
        subtitleTrack.textAt(currentPositionState.longValue)
    }
    val playerFocusRequester = remember { FocusRequester() }
    val playFocusRequester = remember { FocusRequester() }

    var lastInteractionTime by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    fun resetHideTimer() { lastInteractionTime = SystemClock.elapsedRealtime() }

    val handleSkipIntro: () -> Unit = remember(onSkipIntroClick, introDurationMs, duration, player) {
        {
            if (onSkipIntroClick != null) {
                onSkipIntroClick()
            } else {
                val targetPos = (player.currentPosition + introDurationMs).coerceAtMost(duration)
                player.seekTo(targetPos)
            }
            showSkipIntro = false
            showControls = false
            gestureValue = "Skipped Intro (+${introDurationMs / 1000}s)"
        }
    }

    LaunchedEffect(playerFocusRequester) {
        delay(50)
        runCatching { playerFocusRequester.requestFocus() }
    }
    LaunchedEffect(showControls, sources.isNotEmpty()) {
        if (showControls && sources.isNotEmpty()) {
            delay(100)
            runCatching { playFocusRequester.requestFocus() }
        } else {
            delay(50)
            runCatching { playerFocusRequester.requestFocus() }
        }
    }

    DisposableEffect(activity) {
        val window = activity?.window
        val originalScreenBrightness = window?.attributes?.screenBrightness
        onDispose {
            if (window != null && originalScreenBrightness != null) {
                runCatching {
                    window.attributes = window.attributes.apply { screenBrightness = originalScreenBrightness }
                }
            }
        }
    }

    val availableQualities = remember(sources) {
        sources.map { it.effectiveQuality }.distinct().ifEmpty { listOf("720P", "1080P", "360P") }
    }
    var currentQuality by remember(availableQualities) { mutableStateOf(availableQualities.firstOrNull() ?: "1080P") }
    var currentFitText by remember { mutableStateOf("Fit") }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    val serverHost = remember(sources, currentQuality) {
        val src = sources.firstOrNull { it.effectiveQuality == currentQuality } ?: sources.firstOrNull()
        val url = src?.url
        if (!url.isNullOrEmpty()) {
            try { Uri.parse(url).host ?: "bcdnxw.hakunaymatata.com" } catch (e: Exception) { "bcdnxw.hakunaymatata.com" }
        } else "bcdnxw.hakunaymatata.com"
    }

    val onPlaybackEndedState by rememberUpdatedState(onPlaybackEnded)
    val onPlaybackErrorState by rememberUpdatedState(onPlaybackError)
    val onRetryPlaybackState by rememberUpdatedState(onRetryPlayback)
    val onProgressChangedState by rememberUpdatedState(onProgressChanged)

    LaunchedEffect(player, initialPlaybackSpeed) {
        currentSpeed = initialPlaybackSpeed
        player.playbackParameters = PlaybackParameters(initialPlaybackSpeed)
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) playerError = null
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = (playbackState == Player.STATE_BUFFERING)
                if (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING) {
                    if (player.isPlaying || playbackState == Player.STATE_READY) {
                        playerError = null
                    }
                }
                if (playbackState == Player.STATE_ENDED) onPlaybackEndedState?.invoke()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition()
                    player.prepare()
                    playerError = null
                    return
                }
                playerError = error
                isBuffering = false
                onPlaybackErrorState?.invoke()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(sleepTimerDeadline) {
        while (sleepTimerDeadline > 0L) {
            val remaining = ((sleepTimerDeadline - SystemClock.elapsedRealtime()) / 1000L).coerceAtLeast(0L)
            sleepTimerRemainingSeconds = remaining
            if (remaining == 0L) {
                player.pause()
                showControls = true
                gestureValue = "Sleep timer ended"
                sleepTimerDeadline = 0L
                break
            }
            delay(1000L)
        }
    }

    LaunchedEffect(showControls, isPlaying, isLocked, lastInteractionTime) {
        if (showControls && isPlaying && !isLocked) {
            delay(3000L)
            showControls = false
        }
    }

    LaunchedEffect(gestureValue) {
        if (gestureValue != null) {
            delay(1200)
            gestureValue = null
        }
    }

    LaunchedEffect(player) {
        var lastProgressCallbackAt = 0L
        while (true) {
            val pos = player.currentPosition.coerceAtLeast(0L)
            val dur = player.duration.coerceAtLeast(1L)
            if (currentPositionState.longValue != pos) {
                currentPositionState.longValue = pos
            }
            if (duration != dur) {
                duration = dur
            }

            val now = SystemClock.elapsedRealtime()
            if (now - lastProgressCallbackAt >= 5_000L) {
                onProgressChangedState?.invoke(pos, dur)
                lastProgressCallbackAt = now
            }
            delay(500L)
        }
    }

    val displayTitle = remember(title, seasonNumber, episodeNumber) {
        if (seasonNumber > 0 && episodeNumber > 0) {
            "$title S${String.format("%02d", seasonNumber)} E${String.format("%02d", episodeNumber)}"
        } else title
    }

    val isInPipMode = activity?.isInPictureInPictureMode == true

    BackHandler(enabled = true) {
        if (showSettingsDialog) {
            showSettingsDialog = false
            showControls = true
        } else if (showHelpDialog) {
            showHelpDialog = false
            showControls = true
        } else if (showCastDialog) {
            showCastDialog = false
            showControls = true
        } else if (showControls) {
            showControls = false
        } else {
            onBackClick()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PureBlack)
            .focusRequester(playerFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                resetHideTimer()
                val currentPos = player.currentPosition.coerceAtLeast(0L)
                val safeDuration = if (duration > 0L) duration else Long.MAX_VALUE

                when (event.key) {
                    Key.Back, Key.Escape -> {
                        if (showSettingsDialog) {
                            showSettingsDialog = false
                            true
                        } else if (showHelpDialog) {
                            showHelpDialog = false
                            true
                        } else if (showCastDialog) {
                            showCastDialog = false
                            true
                        } else if (showControls) {
                            showControls = false
                            true
                        } else {
                            onBackClick()
                            true
                        }
                    }
                    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> {
                        if (player.isPlaying) player.pause() else player.play()
                        true
                    }
                    Key.MediaFastForward -> {
                        val target = (currentPos + 10_000L).coerceAtMost(safeDuration)
                        player.seekTo(target)
                        gestureValue = "+10s"
                        true
                    }
                    Key.MediaRewind -> {
                        val target = (currentPos - 10_000L).coerceAtLeast(0L)
                        player.seekTo(target)
                        gestureValue = "-10s"
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar -> {
                        if (!showControls) {
                            showControls = true
                            true
                        } else false
                    }
                    Key.DirectionLeft -> {
                        if (!showControls) {
                            val target = (currentPos - 10_000L).coerceAtLeast(0L)
                            player.seekTo(target)
                            gestureValue = "-10s"
                            true
                        } else false
                    }
                    Key.DirectionRight -> {
                        if (!showControls) {
                            val target = (currentPos + 10_000L).coerceAtMost(safeDuration)
                            player.seekTo(target)
                            gestureValue = "+10s"
                            true
                        } else false
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (!showControls) {
                            showControls = true
                            true
                        } else false
                    }
                    else -> false
                }
            }
            .pointerInput(isLocked, showControls) {
                if (!isLocked && !showControls) detectVerticalDragGestures { change, dragAmount ->
                    resetHideTimer()
                    change.consume()
                    val adjustment = -dragAmount / size.height.toFloat()
                    if (change.position.x < size.width / 2f) {
                        val maxVolume = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(15).coerceAtLeast(1)
                        volume = (volume + adjustment).coerceIn(0f, 1f)
                        runCatching {
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * maxVolume).toInt(), 0)
                        }
                        gestureValue = "Volume ${(volume * 100).toInt()}%"
                    } else {
                        brightness = (brightness + adjustment).coerceIn(0.02f, 1f)
                        activity?.window?.let { window ->
                            runCatching {
                                window.attributes = window.attributes.apply { screenBrightness = brightness }
                            }
                        }
                        gestureValue = "Brightness ${(brightness * 100).toInt()}%"
                    }
                }
            }
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = {
                        resetHideTimer()
                        if (!isLocked) showControls = !showControls
                    },
                    onDoubleTap = { offset ->
                        resetHideTimer()
                        if (!isLocked) {
                            val halfWidth = size.width / 2f
                            if (offset.x < halfWidth) {
                                player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L))
                                gestureValue = "-10s"
                            } else {
                                player.seekTo((player.currentPosition + 10_000L).coerceAtMost(duration))
                                gestureValue = "+10s"
                            }
                        }
                    }
                )
            }
    ) {
        PlayerVideoSurface(player = player, resizeMode = resizeMode)

        if (!isInPipMode) {
            PlayerGestureToast(gestureValue = gestureValue)

            PlayerStatusOverlays(
                isBuffering = isBuffering,
                isServerResolving = isServerResolving,
                sourcesEmpty = sources.isEmpty(),
                serverError = serverError,
                playerError = playerError,
                isPlaying = isPlaying || player.isPlaying || player.playbackState == Player.STATE_READY,
                serverOptions = serverOptions,
                currentQuality = currentQuality,
                sources = sources,
                onRetryPlayback = {
                    playerError = null
                    if (onRetryPlaybackState != null) {
                        onRetryPlaybackState?.invoke()
                    } else {
                        val currentSrc = sources.firstOrNull { it.effectiveQuality == currentQuality } ?: sources.firstOrNull()
                        if (currentSrc != null) {
                            onQualitySelected?.invoke(currentSrc)
                        } else {
                            player.prepare()
                            player.playWhenReady = true
                        }
                    }
                }
            )

            PlayerSubtitleOverlay(
                activeSubtitleText = currentSubText ?: activeSubtitleText,
                showControls = showControls,
                fontSizeSp = subtitleFontSize,
                textColorLong = subtitleTextColor,
                bgColorLong = subtitleBgColor,
                position = subtitlePosition,
                shadowEnabled = subtitleShadowEnabled,
                backgroundEnabled = subtitleBackgroundEnabled
            )

            PlayerSkipIntroButton(
                sourcesNotEmpty = sources.isNotEmpty(),
                isLocked = isLocked,
                currentPositionState = currentPositionState,
                isPlaying = isPlaying,
                showControls = showControls,
                isInPipMode = isInPipMode,
                onSkipIntro = handleSkipIntro
            )

            PlayerAutoNextOverlay(
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                currentPositionState = currentPositionState,
                duration = duration,
                isPlaying = isPlaying,
                isInPipMode = isInPipMode,
                onNextEpisodeClick = onNextEpisodeClick
            )

            PlayerLockIndicator(
                isLocked = isLocked,
                onUnlock = {
                    isLocked = false
                    showControls = true
                }
            )

            if (showControls && !isLocked) {
                val overlayState = remember(
                    displayTitle, isPlaying, player, sources, captions, availableQualities,
                    currentQuality, currentFitText, resizeMode, selectedCaption, currentSpeed,
                    sleepTimerDeadline, sleepTimerRemainingSeconds, playFocusRequester, duration
                ) {
                    PlayerOverlayState(
                        displayTitle = displayTitle,
                        isPlaying = isPlaying,
                        player = player,
                        sources = sources,
                        captions = captions,
                        availableQualities = availableQualities,
                        currentQuality = currentQuality,
                        currentFitText = currentFitText,
                        resizeMode = resizeMode,
                        selectedCaption = selectedCaption,
                        currentSpeed = currentSpeed,
                        sleepTimerDeadline = sleepTimerDeadline,
                        sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                        playFocusRequester = playFocusRequester,
                        duration = duration
                    )
                }

                PlayerControlsOverlay(
                    state = overlayState,
                    currentPositionState = currentPositionState,
                    onBackClick = onBackClick,
                    onCastClick = { showCastDialog = true },
                    onHelpClick = { showHelpDialog = true },
                    onSettingsClick = { showSettingsDialog = true },
                    onLockClick = {
                        isLocked = true
                        showControls = false
                    },
                    onPlayPauseClick = { if (isPlaying) player.pause() else player.play() },
                    onRewindClick = { player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L)) },
                    onForwardClick = { player.seekTo((player.currentPosition + 10_000L).coerceAtMost(duration)) },
                    onSkipIntroClick = handleSkipIntro,
                    onPictureInPictureClick = onPictureInPictureClick,
                    onNextEpisodeClick = onNextEpisodeClick,
                    onPreviousEpisodeClick = onPreviousEpisodeClick,
                    onResizeModeChange = { newMode, newFitText ->
                        resizeMode = newMode
                        currentFitText = newFitText
                    },
                    onCaptionSelected = { cap -> selectedCaption = cap },
                    onSpeedSelected = { speed ->
                        currentSpeed = speed
                        player.playbackParameters = PlaybackParameters(speed)
                        onPlaybackSpeedChanged?.invoke(speed)
                    },
                    onSleepTimerSelected = { mins ->
                        if (mins <= 0) {
                            sleepTimerDeadline = 0L
                            sleepTimerRemainingSeconds = 0L
                        } else {
                            sleepTimerDeadline = SystemClock.elapsedRealtime() + mins * 60_000L
                            sleepTimerRemainingSeconds = mins * 60L
                            gestureValue = "Sleep timer: $mins minutes"
                        }
                    },
                    onQualitySelected = { q ->
                        currentQuality = q
                        val matchSource = sources.firstOrNull { it.effectiveQuality == q }
                        if (matchSource != null) {
                            onQualitySelected?.invoke(matchSource)
                        }
                    },
                    onSeek = { target -> player.seekTo(target) }
                )
            }

            PlayerDialogs(
                showCastDialog = showCastDialog,
                onDismissCast = { showCastDialog = false },
                showHelpDialog = showHelpDialog,
                onDismissHelp = { showHelpDialog = false },
                showSettingsDialog = showSettingsDialog,
                onDismissSettings = { showSettingsDialog = false },
                subtitleFontSize = subtitleFontSize,
                onSubtitleFontSizeChange = ::updateSubtitleFontSize,
                subtitleTextColor = subtitleTextColor,
                onSubtitleTextColorChange = ::updateSubtitleTextColor,
                subtitlePosition = subtitlePosition,
                onSubtitlePositionChange = ::updateSubtitlePosition,
                subtitleShadowEnabled = subtitleShadowEnabled,
                onSubtitleShadowChange = ::updateSubtitleShadow,
                subtitleBackgroundEnabled = subtitleBackgroundEnabled,
                onSubtitleBackgroundChange = ::updateSubtitleBackground
            )
        } else if (isBuffering) {
            CircularProgressIndicator(
                color = PrimaryRed,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PlayerVideoSurface(
    player: ExoPlayer,
    resizeMode: Int
) {
    val context = LocalContext.current
    val playerViewLayout = remember(context) {
        if (isTelevisionDevice(context)) R.layout.player_view_surface else R.layout.player_view_texture
    }

    AndroidView(
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(playerViewLayout, null, false) as PlayerView).apply {
                this.player = player
                useController = false
                this.resizeMode = resizeMode
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { playerView ->
            if (playerView.player != player) {
                playerView.player = player
            }
            playerView.resizeMode = resizeMode
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun BoxScope.PlayerGestureToast(gestureValue: String?) {
    if (gestureValue != null) {
        Text(
            text = gestureValue,
            color = PureWhite,
            modifier = Modifier
                .align(Alignment.Center)
                .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                .padding(horizontal = 20.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun BoxScope.PlayerStatusOverlays(
    isBuffering: Boolean,
    isServerResolving: Boolean,
    sourcesEmpty: Boolean,
    serverError: String?,
    playerError: PlaybackException?,
    isPlaying: Boolean,
    serverOptions: List<String>,
    currentQuality: String,
    sources: List<MediaSourceDto>,
    onRetryPlayback: () -> Unit
) {
    if (isBuffering) {
        CircularProgressIndicator(
            color = PrimaryRed,
            modifier = Modifier.align(Alignment.Center)
        )
    }

    if (isServerResolving) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .background(DarkSurface.copy(alpha = 0.94f), RoundedCornerShape(8.dp))
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(color = PrimaryRed)
            Text("Please wait... Live sports is starting.", color = PureWhite, fontSize = 13.sp)
        }
    }

    if (sourcesEmpty && !isServerResolving && !serverError.isNullOrBlank()) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .background(DarkSurface.copy(alpha = 0.94f), RoundedCornerShape(8.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Unable to start live stream", color = PrimaryRed, fontSize = 16.sp)
            Text(serverError, color = PureWhite, fontSize = 13.sp)
            Button(
                onClick = onRetryPlayback,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryRed)
            ) {
                Text("Retry", color = PureWhite)
            }
        }
    }

    if (playerError != null && !isServerResolving && !isPlaying) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .background(DarkSurface, RoundedCornerShape(8.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Playback Error",
                color = PrimaryRed,
                fontSize = 16.sp,
                style = Typography.titleMedium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (serverOptions.isNotEmpty()) {
                    "This stream stopped. Retry or choose another server in Settings."
                } else {
                    playerError.message ?: "Unable to play stream"
                },
                color = PureWhite,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onRetryPlayback,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryRed)
            ) {
                Text("Retry", color = PureWhite)
            }
        }
    }
}

@Composable
private fun BoxScope.PlayerSubtitleOverlay(
    activeSubtitleText: String?,
    showControls: Boolean,
    fontSizeSp: Int,
    textColorLong: Long,
    bgColorLong: Long,
    position: Float,
    shadowEnabled: Boolean,
    backgroundEnabled: Boolean
) {
    if (!activeSubtitleText.isNullOrEmpty()) {
        val controlsInset = if (showControls) 84.dp else 20.dp
        val textColor = Color(textColorLong)
        val bgColor = if (bgColorLong != 0x00000000L) Color(bgColorLong) else Color(0xBF000000L)

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        bottom = controlsInset + maxHeight * position.coerceIn(0f, 0.65f),
                        start = 32.dp,
                        end = 32.dp
                    )
                    .then(
                        if (backgroundEnabled) {
                            Modifier.background(bgColor, RoundedCornerShape(6.dp))
                        } else Modifier
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = activeSubtitleText,
                    color = textColor,
                    fontSize = fontSizeSp.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    style = Typography.bodyLarge.copy(
                        shadow = if (shadowEnabled) {
                            Shadow(color = Color.Black.copy(alpha = 0.9f), offset = Offset(2f, 2f), blurRadius = 4f)
                        } else null
                    )
                )
            }
        }
    }
}

@Stable
private data class PlayerOverlayState(
    val displayTitle: String,
    val isPlaying: Boolean,
    val player: ExoPlayer,
    val sources: List<MediaSourceDto>,
    val captions: List<CaptionItemDto>,
    val availableQualities: List<String>,
    val currentQuality: String,
    val currentFitText: String,
    val resizeMode: Int,
    val selectedCaption: CaptionItemDto?,
    val currentSpeed: Float,
    val sleepTimerDeadline: Long,
    val sleepTimerRemainingSeconds: Long,
    val playFocusRequester: FocusRequester,
    val duration: Long
)

@Composable
private fun BoxScope.PlayerSkipIntroButton(
    sourcesNotEmpty: Boolean,
    isLocked: Boolean,
    currentPositionState: State<Long>,
    isPlaying: Boolean,
    showControls: Boolean,
    isInPipMode: Boolean,
    onSkipIntro: () -> Unit
) {
    if (isInPipMode) return
    var showSkipIntro by remember { mutableStateOf(true) }
    val currentPosition = currentPositionState.value
    val isIntroRange = currentPosition in 0L..150_000L

    LaunchedEffect(isIntroRange, isPlaying) {
        if (isIntroRange && isPlaying) {
            showSkipIntro = true
        }
    }

    LaunchedEffect(showControls) {
        if (showControls && isIntroRange) {
            showSkipIntro = true
        }
    }

    if (sourcesNotEmpty && !isLocked && isIntroRange && showSkipIntro && showControls) {
        val skipInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 100.dp, end = 24.dp)
                .background(Color.Black.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
                .clickable(interactionSource = skipInteraction, indication = null) { onSkipIntro() }
                .tvFocusOutline(skipInteraction, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.FastForward,
                contentDescription = "Skip Intro",
                tint = PureWhite,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Skip Intro (+85s)",
                color = PureWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                style = Typography.labelLarge
            )
        }
    }
}

@Composable
private fun BoxScope.PlayerAutoNextOverlay(
    seasonNumber: Int,
    episodeNumber: Int,
    currentPositionState: State<Long>,
    duration: Long,
    isPlaying: Boolean,
    isInPipMode: Boolean,
    onNextEpisodeClick: (() -> Unit)?
) {
    if (onNextEpisodeClick == null || seasonNumber <= 0 || episodeNumber <= 0 || duration <= 0L || isInPipMode) {
        return
    }

    var isDismissed by remember(seasonNumber, episodeNumber) { mutableStateOf(false) }
    var hasTriggeredNext by remember(seasonNumber, episodeNumber) { mutableStateOf(false) }
    if (isDismissed) return

    val currentPosition = currentPositionState.value
    val remainingMs = (duration - currentPosition).coerceAtLeast(0L)
    val isNearEnd = duration >= 30_000L &&
                    currentPosition >= 15_000L &&
                    currentPosition > duration / 2 &&
                    remainingMs in 1L..15_000L

    var countdownSeconds by remember { mutableIntStateOf(15) }

    LaunchedEffect(isNearEnd, remainingMs) {
        if (isNearEnd && !hasTriggeredNext) {
            val secs = (remainingMs / 1000L).toInt().coerceIn(1, 15)
            countdownSeconds = secs
            if (secs <= 1) {
                hasTriggeredNext = true
                delay(300L)
                onNextEpisodeClick()
            }
        }
    }

    if (isNearEnd) {
        val playNextInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val cancelInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

        Card(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 80.dp, end = 24.dp)
                .width(280.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.88f)),
            border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryRed.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "UP NEXT",
                        color = PrimaryRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${countdownSeconds}s",
                        color = PureWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "S${seasonNumber} E${episodeNumber + 1}",
                    color = PureWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = "Playing next episode automatically...",
                    color = MutedGray,
                    fontSize = 12.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(PrimaryRed)
                            .clickable(interactionSource = playNextInteraction, indication = null) {
                                onNextEpisodeClick()
                            }
                            .tvFocusOutline(playNextInteraction, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Play Now", color = PureWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(DarkSurface)
                            .clickable(interactionSource = cancelInteraction, indication = null) {
                                isDismissed = true
                            }
                            .tvFocusOutline(cancelInteraction, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Cancel", color = PureWhite, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.PlayerLockIndicator(
    isLocked: Boolean,
    onUnlock: () -> Unit
) {
    if (isLocked) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 24.dp)
                .clickable { onUnlock() },
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Unlock Controls",
                    tint = PureWhite,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tap to unlock", color = PureWhite, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun PlayerControlsOverlay(
    state: PlayerOverlayState,
    currentPositionState: State<Long>,
    onBackClick: () -> Unit,
    onCastClick: () -> Unit,
    onHelpClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onLockClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onRewindClick: () -> Unit,
    onForwardClick: () -> Unit,
    onSkipIntroClick: () -> Unit,
    onPictureInPictureClick: (() -> Unit)?,
    onNextEpisodeClick: (() -> Unit)?,
    onPreviousEpisodeClick: (() -> Unit)?,
    onResizeModeChange: (Int, String) -> Unit,
    onCaptionSelected: (CaptionItemDto?) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    onSleepTimerSelected: (Int) -> Unit,
    onQualitySelected: (String) -> Unit,
    onSeek: (Long) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        PlayerTopBar(
            displayTitle = state.displayTitle,
            onBackClick = onBackClick,
            onCastClick = onCastClick,
            onHelpClick = onHelpClick,
            onSettingsClick = onSettingsClick
        )

        PlayerLockLeftBar(onLockClick = onLockClick)

        PlayerCenterControls(
            isPlaying = state.isPlaying,
            playFocusRequester = state.playFocusRequester,
            onRewindClick = onRewindClick,
            onPlayPauseClick = onPlayPauseClick,
            onForwardClick = onForwardClick
        )

        PlayerBottomBar(
            state = state,
            currentPositionState = currentPositionState,
            onPlayPauseClick = onPlayPauseClick,
            onSkipIntroClick = onSkipIntroClick,
            onPictureInPictureClick = onPictureInPictureClick,
            onNextEpisodeClick = onNextEpisodeClick,
            onPreviousEpisodeClick = onPreviousEpisodeClick,
            onResizeModeChange = onResizeModeChange,
            onCaptionSelected = onCaptionSelected,
            onSpeedSelected = onSpeedSelected,
            onSleepTimerSelected = onSleepTimerSelected,
            onQualitySelected = onQualitySelected,
            onSeek = onSeek
        )
    }
}

@Composable
private fun BoxScope.PlayerTopBar(
    displayTitle: String,
    onBackClick: () -> Unit,
    onCastClick: () -> Unit,
    onHelpClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TvIconButton(
                image = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onBackClick,
                buttonSize = 48.dp,
                iconSize = 24.dp
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = displayTitle,
                color = PureWhite,
                fontSize = 16.sp,
                style = Typography.titleMedium
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val castInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable(interactionSource = castInteraction, indication = null) { onCastClick() }
                    .tvFocusOutline(castInteraction, RoundedCornerShape(6.dp))
                    .padding(4.dp)
            ) {
                Icon(imageVector = Icons.Default.Tv, contentDescription = "Cast", tint = PureWhite, modifier = Modifier.size(20.dp))
                Text("TV", color = PureWhite, fontSize = 10.sp)
            }
            val helpInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable(interactionSource = helpInteraction, indication = null) { onHelpClick() }
                    .tvFocusOutline(helpInteraction, RoundedCornerShape(6.dp))
                    .padding(4.dp)
            ) {
                Icon(imageVector = Icons.Default.HelpOutline, contentDescription = "Help", tint = PureWhite, modifier = Modifier.size(20.dp))
                Text("Help", color = PureWhite, fontSize = 10.sp)
            }
            val settingsInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable(interactionSource = settingsInteraction, indication = null) { onSettingsClick() }
                    .tvFocusOutline(settingsInteraction, RoundedCornerShape(6.dp))
                    .padding(4.dp)
            ) {
                Icon(imageVector = Icons.Default.Settings, contentDescription = "Settings", tint = PureWhite, modifier = Modifier.size(20.dp))
                Text("Setting", color = PureWhite, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun BoxScope.PlayerLockLeftBar(onLockClick: () -> Unit) {
    Column(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .padding(start = 24.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { onLockClick() }
        ) {
            Icon(imageVector = Icons.Default.LockOpen, contentDescription = "Lock", tint = MutedGray, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Tap to lock", color = MutedGray, fontSize = 12.sp)
        }
    }
}

@Composable
private fun BoxScope.PlayerCenterControls(
    isPlaying: Boolean,
    playFocusRequester: FocusRequester,
    onRewindClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onForwardClick: () -> Unit
) {
    Row(
        modifier = Modifier.align(Alignment.Center),
        horizontalArrangement = Arrangement.spacedBy(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TvIconButton(
            image = Icons.Default.Replay10,
            contentDescription = "Rewind 10 seconds",
            onClick = onRewindClick,
            buttonSize = 64.dp,
            iconSize = 44.dp
        )
        TvIconButton(
            image = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            onClick = onPlayPauseClick,
            buttonSize = 72.dp,
            iconSize = 54.dp,
            focusRequester = playFocusRequester
        )
        TvIconButton(
            image = Icons.Default.Forward10,
            contentDescription = "Forward 10 seconds",
            onClick = onForwardClick,
            buttonSize = 64.dp,
            iconSize = 44.dp
        )
    }
}

@Composable
private fun BoxScope.PlayerBottomBar(
    state: PlayerOverlayState,
    currentPositionState: State<Long>,
    onPlayPauseClick: () -> Unit,
    onSkipIntroClick: () -> Unit,
    onPictureInPictureClick: (() -> Unit)?,
    onNextEpisodeClick: (() -> Unit)?,
    onPreviousEpisodeClick: (() -> Unit)?,
    onResizeModeChange: (Int, String) -> Unit,
    onCaptionSelected: (CaptionItemDto?) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    onSleepTimerSelected: (Int) -> Unit,
    onQualitySelected: (String) -> Unit,
    onSeek: (Long) -> Unit
) {
    var showLanguageMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showSleepTimerMenu by remember { mutableStateOf(false) }
    var showQualityMenu by remember { mutableStateOf(false) }

    val isLiveStream = remember(state.player.isCurrentMediaItemLive, state.duration, state.sources) {
        state.player.isCurrentMediaItemLive || state.duration <= 0L || state.sources.any { it.quality == "LIVE" || it.resolutions == "LIVE" }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        if (isLiveStream) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(PrimaryRed, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "LIVE STREAM",
                        color = PureWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = {
                        state.player.seekToDefaultPosition()
                        state.player.playWhenReady = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryRed),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("GO LIVE", color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            PlayerProgressSection(
                currentPositionState = currentPositionState,
                duration = state.duration,
                onSeek = onSeek
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvIconButton(
                    image = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    onClick = onPlayPauseClick,
                    buttonSize = 40.dp,
                    iconSize = 22.dp
                )
                TvIconButton(
                    image = Icons.Default.FastForward,
                    contentDescription = "Skip Intro",
                    onClick = onSkipIntroClick,
                    buttonSize = 40.dp,
                    iconSize = 22.dp
                )
                if (onPictureInPictureClick != null) {
                    TvIconButton(
                        image = Icons.Default.PictureInPictureAlt,
                        contentDescription = "Picture in picture",
                        onClick = onPictureInPictureClick,
                        buttonSize = 40.dp,
                        iconSize = 22.dp
                    )
                }
                if (onPreviousEpisodeClick != null) {
                    TvIconButton(
                        image = Icons.Default.SkipPrevious,
                        contentDescription = "Previous episode",
                        onClick = onPreviousEpisodeClick,
                        buttonSize = 40.dp,
                        iconSize = 22.dp
                    )
                }
                if (onNextEpisodeClick != null) {
                    TvIconButton(
                        image = Icons.Default.SkipNext,
                        contentDescription = "Next episode",
                        onClick = onNextEpisodeClick,
                        buttonSize = 40.dp,
                        iconSize = 22.dp
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Aspect Ratio
                val fitInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable(
                            interactionSource = fitInteraction,
                            indication = null
                        ) {
                            when (state.resizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> onResizeModeChange(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, "Zoom")
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> onResizeModeChange(AspectRatioFrameLayout.RESIZE_MODE_FILL, "Fill")
                                else -> onResizeModeChange(AspectRatioFrameLayout.RESIZE_MODE_FIT, "Fit")
                            }
                        }
                        .tvFocusOutline(fitInteraction, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    Icon(imageVector = Icons.Default.AspectRatio, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(state.currentFitText, color = PureWhite, fontSize = 12.sp)
                }

                // Subtitle / Language Selector
                Box {
                    val langInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable(
                                interactionSource = langInteraction,
                                indication = null
                            ) { showLanguageMenu = true }
                            .tvFocusOutline(langInteraction, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Subtitles, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(state.selectedCaption?.label ?: "Language", color = PureWhite, fontSize = 12.sp)
                    }
                    DropdownMenu(
                        expanded = showLanguageMenu,
                        onDismissRequest = { showLanguageMenu = false },
                        modifier = Modifier.background(DarkSurface)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Original Audio (Off)", color = PureWhite) },
                            onClick = { onCaptionSelected(null); showLanguageMenu = false }
                        )
                        state.captions.forEach { cap ->
                            DropdownMenuItem(
                                text = { Text(cap.label ?: cap.language ?: "Subtitle", color = PureWhite) },
                                onClick = { onCaptionSelected(cap); showLanguageMenu = false }
                            )
                        }
                    }
                }

                // Speed Selector
                Box {
                    val speedInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable(
                                interactionSource = speedInteraction,
                                indication = null
                            ) { showSpeedMenu = true }
                            .tvFocusOutline(speedInteraction, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Speed, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${state.currentSpeed}x", color = PureWhite, fontSize = 12.sp)
                    }
                    DropdownMenu(
                        expanded = showSpeedMenu,
                        onDismissRequest = { showSpeedMenu = false },
                        modifier = Modifier.background(DarkSurface)
                    ) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            DropdownMenuItem(
                                text = { Text("${speed}x Speed", color = PureWhite) },
                                onClick = {
                                    onSpeedSelected(speed)
                                    showSpeedMenu = false
                                }
                            )
                        }
                    }
                }

                // Sleep timer
                Box {
                    val timerInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable(
                                interactionSource = timerInteraction,
                                indication = null
                            ) { showSleepTimerMenu = true }
                            .tvFocusOutline(timerInteraction, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Timer, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (state.sleepTimerDeadline > 0L) {
                                "${state.sleepTimerRemainingSeconds / 60}:${(state.sleepTimerRemainingSeconds % 60).toString().padStart(2, '0')}"
                            } else "Timer",
                            color = PureWhite,
                            fontSize = 12.sp
                        )
                    }
                    DropdownMenu(
                        expanded = showSleepTimerMenu,
                        onDismissRequest = { showSleepTimerMenu = false },
                        modifier = Modifier.background(DarkSurface)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Off", color = PureWhite) },
                            onClick = {
                                onSleepTimerSelected(0)
                                showSleepTimerMenu = false
                            }
                        )
                        listOf(15, 30, 45, 60).forEach { minutes ->
                            DropdownMenuItem(
                                text = { Text("$minutes minutes", color = PureWhite) },
                                onClick = {
                                    onSleepTimerSelected(minutes)
                                    showSleepTimerMenu = false
                                }
                            )
                        }
                    }
                }

                // Quality Selector
                Box {
                    val qualityInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable(
                                interactionSource = qualityInteraction,
                                indication = null
                            ) { showQualityMenu = true }
                            .tvFocusOutline(qualityInteraction, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = state.currentQuality,
                            color = PureWhite,
                            fontSize = 12.sp
                        )
                    }
                    DropdownMenu(
                        expanded = showQualityMenu,
                        onDismissRequest = { showQualityMenu = false },
                        modifier = Modifier.background(DarkSurface)
                    ) {
                        state.availableQualities.forEach { q ->
                            DropdownMenuItem(
                                text = { Text(q, color = PureWhite) },
                                onClick = {
                                    onQualitySelected(q)
                                    showQualityMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerProgressSection(
    currentPositionState: State<Long>,
    duration: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPosition = currentPositionState.value
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = formatTime(currentPosition),
            color = PureWhite,
            fontSize = 12.sp
        )
        ThinSeekBar(
            currentPosition = currentPosition,
            duration = duration,
            onSeek = onSeek,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        )
        Text(
            text = formatTime(duration),
            color = PureWhite,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun PlayerDialogs(
    showCastDialog: Boolean,
    onDismissCast: () -> Unit,
    showHelpDialog: Boolean,
    onDismissHelp: () -> Unit,
    showSettingsDialog: Boolean,
    onDismissSettings: () -> Unit,
    subtitleFontSize: Int,
    onSubtitleFontSizeChange: (Int) -> Unit,
    subtitleTextColor: Long,
    onSubtitleTextColorChange: (Long) -> Unit,
    subtitlePosition: Float,
    onSubtitlePositionChange: (Float) -> Unit,
    subtitleShadowEnabled: Boolean,
    onSubtitleShadowChange: (Boolean) -> Unit,
    subtitleBackgroundEnabled: Boolean,
    onSubtitleBackgroundChange: (Boolean) -> Unit
) {
    if (showCastDialog) {
        AlertDialog(
            onDismissRequest = onDismissCast,
            containerColor = DarkSurface,
            title = { Text("Google Cast (TV)", color = PureWhite) },
            text = { Text("Scanning local network for Google Cast / Smart TV devices...\n\nNo devices found nearby. Ensure your TV and phone are connected to the same Wi-Fi network.", color = MutedGray) },
            confirmButton = {
                TextButton(onClick = onDismissCast) {
                    Text("Close", color = PrimaryRed)
                }
            }
        )
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = onDismissHelp,
            containerColor = DarkSurface,
            title = { Text("Player Guide & Shortcuts", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• Double Tap Left/Right: Rewind or Fast Forward 10s", color = PureWhite, fontSize = 13.sp)
                    Text("• Play/Pause: Tap center play icon", color = PureWhite, fontSize = 13.sp)
                    Text("• Quality Switcher: Tap resolution badge (e.g. 1080P) at bottom right", color = PureWhite, fontSize = 13.sp)
                    Text("• Speed Control: Tap speed indicator (e.g. 1.0x)", color = PureWhite, fontSize = 13.sp)
                    Text("• Screen Lock: Tap 'Tap to lock' on left panel", color = PureWhite, fontSize = 13.sp)
                    Text("• Swipe up on the left for volume, or on the right for brightness", color = PureWhite, fontSize = 13.sp)
                    Text("• Resume Playback: Progress is automatically saved as you watch", color = PureWhite, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissHelp) {
                    Text("Got it", color = PrimaryRed)
                }
            }
        )
    }

    if (showSettingsDialog) {
        SubtitleStylePanel(
            onDismiss = onDismissSettings,
            subtitleFontSize = subtitleFontSize,
            onSubtitleFontSizeChange = onSubtitleFontSizeChange,
            subtitleTextColor = subtitleTextColor,
            onSubtitleTextColorChange = onSubtitleTextColorChange,
            subtitlePosition = subtitlePosition,
            onSubtitlePositionChange = onSubtitlePositionChange,
            subtitleShadowEnabled = subtitleShadowEnabled,
            onSubtitleShadowChange = onSubtitleShadowChange,
            subtitleBackgroundEnabled = subtitleBackgroundEnabled,
            onSubtitleBackgroundChange = onSubtitleBackgroundChange
        )
    }
}

@Composable
private fun SubtitleStylePanel(
    onDismiss: () -> Unit,
    subtitleFontSize: Int,
    onSubtitleFontSizeChange: (Int) -> Unit,
    subtitleTextColor: Long,
    onSubtitleTextColorChange: (Long) -> Unit,
    subtitlePosition: Float,
    onSubtitlePositionChange: (Float) -> Unit,
    subtitleShadowEnabled: Boolean,
    onSubtitleShadowChange: (Boolean) -> Unit,
    subtitleBackgroundEnabled: Boolean,
    onSubtitleBackgroundChange: (Boolean) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widePanel = maxWidth > maxHeight
        val spreadControls = widePanel && maxHeight >= 430.dp
        val panelEndInset = if (widePanel) 20.dp else 0.dp
        val panelWidth = if (widePanel) {
            (maxWidth * 0.34f)
                .coerceAtMost(560.dp)
                .coerceAtLeast(minOf(300.dp, maxWidth - panelEndInset))
        } else {
            (maxWidth * 0.9f).coerceAtMost(520.dp)
        }
        val panelShape = RoundedCornerShape(16.dp)

        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = panelEndInset)
                .fillMaxHeight(0.94f)
                .width(panelWidth)
                .clip(panelShape)
                .background(Color.Black.copy(alpha = 0.68f))
                .then(if (spreadControls) Modifier else Modifier.verticalScroll(rememberScrollState()))
                .padding(
                    start = if (widePanel) 56.dp else 26.dp,
                    end = if (widePanel) 28.dp else 26.dp,
                    top = if (spreadControls) 10.dp else 18.dp,
                    bottom = if (spreadControls) 32.dp else 18.dp
                ),
            verticalArrangement = Arrangement.Top
        ) {
            Row(
                modifier = if (widePanel) Modifier.offset(x = (-36).dp) else Modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (widePanel) 8.dp else 10.dp)
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(if (widePanel) 28.dp else 36.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = PureWhite,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Text("Subtitle Style", color = PureWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }

            if (spreadControls) Spacer(modifier = Modifier.weight(0.65f))
            else Spacer(modifier = Modifier.height(22.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Font color", color = PureWhite, fontSize = 16.sp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (widePanel) Modifier.padding(start = 30.dp) else Modifier),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        "Black" to 0xFF000000L,
                        "White" to 0xFFFFFFFFL,
                        "Yellow" to 0xFFFFB51AL,
                        "Green" to 0xFF12B84AL
                    ).forEach { (label, colorHex) ->
                        SubtitleColorOption(
                            label = label,
                            color = Color(colorHex),
                            selected = subtitleTextColor == colorHex,
                            onClick = { onSubtitleTextColorChange(colorHex) }
                        )
                    }
                }
            }

            if (spreadControls) Spacer(modifier = Modifier.weight(1.2f))
            else Spacer(modifier = Modifier.height(22.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Font size", color = PureWhite, fontSize = 16.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clickable { onSubtitleFontSizeChange((subtitleFontSize - 2).coerceAtLeast(12)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.ZoomOut, contentDescription = "Decrease font size", tint = PureWhite)
                    }
                    Slider(
                        value = subtitleFontSize.toFloat().coerceIn(12f, 40f),
                        onValueChange = { onSubtitleFontSizeChange((it + 0.5f).toInt().coerceIn(12, 40)) },
                        valueRange = 12f..40f,
                        steps = 5,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        colors = subtitleSliderColors()
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clickable { onSubtitleFontSizeChange((subtitleFontSize + 2).coerceAtMost(40)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "Increase font size", tint = PureWhite)
                    }
                }
            }

            if (spreadControls) Spacer(modifier = Modifier.weight(0.85f))
            else Spacer(modifier = Modifier.height(22.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Position", color = PureWhite, fontSize = 16.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.VerticalAlignBottom,
                        contentDescription = "Move subtitles down",
                        tint = PureWhite,
                        modifier = Modifier.size(24.dp)
                    )
                    Slider(
                        value = subtitlePosition.coerceIn(0f, 0.65f),
                        onValueChange = onSubtitlePositionChange,
                        valueRange = 0f..0.65f,
                        steps = 5,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        colors = subtitleSliderColors()
                    )
                    Icon(
                        imageVector = Icons.Default.VerticalAlignTop,
                        contentDescription = "Move subtitles up",
                        tint = PureWhite,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            if (spreadControls) Spacer(modifier = Modifier.weight(1f))
            else Spacer(modifier = Modifier.height(22.dp))

            SubtitleToggleRow(
                label = "Shadow",
                checked = subtitleShadowEnabled,
                onCheckedChange = onSubtitleShadowChange
            )

            if (spreadControls) Spacer(modifier = Modifier.weight(1.1f))
            else Spacer(modifier = Modifier.height(22.dp))

            SubtitleToggleRow(
                label = "Background",
                checked = subtitleBackgroundEnabled,
                onCheckedChange = onSubtitleBackgroundChange
            )
        }
    }
}

@Composable
private fun subtitleSliderColors() = SliderDefaults.colors(
    thumbColor = PureWhite,
    activeTrackColor = Color(0xFF20CBAA),
    inactiveTrackColor = PureWhite.copy(alpha = 0.55f),
    activeTickColor = PureWhite,
    inactiveTickColor = PureWhite.copy(alpha = 0.7f)
)

@Composable
private fun SubtitleColorOption(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .semantics { contentDescription = if (selected) "$label selected" else label }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .border(2.dp, PureWhite, CircleShape)
            )
        }
        Box(
            modifier = Modifier
                .size(if (selected) 38.dp else 42.dp)
                .background(color, CircleShape)
        )
    }
}

@Composable
private fun SubtitleToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val trackBrush = if (checked) {
        Brush.horizontalGradient(listOf(Color(0xFF20B8E8), Color(0xFF0CCB79)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF606168), Color(0xFF606168)))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = PureWhite, fontSize = 16.sp)
        Box(
            modifier = Modifier
                .size(width = 64.dp, height = 32.dp)
                .clip(CircleShape)
                .background(trackBrush)
                .toggleable(
                    value = checked,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Switch,
                    onValueChange = onCheckedChange
                )
                .semantics { contentDescription = label }
                .tvFocusOutline(interactionSource, CircleShape)
                .padding(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                    .size(24.dp)
                    .background(PureWhite, CircleShape)
            )
        }
    }
}

private fun formatTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val hours = minutes / 60
    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, minutes % 60, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

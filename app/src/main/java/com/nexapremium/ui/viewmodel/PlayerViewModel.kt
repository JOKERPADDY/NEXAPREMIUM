package com.nexapremium.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.os.SystemClock
import com.nexapremium.data.api.model.CaptionItemDto
import com.nexapremium.data.api.model.PlaybackDataDto
import com.nexapremium.data.repository.LocalDatabaseRepository
import com.nexapremium.data.repository.PlaybackRepository
import com.nexapremium.data.repository.DownloadPreferencesRepository
import com.nexapremium.data.repository.PlaybackPreferencesRepository
import com.nexapremium.data.download.AppDownloadManager
import com.nexapremium.data.db.entity.DownloadEntity
import java.io.File
import com.nexapremium.data.db.entity.ContinueWatchingEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface PlayerUiState {
    object Loading : PlayerUiState
    data class Success(
        val playbackData: PlaybackDataDto,
        val captions: List<CaptionItemDto> = emptyList(),
        val resumePositionMs: Long = 0L
    ) : PlayerUiState
    data class Error(val message: String) : PlayerUiState
    data class Offline(val download: DownloadEntity) : PlayerUiState
}

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val playbackRepository: PlaybackRepository,
    private val localDatabaseRepository: LocalDatabaseRepository,
    private val downloadPreferencesRepository: DownloadPreferencesRepository,
    private val playbackPreferencesRepository: PlaybackPreferencesRepository,
    private val appDownloadManager: AppDownloadManager
) : ViewModel() {

    private val _uiState = MutableStateFlow<PlayerUiState>(PlayerUiState.Loading)
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()
    val defaultPlaybackSpeed: StateFlow<Float> = playbackPreferencesRepository.defaultSpeed

    fun setDefaultPlaybackSpeed(speed: Float) {
        playbackPreferencesRepository.setDefaultSpeed(speed)
    }

    fun onPlaybackEnded(detailPath: String, season: Int, episode: Int) {
        viewModelScope.launch {
            localDatabaseRepository.removeContinueWatching(detailPath, season, episode)
            if (season <= 0 || episode <= 0 || !downloadPreferencesRepository.autoDeleteWatchedEpisodes.value) return@launch
            val episodeIdSuffix = "_S${season}E${episode}"
            val download = localDatabaseRepository.getAllDownloadsOnce().firstOrNull {
                it.detailPath == detailPath && it.id.endsWith(episodeIdSuffix)
            } ?: return@launch
            appDownloadManager.cancel(download)
            localDatabaseRepository.deleteDownload(download.id)
        }
    }

    fun loadPlayback(detailPath: String, season: Int = 0, episode: Int = 0, offlineOnly: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = PlayerUiState.Loading
            if (offlineOnly) {
                val download = localDatabaseRepository.getAllDownloadsOnce()
                    .firstOrNull {
                        it.detailPath == detailPath &&
                            it.id.endsWith("_S${season}E${episode}") &&
                            File(it.filePath).isFile
                    }
                _uiState.value = download?.let(PlayerUiState::Offline)
                    ?: PlayerUiState.Error("This download is missing from the device")
                return@launch
            }
            playbackRepository.getPlayback(detailPath, season, episode)
                .onSuccess { response ->
                    val playbackData = response.playbackData
                    val sources = playbackData.playableSources
                    // Verify that requested episode wasn't out-of-bounds (which falls back to episode 1 on backend)
                    if (season > 0 && episode > 0 && response.episode != null && response.episode != episode) {
                        _uiState.value = PlayerUiState.Error("No further episodes available in this season")
                        return@onSuccess
                    }
                    if (sources.isNotEmpty()) {
                        val saved = localDatabaseRepository.getContinueWatching(detailPath, season, episode)
                        val resumePosition = saved?.positionMs?.takeIf {
                            it > 0L && (saved.durationMs <= 0L || (saved.durationMs - it > 30_000L && it.toFloat() / saved.durationMs < 0.95f))
                        } ?: 0L
                        _uiState.value = PlayerUiState.Success(playbackData = playbackData, resumePositionMs = resumePosition)
                        val targetStreamId = playbackData.streamId ?: sources.firstOrNull()?.id
                        android.util.Log.d("NexaSubtitle", "Triggering loadCaptions for $detailPath with streamId=$targetStreamId")
                        loadCaptions(detailPath, targetStreamId)
                    } else {
                        _uiState.value = PlayerUiState.Error("No compatible playback stream is available for this title")
                    }
                }
                .onFailure { error ->
                    _uiState.value = PlayerUiState.Error(error.message ?: "Failed to load stream")
                }
        }
    }

    private fun loadCaptions(detailPath: String, streamId: String?) {
        viewModelScope.launch {
            android.util.Log.d("NexaSubtitle", "loadCaptions started: path=$detailPath, streamId=$streamId")
            playbackRepository.getCaptions(detailPath, streamId)
                .onSuccess { response ->
                    val captions = response.data ?: emptyList()
                    android.util.Log.d("NexaSubtitle", "getCaptions success! Received ${captions.size} caption tracks")
                    val state = _uiState.value
                    if (state is PlayerUiState.Success) {
                        _uiState.value = state.copy(captions = captions)
                    }
                }
                .onFailure { error ->
                    android.util.Log.e("NexaSubtitle", "getCaptions failed", error)
                }
        }
    }

    private var lastSavedPlaybackKey: String? = null
    private var lastSavedPositionMs = -1L
    private var lastSavedTimeMs = 0L

    private companion object {
        const val PROGRESS_SAVE_INTERVAL_MS = 15_000L
    }

    fun saveProgress(
        detailPath: String,
        title: String,
        coverUrl: String,
        positionMs: Long,
        durationMs: Long,
        season: Int = 0,
        episode: Int = 0,
        force: Boolean = false
    ) {
        if (durationMs <= 0L) return
        val playbackKey = ContinueWatchingEntity.playbackKey(detailPath, season, episode)
        val now = SystemClock.elapsedRealtime()
        val samePlayback = lastSavedPlaybackKey == playbackKey
        if (!force && samePlayback &&
            now - lastSavedTimeMs < PROGRESS_SAVE_INTERVAL_MS &&
            kotlin.math.abs(positionMs - lastSavedPositionMs) < PROGRESS_SAVE_INTERVAL_MS
        ) {
            return
        }

        viewModelScope.launch {
            val progressRatio = positionMs.toFloat() / durationMs.coerceAtLeast(1L)
            // Auto-removal: content reached >95% completion or within last 30s
            if (positionMs >= durationMs - 30_000L || progressRatio >= 0.95f) {
                localDatabaseRepository.removeContinueWatching(detailPath, season, episode)
                return@launch
            }

            // Minimum threshold check: require at least 10s or 2% watched for new items
            val existing = localDatabaseRepository.getContinueWatching(detailPath, season, episode)
            if (existing == null && positionMs < 10_000L && progressRatio < 0.02f) {
                return@launch
            }

            lastSavedPlaybackKey = playbackKey
            lastSavedTimeMs = now
            lastSavedPositionMs = positionMs

            val entity = ContinueWatchingEntity(
                playbackKey = playbackKey,
                detailPath = detailPath,
                title = title,
                coverUrl = coverUrl,
                subjectType = if (season > 0 || episode > 0) "series" else "movie",
                seasonNumber = season,
                episodeNumber = episode,
                positionMs = positionMs,
                durationMs = durationMs
            )
            localDatabaseRepository.saveContinueWatching(entity)
        }
    }
}
